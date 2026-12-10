package bank_decision_engine_backend.service;

import bank_decision_engine_backend.model.PaymentRisk;
import bank_decision_engine_backend.model.RiskAssessmentResponse;
import bank_decision_engine_backend.model.SandboxPaymentRequest;
import bank_decision_engine_backend.model.entity.CrossBorderTransactionEntity;
import bank_decision_engine_backend.model.entity.PaymentRiskAssessmentEntity;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.PaymentRiskAssessmentRepository;
import com.finview.platform.model.FinviewAlertDocument;
import com.finview.platform.repository.FinviewAlertRepository;
import com.finview.platform.security.BankContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Manages persisted risk assessments in MongoDB ('payment_risk_assessments' collection).
 * Enforces properly scoped, explainable compliance controls before route execution,
 * plus Sandbox Risk Simulation and Post-Transaction Monitoring.
 */
@Service
public class RiskManagementService {

    private static final Logger log = LoggerFactory.getLogger(RiskManagementService.class);

    private static final BigDecimal DEFAULT_LRS_BLOCK_INR = new BigDecimal("1000000"); // 10 Lakh INR
    private static final BigDecimal DEFAULT_EDD_REVIEW_INR = new BigDecimal("750000"); // 7.5 Lakh INR

    private static final Set<String> RESTRICTED_COUNTRIES = Set.of(
            "NORTH KOREA", "IRAN", "SYRIA", "CUBA", "CRIMEA"
    );
    private static final Set<String> PROHIBITED_INTERMEDIARIES = Set.of(
            "SANCTIONED", "PROHIBITED", "BLACKLISTED", "SHELL BANK"
    );
    private static final Set<String> CONFIRMED_FRAUD_BENEFICIARIES = Set.of(
            "FRAUD", "SCAM", "MULE", "TEST-FRAUD-BENEFICIARY"
    );

    private final PaymentRiskAssessmentRepository riskRepository;
    private CrossBorderTransactionRepository txRepository;
    private FinviewAlertRepository alertRepository;

    // Configurable runtime thresholds
    private volatile BigDecimal lrsBlockThresholdInr = DEFAULT_LRS_BLOCK_INR;
    private volatile BigDecimal eddReviewThresholdInr = DEFAULT_EDD_REVIEW_INR;
    private volatile BigDecimal newCustomerReviewThresholdInr = new BigDecimal("250000");
    private volatile int minimumHistoryCount = 1;
    private volatile double unusualAmountMultiplier = 3.0;
    private volatile double highAmountMultiplier = 5.0;
    private volatile int frequencyMaxCount = 3;
    private volatile int frequencyWindowMinutes = 60;
    private volatile double volatilityThresholdPct = 2.5;
    private volatile int routeLatencyThresholdHours = 48;

    @Value("${risk.transaction.multiplier:3.0}")
    public void setConfiguredUnusualAmountMultiplier(double multiplier) {
        if (multiplier >= 1.2) {
            this.unusualAmountMultiplier = multiplier;
        }
    }

    @Value("${risk.transaction.high-multiplier:5.0}")
    public void setConfiguredHighAmountMultiplier(double multiplier) {
        if (multiplier >= 2.0) {
            this.highAmountMultiplier = multiplier;
        }
    }

    @Value("${risk.transaction.new-customer-review-threshold-inr:250000}")
    public void setConfiguredNewCustomerReviewThresholdInr(double thresholdInr) {
        if (thresholdInr >= 1000) {
            this.newCustomerReviewThresholdInr = BigDecimal.valueOf(thresholdInr);
        }
    }

    @Value("${risk.transaction.minimum-history-count:1}")
    public void setConfiguredMinimumHistoryCount(int minCount) {
        if (minCount >= 1) {
            this.minimumHistoryCount = minCount;
        }
    }

    public RiskManagementService(PaymentRiskAssessmentRepository riskRepository) {
        this.riskRepository = riskRepository;
    }

    @Autowired
    public RiskManagementService(
            PaymentRiskAssessmentRepository riskRepository,
            @Autowired(required = false) CrossBorderTransactionRepository txRepository,
            @Autowired(required = false) FinviewAlertRepository alertRepository
    ) {
        this.riskRepository = riskRepository;
        this.txRepository = txRepository;
        this.alertRepository = alertRepository;
    }

    public Map<String, Object> getRiskConfig() {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("lrsBlockThresholdInr", lrsBlockThresholdInr);
        cfg.put("eddReviewThresholdInr", eddReviewThresholdInr);
        cfg.put("newCustomerReviewThresholdInr", newCustomerReviewThresholdInr);
        cfg.put("minimumHistoryCount", minimumHistoryCount);
        cfg.put("unusualAmountMultiplier", unusualAmountMultiplier);
        cfg.put("highAmountMultiplier", highAmountMultiplier);
        cfg.put("frequencyMaxCount", frequencyMaxCount);
        cfg.put("frequencyWindowMinutes", frequencyWindowMinutes);
        cfg.put("volatilityThresholdPct", volatilityThresholdPct);
        cfg.put("routeLatencyThresholdHours", routeLatencyThresholdHours);
        cfg.put("restrictedCountries", RESTRICTED_COUNTRIES);
        return cfg;
    }

    public Map<String, Object> updateRiskConfig(Map<String, Object> updates) {
        if (updates != null) {
            if (updates.get("lrsBlockThresholdInr") instanceof Number n) {
                lrsBlockThresholdInr = BigDecimal.valueOf(n.doubleValue());
            }
            if (updates.get("eddReviewThresholdInr") instanceof Number n) {
                eddReviewThresholdInr = BigDecimal.valueOf(n.doubleValue());
            }
            if (updates.get("unusualAmountMultiplier") instanceof Number n) {
                unusualAmountMultiplier = Math.max(1.2, n.doubleValue());
            }
            if (updates.get("frequencyMaxCount") instanceof Number n) {
                frequencyMaxCount = Math.max(2, n.intValue());
            }
            if (updates.get("volatilityThresholdPct") instanceof Number n) {
                volatilityThresholdPct = Math.max(0.5, n.doubleValue());
            }
            if (updates.get("routeLatencyThresholdHours") instanceof Number n) {
                routeLatencyThresholdHours = Math.max(1, n.intValue());
            }
        }
        return getRiskConfig();
    }

    /**
     * Backward-compatible method returning List<PaymentRisk>
     */
    public List<PaymentRisk> getActiveRisks() {
        return riskRepository.findAllByOrderByAssessmentTimestampDesc()
                .stream()
                .filter(e -> BankContext.matchesCurrentBank(e.getBankId()))
                .map(this::toPaymentRisk)
                .collect(Collectors.toList());
    }

    /**
     * Comprehensive risk assessments for the redeveloped Risk Management UI
     */
    public List<RiskAssessmentResponse> getAllRiskAssessments() {
        return riskRepository.findAllByOrderByAssessmentTimestampDesc()
                .stream()
                .filter(e -> BankContext.matchesCurrentBank(e.getBankId()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Backward-compatible overload for pre-flight risk evaluation.
     */
    public RiskEvaluationResult evaluatePreFlightRisk(SandboxPaymentRequest req) {
        String ref = (req.paymentReference() != null && !req.paymentReference().isBlank())
                ? req.paymentReference()
                : "SBX-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return evaluatePreFlightRisk(req, ref);
    }

    /**
     * Evaluates pre-flight risk for a specific payment attempt.
     * Evaluates only the criteria relevant to the current payment and corridor context,
     * ensuring unrelated historical demo records do not block independent payments.
     *
     * @param req The payment request parameters.
     * @param targetPaymentReference The unique reference for this payment attempt.
     * @return {@link RiskEvaluationResult} indicating PASS, REVIEW, or BLOCK.
     */
    public RiskEvaluationResult evaluatePreFlightRisk(SandboxPaymentRequest req, String targetPaymentReference) {
        String currentBankId = BankContext.resolveBankIdOrDefault("BANK-A");
        List<PaymentRiskAssessmentEntity> triggered = new ArrayList<>();
        String effectiveRef = (targetPaymentReference != null && !targetPaymentReference.isBlank())
                ? targetPaymentReference
                : "SBX-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // ── Rule 1: Resubmission of Previously Flagged Unresolved Payment ───────────
        // Prevents a user from bypassing an unresolved blocking risk simply by resubmitting the same reference.
        if (targetPaymentReference != null && !targetPaymentReference.isBlank()) {
            boolean hasUnresolvedBlock = riskRepository.existsByTransactionReferenceAndDecisionIgnoreCaseAndResolutionStatusIgnoreCase(
                    targetPaymentReference, "BLOCK", "UNDER_REVIEW"
            );
            if (hasUnresolvedBlock) {
                PaymentRiskAssessmentEntity resubmitRisk = new PaymentRiskAssessmentEntity();
                resubmitRisk.setBankId(currentBankId);
                resubmitRisk.setAssessmentId("RISK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
                resubmitRisk.setTransactionReference(targetPaymentReference);
                resubmitRisk.setRuleId("RULE-RESUBMISSION-FLAG");
                resubmitRisk.setRuleName("Unresolved Compliance Block Resubmission");
                resubmitRisk.setSeverity("HIGH");
                resubmitRisk.setDecision("BLOCK");
                resubmitRisk.setExplanation("Payment resubmission blocked: previous risk flag on reference ["
                        + targetPaymentReference + "] is currently UNDER_REVIEW. Resolve or approve in Risk Management desk before resubmitting.");
                resubmitRisk.setStage("Compliance Review");
                resubmitRisk.setResolutionStatus("UNDER_REVIEW");
                resubmitRisk.setCountryCorridor("India-to-USA");
                resubmitRisk.setAmount(req.amountInr());
                resubmitRisk.setCurrency("INR");
                resubmitRisk.setAssessmentTimestamp(LocalDateTime.now());
                riskRepository.save(resubmitRisk);
                triggered.add(resubmitRisk);

                return new RiskEvaluationResult(false, "BLOCK", resubmitRisk, triggered);
            }
        }

        String resolvedCustomerId = resolveCustomerId(req.senderName());
        List<CrossBorderTransactionEntity> eligibleHistory =
                findEligibleCustomerHistory(currentBankId, effectiveRef, resolvedCustomerId, req.senderName());

        // ── Rule 1b: Mandatory Sender KYC Verification Check ─────────────────────
        if (req.senderKycStatus() != null && "NO".equalsIgnoreCase(req.senderKycStatus().trim())) {
            String reason = "Sender bank account KYC is not completed. Mandatory KYC verification must be completed before initiating a cross-border payment.";
            PaymentRiskAssessmentEntity kycRisk = buildRiskEntity(
                    currentBankId, effectiveRef, resolvedCustomerId, "RULE-KYC-INCOMPLETE", "Sender KYC Incomplete",
                    "HIGH", 90, "BLOCK", "Compliance Review", "PRE_TRANSACTION", false, "UNDER_REVIEW",
                    reason, req.amountInr());
            attachHistoricalSnapshot(kycRisk, eligibleHistory);
            kycRisk.setRecommendedAction("Complete customer bank account KYC verification before proceeding.");
            riskRepository.save(kycRisk);
            triggered.add(kycRisk);
            emitComplianceAlert(currentBankId, effectiveRef, "Sender KYC Incomplete", reason);
            return new RiskEvaluationResult(false, "BLOCK", kycRisk, triggered);
        }

        // ── Rule 2: Sanctions, Restricted Country, Prohibited Intermediary & Fraud Beneficiary ──
        String destBankLower = (req.destinationBank() != null) ? req.destinationBank().toLowerCase() : "";
        String routePathLower = (req.routePath() != null) ? req.routePath().toLowerCase() : "";
        String recipientNameLower = (req.recipientName() != null) ? req.recipientName().toLowerCase() : "";
        String recipientBankLower = (req.recipientBankName() != null) ? req.recipientBankName().toLowerCase() : "";

        boolean sanctionsMatch = destBankLower.contains("sanctioned") || routePathLower.contains("sanctioned")
                || recipientNameLower.contains("sanctioned");
        boolean restrictedCountry = RESTRICTED_COUNTRIES.stream().anyMatch(c -> {
            String cl = c.toLowerCase();
            return destBankLower.contains(cl) || routePathLower.contains(cl) || recipientBankLower.contains(cl);
        });
        boolean prohibitedIntermediary = PROHIBITED_INTERMEDIARIES.stream().anyMatch(p ->
                routePathLower.contains(p.toLowerCase()));
        boolean fraudBeneficiary = CONFIRMED_FRAUD_BENEFICIARIES.stream().anyMatch(f ->
                recipientNameLower.contains(f.toLowerCase()));

        if (sanctionsMatch || restrictedCountry || prohibitedIntermediary || fraudBeneficiary) {
            String ruleId = fraudBeneficiary ? "RULE-FRAUD-BENEFICIARY"
                    : prohibitedIntermediary ? "RULE-PROHIBITED-INTERMEDIARY"
                    : restrictedCountry ? "RULE-RESTRICTED-DESTINATION"
                    : "RULE-OFAC-SANCTIONS";
            String ruleName = fraudBeneficiary ? "Confirmed Fraudulent Beneficiary Match"
                    : prohibitedIntermediary ? "Prohibited Intermediary Bank"
                    : restrictedCountry ? "Restricted Jurisdiction Screening"
                    : "Sanctions Screening";
            String reason = fraudBeneficiary
                    ? "Beneficiary ['" + req.recipientName() + "'] matches a confirmed fraudulent test record."
                    : prohibitedIntermediary
                    ? "Routing path ['" + req.routePath() + "'] includes a prohibited intermediary institution."
                    : "Destination institution or routing clearing node ['"
                            + req.destinationBank() + "'] matches restricted entity screening list. Prohibited under international sanctions controls.";

            PaymentRiskAssessmentEntity sanctionRisk = buildRiskEntity(
                    currentBankId, effectiveRef, resolvedCustomerId, ruleId, ruleName,
                    "HIGH", 92, "BLOCK", "Compliance Review", "PRE_TRANSACTION", false, "UNDER_REVIEW",
                    reason, req.amountInr());
            attachHistoricalSnapshot(sanctionRisk, eligibleHistory);
            riskRepository.save(sanctionRisk);
            triggered.add(sanctionRisk);
            emitComplianceAlert(currentBankId, effectiveRef, ruleName, reason);

            return new RiskEvaluationResult(false, "BLOCK", sanctionRisk, triggered);
        }

        // ── Rule 3: LRS Regulatory High-Value Cap (> configurable threshold, default INR 1,000,000) ──
        if (req.amountInr() != null && req.amountInr().compareTo(lrsBlockThresholdInr) > 0) {
            String reason = "Payment amount (INR " + req.amountInr().toPlainString()
                    + ") exceeds straight-through automated limit of INR " + lrsBlockThresholdInr.toPlainString()
                    + ". Under RBI FEMA regulations, mandatory Form A2 declaration and source-of-funds verification must be completed before release.";
            PaymentRiskAssessmentEntity highValRisk = buildRiskEntity(
                    currentBankId, effectiveRef, resolvedCustomerId, "RULE-LRS-THRESHOLD", "LRS High-Value Regulatory Cap",
                    "HIGH", 88, "BLOCK", "Compliance Review", "PRE_TRANSACTION", false, "UNDER_REVIEW",
                    reason, req.amountInr());
            attachHistoricalSnapshot(highValRisk, eligibleHistory);
            riskRepository.save(highValRisk);
            triggered.add(highValRisk);
            emitComplianceAlert(currentBankId, effectiveRef, "LRS High-Value Regulatory Cap", reason);

            return new RiskEvaluationResult(false, "BLOCK", highValRisk, triggered);
        }

        // ── Rule 4: Behavioral, 3x/5x Historical Amount & New-Customer Checks ──
        PaymentRiskAssessmentEntity behavioralRisk = evaluateBehavioralAndRouteFactors(
                currentBankId, effectiveRef, req, "Compliance Review");
        if (behavioralRisk != null && "HIGH".equalsIgnoreCase(behavioralRisk.getSeverity())) {
            saveAssessmentIfNotDuplicate(behavioralRisk);
            triggered.add(behavioralRisk);
            emitComplianceAlert(currentBankId, effectiveRef, behavioralRisk.getRuleName(), behavioralRisk.getExplanation());
            return new RiskEvaluationResult(false, behavioralRisk.getDecision(), behavioralRisk, triggered);
        }

        // ── Rule 4b: Enhanced Due Diligence Review (> configurable threshold, default INR 750,000) ──
        if (req.amountInr() != null && req.amountInr().compareTo(eddReviewThresholdInr) > 0) {
            PaymentRiskAssessmentEntity reviewRisk = buildRiskEntity(
                    currentBankId, effectiveRef, resolvedCustomerId, "RULE-CORR-DUE-DILIGENCE", "Enhanced Correspondent Due Diligence",
                    "MEDIUM", 62, "REVIEW", "Compliance Review", "PRE_TRANSACTION", false, "UNDER_REVIEW",
                    "Enhanced Due Diligence Required: This payment requires additional correspondent bank due diligence and manual compliance approval before settlement.",
                    req.amountInr());
            attachHistoricalSnapshot(reviewRisk, eligibleHistory);
            riskRepository.save(reviewRisk);
            triggered.add(reviewRisk);

            return new RiskEvaluationResult(false, "REVIEW", reviewRisk, triggered);
        }

        if (behavioralRisk != null) {
            saveAssessmentIfNotDuplicate(behavioralRisk);
            triggered.add(behavioralRisk);
            return new RiskEvaluationResult(false, "REVIEW", behavioralRisk, triggered);
        }

        // ── Rule 5: Automated Corridor Screening Pass ─────────────────────────────
        // Baseline verification passes: audit record created and approved
        boolean hasSufficientHistory = eligibleHistory.size() >= minimumHistoryCount;
        String passExplanation = hasSufficientHistory
                ? "Automated corridor screening passed. Route, recipient institution, and payment threshold verified within customer's 3x historical baseline."
                : "New Customer – No Previous Transaction History. Amount is within new-customer straight-through limit (INR "
                        + newCustomerReviewThresholdInr.toPlainString()
                        + "). Mandatory beneficiary, KYC, sanctions, destination, and regulatory checks passed.";

        PaymentRiskAssessmentEntity passRisk = buildRiskEntity(
                currentBankId, effectiveRef, resolvedCustomerId,
                "RULE-AUTOMATED-SCREENING-PASS", "Automated Corridor Screening",
                "LOW", 15, "PASS", "Compliance Review", "PRE_TRANSACTION", false, "APPROVED",
                passExplanation,
                req.amountInr());
        attachHistoricalSnapshot(passRisk, eligibleHistory);
        passRisk.setRecommendedAction("Proceed with straight-through sandbox settlement.");
        saveAssessmentIfNotDuplicate(passRisk);
        triggered.add(passRisk);

        log.info("[RiskEngine] ref={} customerId={} historyCount={} baselineType={} avg={} threshold3x={} amount={} rule={} severity={} decision={}",
                effectiveRef,
                passRisk.getCustomerId(),
                passRisk.getHistoricalCount(),
                passRisk.getBaselineType(),
                passRisk.getHistoricalAverage(),
                passRisk.getCalculatedThreshold(),
                req.amountInr(),
                passRisk.getRuleId(),
                passRisk.getSeverity(),
                passRisk.getDecision());

        return new RiskEvaluationResult(true, "PASS", passRisk, triggered);
    }

    /**
     * Sandbox Risk Simulation: allows authorized demo users to simulate risk scenarios
     * without affecting real funds. Clearly labeled as DEMO / SANDBOX SIMULATION.
     */
    public RiskAssessmentResponse simulateSandboxRisk(Map<String, Object> payload) {
        String currentBankId = BankContext.resolveBankIdOrDefault("BANK-A");
        String scenario = payload != null && payload.get("scenario") != null
                ? String.valueOf(payload.get("scenario")).trim().toUpperCase()
                : "UNUSUAL_AMOUNT";
        BigDecimal amount = (payload != null && payload.get("amountInr") instanceof Number n)
                ? BigDecimal.valueOf(n.doubleValue())
                : new BigDecimal("450000");
        String ref = (payload != null && payload.get("paymentReference") != null
                && !String.valueOf(payload.get("paymentReference")).isBlank())
                ? String.valueOf(payload.get("paymentReference")).trim()
                : "SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        String ruleId;
        String ruleName;
        String severity;
        String decision;
        String explanation;

        switch (scenario) {
            case "SANCTIONS_MATCH" -> {
                ruleId = "SIM-OFAC-SANCTIONS";
                ruleName = "Simulated Sanctions-List Match";
                severity = "HIGH";
                decision = "BLOCK";
                explanation = "[DEMO / SANDBOX SIMULATION] Simulated beneficiary/entity match against restricted sanctions test list. No real sanctions hit.";
            }
            case "RESTRICTED_DESTINATION" -> {
                ruleId = "SIM-RESTRICTED-DEST";
                ruleName = "Simulated Restricted Destination";
                severity = "HIGH";
                decision = "BLOCK";
                explanation = "[DEMO / SANDBOX SIMULATION] Simulated destination jurisdiction violates configured corridor restrictions.";
            }
            case "INTERMEDIARY_RISK" -> {
                ruleId = "SIM-INTERMEDIARY-RISK";
                ruleName = "Simulated Intermediary Bank Risk";
                severity = "HIGH";
                decision = "BLOCK";
                explanation = "[DEMO / SANDBOX SIMULATION] Simulated prohibited or high-risk correspondent intermediary bank detected on route.";
            }
            case "HIGH_FREQUENCY" -> {
                ruleId = "SIM-HIGH-FREQUENCY";
                ruleName = "Simulated High Transaction Frequency";
                severity = "MEDIUM";
                decision = "REVIEW";
                explanation = "[DEMO / SANDBOX SIMULATION] Simulated burst of international transfers within "
                        + frequencyWindowMinutes + " minutes exceeding threshold (" + frequencyMaxCount + ").";
            }
            default -> {
                ruleId = "SIM-UNUSUAL-AMOUNT";
                ruleName = "Simulated Unusual Transaction Amount";
                severity = "MEDIUM";
                decision = "REVIEW";
                explanation = "[DEMO / SANDBOX SIMULATION] Simulated transfer amount (INR " + amount.toPlainString()
                        + ") exceeds " + unusualAmountMultiplier + "x historical customer baseline.";
            }
        }

        PaymentRiskAssessmentEntity entity = buildRiskEntity(
                currentBankId, ref, "DEMO-USER", ruleId, ruleName,
                severity, "HIGH".equals(severity) ? 90 : 55, decision,
                "Sandbox Risk Simulation", "SIMULATION", true, "UNDER_REVIEW",
                explanation, amount);
        PaymentRiskAssessmentEntity saved = riskRepository.save(entity);
        if ("HIGH".equals(severity)) {
            emitComplianceAlert(currentBankId, ref, ruleName, explanation);
        }
        return toResponse(saved);
    }

    /**
     * Post-Transaction Monitoring for an already completed payment (e.g., INR 100,000 SANDBOX_COMPLETED).
     * Never falsely claims a completed payment was blocked retroactively.
     */
    public RiskAssessmentResponse assessExistingTransaction(String paymentReference) {
        if (txRepository == null) {
            throw new IllegalStateException("Transaction repository is unavailable");
        }
        CrossBorderTransactionEntity tx = txRepository.findByPaymentReference(paymentReference)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + paymentReference));
        BankContext.assertResourceBelongsToCurrentBank(tx.getBankId(), "cross-border transaction");
        return assessExistingTransactionInternal(tx);
    }

    /**
     * Scheduled automatic post-transaction monitoring for completed cross-border payments.
     * Ensures any settled transaction without a POST_TRANSACTION assessment is evaluated once.
     */
    @Scheduled(fixedDelay = 60000)
    public void runScheduledPostTransactionMonitoring() {
        if (txRepository == null || riskRepository == null) {
            return;
        }
        try {
            List<CrossBorderTransactionEntity> recent = txRepository.findAllByOrderByCreatedAtDesc();
            int checked = 0;
            for (CrossBorderTransactionEntity tx : recent) {
                if (checked >= 50) {
                    break;
                }
                String status = tx.getPaymentStatus();
                if (status == null || !status.toUpperCase().contains("COMPLETED")) {
                    continue;
                }
                String ref = tx.getPaymentReference();
                if (ref == null || ref.isBlank()) {
                    continue;
                }
                if (!riskRepository.existsByTransactionReferenceAndAssessmentTypeIgnoreCase(ref, "POST_TRANSACTION")) {
                    assessExistingTransactionInternal(tx);
                }
                checked++;
            }
        } catch (Exception ex) {
            System.err.println("[FinDecision] Scheduled post-transaction monitoring error: " + ex.getMessage());
        }
    }

    private RiskAssessmentResponse assessExistingTransactionInternal(CrossBorderTransactionEntity tx) {
        String paymentReference = tx.getPaymentReference();
        if (paymentReference != null && riskRepository.existsByTransactionReferenceAndAssessmentTypeIgnoreCase(
                paymentReference, "POST_TRANSACTION")) {
            Optional<PaymentRiskAssessmentEntity> existing = riskRepository.findByTransactionReference(paymentReference)
                    .stream()
                    .filter(r -> "POST_TRANSACTION".equalsIgnoreCase(r.getAssessmentType()))
                    .findFirst();
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        String currentBankId = tx.getBankId() != null ? tx.getBankId() : BankContext.resolveBankIdOrDefault("BANK-A");
        BigDecimal amt = tx.getPrincipalAmount() != null ? tx.getPrincipalAmount() : BigDecimal.ZERO;
        boolean alreadyCompleted = tx.getPaymentStatus() != null
                && tx.getPaymentStatus().toUpperCase().contains("COMPLETED");

        SandboxPaymentRequest syntheticReq = new SandboxPaymentRequest(
                amt, tx.getFxRate(), tx.getEstimatedRecipientAmount(), tx.getTransferFee(), tx.getIntermediaryFee(),
                tx.getSelectedRouteId() != null ? tx.getSelectedRouteId() : "ROUTE-1",
                tx.getSelectedRouteName() != null ? tx.getSelectedRouteName() : "Standard Corridor",
                tx.getRoutePath(), tx.getPayoutMethod(),
                tx.getSourceBank() != null ? tx.getSourceBank() : "HDFC Bank",
                tx.getDestinationBank() != null ? tx.getDestinationBank() : "US Beneficiary Bank",
                tx.getPaymentPurpose(), paymentReference,
                tx.getSenderName(), tx.getSenderKycStatus(), tx.getSenderAccountRef(),
                tx.getBeneficiaryName(), tx.getBeneficiaryAccountType(), tx.getDestinationBank(),
                tx.getMaskedAccountNumber(), tx.getMaskedRoutingNumber(),
                tx.getRecipientAddress(), tx.getPayoutMethod(), tx.getEnvironmentMode()
        );

        PaymentRiskAssessmentEntity mediumFactor = evaluateBehavioralAndRouteFactors(
                currentBankId, paymentReference, syntheticReq, "Post-Transaction Monitoring");

        String resolvedPostCustId = (tx.getCustomerId() != null && !tx.getCustomerId().isBlank())
                ? tx.getCustomerId().trim()
                : resolveCustomerId(tx.getSenderName());
        List<CrossBorderTransactionEntity> postHistory =
                findEligibleCustomerHistory(currentBankId, paymentReference, resolvedPostCustId, tx.getSenderName());

        PaymentRiskAssessmentEntity entity;
        if (amt.compareTo(lrsBlockThresholdInr) > 0) {
            String note = alreadyCompleted
                    ? "[POST-TRANSACTION MONITORING — AUTOMATIC] Payment was already " + tx.getPaymentStatus()
                    + ". Amount INR " + amt.toPlainString() + " exceeds LRS threshold; flagged for post-settlement compliance review (not retroactively blocked)."
                    : "Amount exceeds LRS threshold.";
            entity = buildRiskEntity(currentBankId, paymentReference, resolvedPostCustId, "RULE-POST-TX-LRS",
                    "Post-Transaction LRS Monitoring", "HIGH", 85, "REVIEW",
                    "Post-Transaction Monitoring", "POST_TRANSACTION", false, "UNDER_REVIEW", note, amt);
            attachHistoricalSnapshot(entity, postHistory);
        } else if (mediumFactor != null) {
            mediumFactor.setAssessmentType("POST_TRANSACTION");
            mediumFactor.setSimulated(false);
            if (alreadyCompleted) {
                mediumFactor.setExplanation("[POST-TRANSACTION MONITORING — AUTOMATIC] " + mediumFactor.getExplanation()
                        + " (Transaction already " + tx.getPaymentStatus() + "; recorded for post-transaction audit.)");
            }
            entity = mediumFactor;
        } else {
            String passNote = "[POST-TRANSACTION MONITORING — AUTOMATIC] Transaction of INR " + amt.toPlainString()
                    + " (" + tx.getPaymentStatus() + ") evaluated against customer history and configurable thresholds. Within normal risk parameters.";
            entity = buildRiskEntity(currentBankId, paymentReference, resolvedPostCustId, "RULE-POST-TX-PASS",
                    "Post-Transaction Monitoring Pass", "LOW", 12, "PASS",
                    "Post-Transaction Monitoring", "POST_TRANSACTION", false, "APPROVED", passNote, amt);
            attachHistoricalSnapshot(entity, postHistory);
        }

        return toResponse(riskRepository.save(entity));
    }

    private String resolveCustomerId(String senderName) {
        var principal = BankContext.getCurrentPrincipal();
        if (principal != null) {
            if (principal.getLinkedCustomerId() != null && !principal.getLinkedCustomerId().isBlank()) {
                return principal.getLinkedCustomerId().trim();
            }
            if (principal.getUserId() != null && !principal.getUserId().isBlank()) {
                return principal.getUserId().trim();
            }
            if (principal.getEmail() != null && !principal.getEmail().isBlank()) {
                return principal.getEmail().trim();
            }
        }
        if (senderName != null && !senderName.isBlank()) {
            return senderName.trim();
        }
        return "CUST-CORP";
    }

    private List<CrossBorderTransactionEntity> findEligibleCustomerHistory(
            String bankId, String currentRef, String customerId, String senderName) {
        if (txRepository == null) {
            return List.of();
        }
        String normalizedSender = senderName != null ? senderName.trim() : "";
        String normalizedCustId = customerId != null ? customerId.trim() : "";
        var principal = BankContext.getCurrentPrincipal();
        String principalLinkedCustId = (principal != null && principal.getLinkedCustomerId() != null)
                ? principal.getLinkedCustomerId().trim() : "";
        String principalUserId = (principal != null && principal.getUserId() != null)
                ? principal.getUserId().trim() : "";
        String principalEmail = (principal != null && principal.getEmail() != null)
                ? principal.getEmail().trim() : "";
        String principalDisplay = (principal != null && principal.getDisplayName() != null)
                ? principal.getDisplayName().trim() : "";

        List<CrossBorderTransactionEntity> all = txRepository.findAllByOrderByCreatedAtDesc();
        List<CrossBorderTransactionEntity> eligible = new ArrayList<>();
        List<String> excludedSummary = new ArrayList<>();

        for (CrossBorderTransactionEntity t : all) {
            String ref = t.getPaymentReference() != null ? t.getPaymentReference() : t.getTransactionId();
            if (!BankContext.matchesCurrentBank(t.getBankId())) {
                excludedSummary.add(ref + ":TENANT_MISMATCH");
                continue;
            }
            if (currentRef != null && currentRef.equalsIgnoreCase(t.getPaymentReference())) {
                excludedSummary.add(ref + ":CURRENT_PAYMENT");
                continue;
            }
            // Count ONLY successfully completed transactions; exclude failed, rejected, cancelled, pending, processing.
            String st = t.getPaymentStatus() != null ? t.getPaymentStatus().trim().toUpperCase() : "";
            boolean isCompleted = "COMPLETED".equals(st) || "SANDBOX_COMPLETED".equals(st) || "SETTLED".equals(st);
            if (!isCompleted) {
                excludedSummary.add(ref + ":STATUS_" + (st.isEmpty() ? "UNKNOWN" : st));
                continue;
            }

            String txCustId = t.getCustomerId() != null ? t.getCustomerId().trim() : "";
            String txSender = t.getSenderName() != null ? t.getSenderName().trim() : "";

            boolean matchesCustomer;
            if (!txCustId.isEmpty() && (
                    (!normalizedCustId.isEmpty() && normalizedCustId.equalsIgnoreCase(txCustId))
                    || (!principalLinkedCustId.isEmpty() && principalLinkedCustId.equalsIgnoreCase(txCustId))
                    || (!principalUserId.isEmpty() && principalUserId.equalsIgnoreCase(txCustId))
                    || (!principalEmail.isEmpty() && principalEmail.equalsIgnoreCase(txCustId)))) {
                matchesCustomer = true;
            } else if (principal != null && !principal.isCustomer()) {
                // Officer/analyst desk: match by customerId/senderName if provided, or include same-bank legacy records
                boolean isImmutableTxCustId = txCustId.startsWith("USR-") || txCustId.startsWith("CUST-");
                if (!isImmutableTxCustId) {
                    matchesCustomer = true;
                } else if (!normalizedSender.isEmpty() && !txSender.isEmpty()) {
                    matchesCustomer = normalizedSender.equalsIgnoreCase(txSender);
                } else {
                    matchesCustomer = normalizedCustId.isEmpty();
                }
            } else if (!normalizedSender.isEmpty() && !txSender.isEmpty()) {
                matchesCustomer = normalizedSender.equalsIgnoreCase(txSender)
                        || (!principalDisplay.isEmpty() && principalDisplay.equalsIgnoreCase(txSender));
            } else if (!principalDisplay.isEmpty() && !txSender.isEmpty()) {
                matchesCustomer = principalDisplay.equalsIgnoreCase(txSender);
            } else {
                matchesCustomer = false;
            }

            if (!matchesCustomer) {
                excludedSummary.add(ref + ":OTHER_CUSTOMER");
                continue;
            }
            eligible.add(t);
        }

        log.info("[RiskHistory] bankId={} customerId={} totalScanned={} eligibleCount={} excludedCount={} excludedSample={}",
                bankId, normalizedCustId, all.size(), eligible.size(), excludedSummary.size(),
                excludedSummary.size() > 8 ? excludedSummary.subList(0, 8) : excludedSummary);
        return eligible;
    }

    private BigDecimal normalizeAmountToInr(CrossBorderTransactionEntity t) {
        if (t == null || t.getPrincipalAmount() == null) {
            return BigDecimal.ZERO;
        }
        String ccy = t.getSourceCurrency() != null ? t.getSourceCurrency().trim().toUpperCase() : "INR";
        if ("USD".equals(ccy)) {
            BigDecimal rate = (t.getFxRate() != null && t.getFxRate().compareTo(BigDecimal.ZERO) > 0)
                    ? t.getFxRate()
                    : new BigDecimal("83.10");
            return t.getPrincipalAmount().multiply(rate).setScale(2, RoundingMode.HALF_UP);
        }
        return t.getPrincipalAmount();
    }

    private void attachHistoricalSnapshot(PaymentRiskAssessmentEntity entity, List<CrossBorderTransactionEntity> history) {
        int count = history != null ? history.size() : 0;
        BigDecimal total = BigDecimal.ZERO;
        List<String> refs = new ArrayList<>();
        if (history != null) {
            for (CrossBorderTransactionEntity t : history) {
                total = total.add(normalizeAmountToInr(t));
                String r = t.getPaymentReference() != null ? t.getPaymentReference() : t.getTransactionId();
                if (r != null && !r.isBlank()) {
                    refs.add(r);
                }
            }
        }
        BigDecimal avg = count > 0
                ? total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                : null;
        BigDecimal threshold = count > 0
                ? avg.multiply(BigDecimal.valueOf(unusualAmountMultiplier)).setScale(2, RoundingMode.HALF_UP)
                : null;

        entity.setHistoricalCount(count);
        entity.setHistoricalReferences(refs);
        entity.setHistoricalTotal(total);
        entity.setHistoricalAverage(avg);
        entity.setAppliedMultiplier(unusualAmountMultiplier);
        entity.setCalculatedThreshold(threshold);
        if (entity.getBaselineType() == null) {
            entity.setBaselineType(count > 0 ? "HISTORICAL_BASELINE" : "NEW_CUSTOMER_BASELINE");
        }
    }

    private PaymentRiskAssessmentEntity saveAssessmentIfNotDuplicate(PaymentRiskAssessmentEntity entity) {
        if (entity.getTransactionReference() != null && entity.getRuleId() != null
                && riskRepository.existsByTransactionReferenceAndRuleIdIgnoreCase(
                        entity.getTransactionReference(), entity.getRuleId())) {
            return riskRepository.findByTransactionReference(entity.getTransactionReference()).stream()
                    .filter(r -> entity.getRuleId().equalsIgnoreCase(r.getRuleId()))
                    .findFirst()
                    .orElse(entity);
        }
        return riskRepository.save(entity);
    }

    public Map<String, Object> buildHistoricalAnalysis(
            String paymentReference, String customerNameOrId, BigDecimal currentAmount,
            String ruleId, String severity, String explanation) {
        String resolvedCustId = resolveCustomerId(customerNameOrId);
        List<CrossBorderTransactionEntity> history = findEligibleCustomerHistory(
                BankContext.resolveBankIdOrDefault("BANK-A"), paymentReference, resolvedCustId, customerNameOrId);

        List<Map<String, Object>> prevTx = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (CrossBorderTransactionEntity t : history) {
            BigDecimal amt = normalizeAmountToInr(t);
            total = total.add(amt);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("paymentReference", t.getPaymentReference() != null ? t.getPaymentReference() : t.getTransactionId());
            row.put("amount", amt);
            row.put("currency", t.getSourceCurrency() != null ? t.getSourceCurrency() : "INR");
            row.put("status", t.getPaymentStatus());
            prevTx.add(row);
        }

        int count = history.size();
        BigDecimal avg = count > 0
                ? total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                : null;
        BigDecimal threshold = count > 0
                ? avg.multiply(BigDecimal.valueOf(unusualAmountMultiplier)).setScale(2, RoundingMode.HALF_UP)
                : ("RULE-NEW-CUSTOMER-HIGH-VALUE".equals(ruleId) ? newCustomerReviewThresholdInr : null);
        BigDecimal highThreshold = count > 0
                ? avg.multiply(BigDecimal.valueOf(highAmountMultiplier)).setScale(2, RoundingMode.HALF_UP)
                : null;
        boolean thresholdExceeded = count > 0 && threshold != null && currentAmount != null
                && currentAmount.compareTo(threshold) > 0;
        boolean highThresholdExceeded = count > 0 && highThreshold != null && currentAmount != null
                && currentAmount.compareTo(highThreshold) > 0;
        String historicalRiskSeverity = count == 0
                ? "LOW"
                : (highThresholdExceeded ? "HIGH" : (thresholdExceeded ? "MEDIUM" : "LOW"));
        String baselineType = count > 0
                ? "HISTORICAL_BASELINE"
                : "NEW_CUSTOMER_BASELINE";

        String execStatus = "PENDING";
        String complianceDecision = "REVIEW";
        if (paymentReference != null && !paymentReference.isBlank() && txRepository != null) {
            Optional<CrossBorderTransactionEntity> txOpt = txRepository.findByPaymentReference(paymentReference);
            if (txOpt.isPresent()) {
                CrossBorderTransactionEntity tx = txOpt.get();
                if (tx.getPaymentStatus() != null) execStatus = tx.getPaymentStatus();
                if (tx.getRiskDecision() != null) complianceDecision = tx.getRiskDecision();
            }
        }

        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("transactionsConsidered", count);
        analysis.put("previousTransactions", prevTx);
        analysis.put("totalHistoricalAmount", total);
        analysis.put("historicalAverage", avg);
        analysis.put("baselineType", baselineType);
        analysis.put("appliedMultiplier", unusualAmountMultiplier);
        analysis.put("calculatedThreshold", threshold);
        analysis.put("highThreshold", highThreshold);
        analysis.put("currentPaymentAmount", currentAmount != null ? currentAmount : BigDecimal.ZERO);
        analysis.put("historicalThresholdExceeded", thresholdExceeded);
        analysis.put("historicalRiskSeverity", historicalRiskSeverity);
        analysis.put("complianceDecision", complianceDecision);
        analysis.put("paymentExecutionStatus", execStatus);
        analysis.put("riskResult", (severity != null ? severity : "MEDIUM") + " — " + (ruleId != null ? ruleId : "RISK_FLAG"));
        analysis.put("explanation", "RULE-UNUSUAL-AMOUNT".equals(ruleId)
                ? "The current transaction amount exceeds the configured " + unusualAmountMultiplier
                        + "x historical transaction average. The system has therefore generated a Medium Risk recommendation requiring compliance review."
                : explanation);
        return analysis;
    }

    private PaymentRiskAssessmentEntity evaluateBehavioralAndRouteFactors(
            String bankId, String ref, SandboxPaymentRequest req, String stage) {
        if (txRepository == null || req.amountInr() == null) {
            return null;
        }
        String resolvedCustomerId = resolveCustomerId(req.senderName());
        List<CrossBorderTransactionEntity> history =
                findEligibleCustomerHistory(bankId, ref, resolvedCustomerId, req.senderName());

        if (history.size() < minimumHistoryCount) {
            if (req.amountInr().compareTo(newCustomerReviewThresholdInr) > 0) {
                PaymentRiskAssessmentEntity newCustRisk = buildRiskEntity(
                        bankId, ref, resolvedCustomerId, "RULE-NEW-CUSTOMER-HIGH-VALUE",
                        "New Customer High-Value Policy",
                        "MEDIUM", 55, "REVIEW", stage, "PRE_TRANSACTION", false, "UNDER_REVIEW",
                        "New Customer – No Previous Transaction History. Payment of INR "
                                + req.amountInr().toPlainString()
                                + " exceeds configured new-customer review threshold (INR "
                                + newCustomerReviewThresholdInr.toPlainString()
                                + ") with 0 completed prior transactions.",
                        req.amountInr());
                newCustRisk.setBaselineType("NEW_CUSTOMER_BASELINE");
                attachHistoricalSnapshot(newCustRisk, history);
                newCustRisk.setCalculatedThreshold(newCustomerReviewThresholdInr);
                newCustRisk.setRecommendedAction("Verify new-customer KYC, source of funds, and beneficiary before settlement.");
                log.info("[RiskEngine] ref={} customerId={} historyCount=0 baselineType={} avg=null threshold={} amount={} rule={} severity={} decision={}",
                        ref, resolvedCustomerId, newCustRisk.getBaselineType(), newCustomerReviewThresholdInr,
                        req.amountInr(), newCustRisk.getRuleId(), newCustRisk.getSeverity(), newCustRisk.getDecision());
                return newCustRisk;
            }
            return null;
        }

        if (!history.isEmpty()) {
            // 1. Unusual Amount vs Customer History (5x HIGH and 3x MEDIUM multipliers)
            BigDecimal sum = history.stream()
                    .map(this::normalizeAmountToInr)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avg = sum.divide(BigDecimal.valueOf(history.size()), 2, RoundingMode.HALF_UP);
            BigDecimal threshold3x = avg.multiply(BigDecimal.valueOf(unusualAmountMultiplier))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal threshold5x = avg.multiply(BigDecimal.valueOf(highAmountMultiplier))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal unusualFloor = new BigDecimal("200000");

            if (avg.compareTo(BigDecimal.ZERO) > 0
                    && req.amountInr().compareTo(unusualFloor) > 0
                    && req.amountInr().compareTo(threshold5x) > 0) {
                PaymentRiskAssessmentEntity highAmountRisk = buildRiskEntity(
                        bankId, ref, resolvedCustomerId, "RULE-UNUSUAL-AMOUNT-HIGH", "Extreme Amount vs 5x History",
                        "HIGH", 86, "BLOCK", stage, "PRE_TRANSACTION", false, "UNDER_REVIEW",
                        "Amount INR " + req.amountInr().toPlainString() + " exceeds " + highAmountMultiplier
                                + "x customer historical average (Avg: INR " + avg.toPlainString()
                                + ", 5x Threshold: INR " + threshold5x.toPlainString() + ").",
                        req.amountInr());
                attachHistoricalSnapshot(highAmountRisk, history);
                highAmountRisk.setAppliedMultiplier(highAmountMultiplier);
                highAmountRisk.setCalculatedThreshold(threshold5x);
                highAmountRisk.setRecommendedAction("Hold payment and escalate to senior compliance officer for 5x anomaly verification.");
                log.info("[RiskEngine] ref={} customerId={} historyCount={} avg={} threshold5x={} amount={} rule={} severity={} decision={}",
                        ref, highAmountRisk.getCustomerId(), history.size(), avg, threshold5x, req.amountInr(),
                        highAmountRisk.getRuleId(), highAmountRisk.getSeverity(), highAmountRisk.getDecision());
                return highAmountRisk;
            }

            if (avg.compareTo(BigDecimal.ZERO) > 0
                    && req.amountInr().compareTo(unusualFloor) > 0
                    && req.amountInr().compareTo(threshold3x) > 0) {
                PaymentRiskAssessmentEntity amountRisk = buildRiskEntity(
                        bankId, ref, resolvedCustomerId, "RULE-UNUSUAL-AMOUNT", "Unusual Amount vs History",
                        "MEDIUM", 60, "REVIEW", stage, "PRE_TRANSACTION", false, "UNDER_REVIEW",
                        "Amount INR " + req.amountInr().toPlainString() + " exceeds " + unusualAmountMultiplier
                                + "x customer historical average (Avg: INR " + avg.toPlainString()
                                + ", Threshold: INR " + threshold3x.toPlainString() + ").",
                        req.amountInr());
                attachHistoricalSnapshot(amountRisk, history);
                amountRisk.setRecommendedAction("Review unusual amount against customer baseline and approve or hold.");
                log.info("[RiskEngine] ref={} customer={} historyCount={} avg={} threshold3x={} amount={} rule={} severity={} decision={}",
                        ref, amountRisk.getCustomerId(), history.size(), avg, threshold3x, req.amountInr(),
                        amountRisk.getRuleId(), amountRisk.getSeverity(), amountRisk.getDecision());
                return amountRisk;
            }

            // 2. High Transaction Frequency check
            LocalDateTime cutoff = LocalDateTime.now().minusMinutes(frequencyWindowMinutes);
            long recentCount = history.stream()
                    .filter(t -> t.getCreatedAt() != null && t.getCreatedAt().isAfter(cutoff))
                    .count();
            if (recentCount >= frequencyMaxCount) {
                PaymentRiskAssessmentEntity freqRisk = buildRiskEntity(
                        bankId, ref, req.senderName(), "RULE-HIGH-FREQUENCY", "High Transaction Frequency",
                        "MEDIUM", 58, "REVIEW", stage, "PRE_TRANSACTION", false, "UNDER_REVIEW",
                        "Detected " + recentCount + " prior cross-border transfers within " + frequencyWindowMinutes
                                + " minutes (threshold: " + frequencyMaxCount + "). Flagged for velocity review.",
                        req.amountInr());
                attachHistoricalSnapshot(freqRisk, history);
                freqRisk.setRecommendedAction("Verify velocity pattern and confirm business justification.");
                log.info("[RiskEngine] ref={} customer={} historyCount={} avg={} threshold3x={} amount={} rule={} severity={} decision={}",
                        ref, freqRisk.getCustomerId(), history.size(), avg, threshold3x, req.amountInr(),
                        freqRisk.getRuleId(), freqRisk.getSeverity(), freqRisk.getDecision());
                return freqRisk;
            }

            // 3. New Beneficiary / Destination check
            String destBank = req.destinationBank() != null ? req.destinationBank().trim() : "";
            String recipientName = req.recipientName() != null ? req.recipientName().trim() : "";
            if (!destBank.isEmpty() || !recipientName.isEmpty()) {
                boolean seenBefore = !recipientName.isEmpty()
                        ? history.stream().anyMatch(t -> recipientName.equalsIgnoreCase(t.getBeneficiaryName()))
                        : history.stream().anyMatch(t -> destBank.equalsIgnoreCase(t.getDestinationBank()));
                if (!seenBefore && req.amountInr().compareTo(new BigDecimal("250000")) > 0) {
                    String benExplanation = "Historical Threshold Exceeded: NO (INR "
                            + req.amountInr().toPlainString() + " <= 3x Baseline INR " + threshold3x.toPlainString()
                            + "). Independent compliance rule: First-time beneficiary or destination institution ['"
                            + (!recipientName.isEmpty() ? recipientName : destBank)
                            + "'] requires manual verification.";
                    PaymentRiskAssessmentEntity benRisk = buildRiskEntity(
                            bankId, ref, resolvedCustomerId, "RULE-NEW-BENEFICIARY", "New Beneficiary / Destination",
                            "MEDIUM", 48, "REVIEW", stage, "PRE_TRANSACTION", false, "UNDER_REVIEW",
                            benExplanation,
                            req.amountInr());
                    attachHistoricalSnapshot(benRisk, history);
                    benRisk.setRecommendedAction("Verify beneficiary onboarding and destination bank details.");
                    log.info("[RiskEngine] ref={} customer={} historyCount={} avg={} threshold3x={} amount={} rule={} severity={} decision={}",
                            ref, benRisk.getCustomerId(), history.size(), avg, threshold3x, req.amountInr(),
                            benRisk.getRuleId(), benRisk.getSeverity(), benRisk.getDecision());
                    return benRisk;
                }
            }
        }
        return null;
    }

    private PaymentRiskAssessmentEntity buildRiskEntity(
            String bankId, String ref, String customerId, String ruleId, String ruleName,
            String severity, int riskScore, String decision, String stage,
            String assessmentType, boolean simulated, String resolutionStatus,
            String explanation, BigDecimal amount) {
        PaymentRiskAssessmentEntity entity = new PaymentRiskAssessmentEntity();
        entity.setBankId(bankId);
        entity.setAssessmentId("RISK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        entity.setTransactionReference(ref);
        entity.setCustomerId(customerId != null && !customerId.isBlank() ? customerId : "CUST-CORP");
        entity.setRuleId(ruleId);
        entity.setRuleName(ruleName);
        entity.setSeverity(severity);
        entity.setRiskScore(riskScore);
        entity.setDecision(decision);
        entity.setExplanation(explanation);
        entity.setStage(stage);
        entity.setAssessmentType(assessmentType);
        entity.setSimulated(simulated);
        entity.setResolutionStatus(resolutionStatus);
        entity.setCountryCorridor("India-to-USA");
        entity.setAmount(amount);
        entity.setCurrency("INR");
        entity.setAssessmentTimestamp(LocalDateTime.now());
        return entity;
    }

    private void emitComplianceAlert(String bankId, String ref, String title, String message) {
        if (alertRepository == null) return;
        try {
            FinviewAlertDocument alert = FinviewAlertDocument.builder()
                    .bankId(bankId)
                    .module("CROSS_BORDER")
                    .severity("HIGH")
                    .title(title + " (" + ref + ")")
                    .message(message)
                    .acknowledged(false)
                    .createdAt(Instant.now())
                    .build();
            alertRepository.save(alert);
        } catch (Exception ignored) {
        }
    }

    /**
     * Resolves an existing risk assessment (e.g. APPROVED, DISMISSED, FLAGGED).
     */
    public Optional<RiskAssessmentResponse> resolveRisk(String assessmentId, String action, String notes, String reviewer) {
        Optional<PaymentRiskAssessmentEntity> opt = riskRepository.findByAssessmentId(assessmentId);
        if (opt.isEmpty()) return Optional.empty();

        PaymentRiskAssessmentEntity entity = opt.get();
        BankContext.assertResourceBelongsToCurrentBank(entity.getBankId(), "risk assessment");
        entity.setResolutionStatus(action != null ? action.toUpperCase() : "RESOLVED");
        entity.setResolutionNotes(notes);
        entity.setResolvedBy(reviewer != null ? reviewer : "Compliance Officer");
        entity.setResolvedAt(LocalDateTime.now());

        PaymentRiskAssessmentEntity saved = riskRepository.save(entity);
        resolveRisksForTransaction(entity.getTransactionReference(), action, notes, reviewer);
        return Optional.of(toResponse(saved));
    }

    public int resolveRisksForTransaction(String paymentReference, String action, String notes, String reviewer) {
        if (paymentReference == null || paymentReference.isBlank()) return 0;
        String resolvedStatus = action != null ? action.toUpperCase() : "RESOLVED";
        String resolvedBy = (reviewer != null && !reviewer.isBlank()) ? reviewer : "Compliance Officer";
        LocalDateTime now = LocalDateTime.now();
        int updated = 0;
        for (PaymentRiskAssessmentEntity item : riskRepository.findByTransactionReference(paymentReference)) {
            if ("UNDER_REVIEW".equalsIgnoreCase(item.getResolutionStatus())) {
                item.setResolutionStatus(resolvedStatus);
                item.setResolutionNotes(notes);
                item.setResolvedBy(resolvedBy);
                item.setResolvedAt(now);
                riskRepository.save(item);
                updated++;
            }
        }
        return updated;
    }

    private PaymentRisk toPaymentRisk(PaymentRiskAssessmentEntity e) {
        long mins = 60;
        if (e.getAssessmentTimestamp() != null) {
            mins = Math.max(1, Duration.between(e.getAssessmentTimestamp(), LocalDateTime.now()).toMinutes());
        }
        return new PaymentRisk(
                e.getTransactionReference() != null ? e.getTransactionReference() : e.getAssessmentId(),
                e.getStage() != null ? e.getStage() : "Compliance Review",
                e.getSeverity() != null ? e.getSeverity() : "Medium",
                e.getResolutionStatus() != null ? e.getResolutionStatus() : "UNDER_REVIEW",
                e.getExplanation() != null ? e.getExplanation() : e.getRuleName(),
                "Review regulatory compliance and correspondent bank details",
                mins,
                e.getAssessmentTimestamp() != null ? e.getAssessmentTimestamp() : LocalDateTime.now()
        );
    }

    private RiskAssessmentResponse toResponse(PaymentRiskAssessmentEntity e) {
        long mins = 60;
        if (e.getAssessmentTimestamp() != null) {
            mins = Math.max(1, Duration.between(e.getAssessmentTimestamp(), LocalDateTime.now()).toMinutes());
        }
        return new RiskAssessmentResponse(
                e.getAssessmentId(),
                e.getTransactionReference(),
                e.getRuleId(),
                e.getRuleName(),
                e.getSeverity(),
                e.getSeverity(),
                e.getDecision(),
                e.getResolutionStatus(),
                e.getStage(),
                e.getExplanation(),
                "Review regulatory compliance and correspondent bank details",
                e.getCountryCorridor(),
                e.getAmount(),
                e.getCurrency(),
                mins,
                e.getResolutionStatus(),
                e.getResolvedBy(),
                e.getResolvedAt(),
                e.getAssessmentTimestamp()
        );
    }

    public record RiskEvaluationResult(
            boolean passed,
            String decision,
            PaymentRiskAssessmentEntity primaryRisk,
            List<PaymentRiskAssessmentEntity> triggeredRisks
    ) {
        public boolean isBlocked() {
            return "BLOCK".equalsIgnoreCase(decision);
        }

        public boolean isReviewRequired() {
            return "REVIEW".equalsIgnoreCase(decision);
        }
    }
}