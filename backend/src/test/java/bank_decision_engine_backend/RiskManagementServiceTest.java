package bank_decision_engine_backend;

import bank_decision_engine_backend.model.PaymentRisk;
import bank_decision_engine_backend.model.RiskAssessmentResponse;
import bank_decision_engine_backend.model.SandboxPaymentRequest;
import bank_decision_engine_backend.model.entity.CrossBorderTransactionEntity;
import bank_decision_engine_backend.model.entity.PaymentRiskAssessmentEntity;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.PaymentRiskAssessmentRepository;
import bank_decision_engine_backend.service.RiskManagementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Tests for {@link RiskManagementService}.
 *
 * Verifies:
 * 1. An unrelated old HIGH / UNDER_REVIEW risk does not automatically block every payment.
 * 2. High-value transactions exceeding the LRS threshold (> INR 1,000,000) trigger a BLOCK decision.
 * 3. Transactions requiring enhanced due diligence (> INR 750,000) trigger a REVIEW decision (never silently approved).
 * 4. Destination banks or routes matching sanctions triggers a BLOCK decision.
 * 5. Resubmitting an unresolved flagged payment reference is blocked.
 * 6. Eligible payments pass automated screening with APPROVED audit trail.
 * 7. Risk resolution updates status, notes, and reviewer.
 */
class RiskManagementServiceTest {

    private PaymentRiskAssessmentRepository riskRepository;
    private RiskManagementService riskService;

    @BeforeEach
    void setUp() {
        riskRepository = mock(PaymentRiskAssessmentRepository.class);
        riskService = new RiskManagementService(riskRepository);

        // By default, saving an entity returns the same entity
        when(riskRepository.save(any(PaymentRiskAssessmentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Unrelated old HIGH/UNDER_REVIEW risk record in database does NOT block an independent payment")
    void oldUnrelatedHighRisk_doesNotBlockNewPayment() {
        // Mock an old unrelated seed/demo record in DB
        PaymentRiskAssessmentEntity oldRisk = new PaymentRiskAssessmentEntity();
        oldRisk.setAssessmentId("RISK-OLD-01");
        oldRisk.setTransactionReference("SBX-INIT-02");
        oldRisk.setSeverity("HIGH");
        oldRisk.setResolutionStatus("UNDER_REVIEW");
        oldRisk.setDecision("BLOCK");

        when(riskRepository.findAllByOrderByAssessmentTimestampDesc()).thenReturn(List.of(oldRisk));
        // The new payment has a DIFFERENT reference, so exists check for new reference returns false
        when(riskRepository.existsByTransactionReferenceAndDecisionIgnoreCaseAndResolutionStatusIgnoreCase(
                eq("SBX-NEW-999"), eq("BLOCK"), eq("UNDER_REVIEW"))).thenReturn(false);

        SandboxPaymentRequest req = createPaymentRequest(new BigDecimal("500000"), "JPMorgan Chase", "India-to-USA");

        RiskManagementService.RiskEvaluationResult result = riskService.evaluatePreFlightRisk(req, "SBX-NEW-999");

        assertTrue(result.passed(), "Payment within threshold to standard bank should pass");
        assertEquals("PASS", result.decision());
        assertEquals("RULE-AUTOMATED-SCREENING-PASS", result.primaryRisk().getRuleId());
        assertEquals("APPROVED", result.primaryRisk().getResolutionStatus());
        verify(riskRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("Payment exceeding LRS threshold (> INR 1,000,000) triggers a BLOCK decision")
    void amountExceedingLrsCap_triggersBlockDecision() {
        SandboxPaymentRequest req = createPaymentRequest(new BigDecimal("1500000"), "Bank of America", "India-to-USA");

        RiskManagementService.RiskEvaluationResult result = riskService.evaluatePreFlightRisk(req, "SBX-LRS-01");

        assertFalse(result.passed(), "High-value payment must not pass straight-through");
        assertTrue(result.isBlocked());
        assertEquals("BLOCK", result.decision());
        assertEquals("RULE-LRS-THRESHOLD", result.primaryRisk().getRuleId());
        assertEquals("HIGH", result.primaryRisk().getSeverity());
        assertEquals("UNDER_REVIEW", result.primaryRisk().getResolutionStatus());
        assertTrue(result.primaryRisk().getExplanation().contains("exceeds straight-through automated limit"));
        verify(riskRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("Payment requiring enhanced review (> INR 750,000) is NOT silently approved")
    void amountRequiringDueDiligence_triggersReviewDecision() {
        SandboxPaymentRequest req = createPaymentRequest(new BigDecimal("850000"), "Citibank NA", "India-to-USA");

        RiskManagementService.RiskEvaluationResult result = riskService.evaluatePreFlightRisk(req, "SBX-EDD-01");

        assertFalse(result.passed(), "Payment requiring review must NOT be silently approved");
        assertTrue(result.isReviewRequired());
        assertEquals("REVIEW", result.decision());
        assertEquals("RULE-CORR-DUE-DILIGENCE", result.primaryRisk().getRuleId());
        assertEquals("MEDIUM", result.primaryRisk().getSeverity());
        assertEquals("UNDER_REVIEW", result.primaryRisk().getResolutionStatus());
        verify(riskRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("Destination bank matching sanctions triggers a BLOCK decision")
    void destinationBankSanctioned_triggersBlockDecision() {
        SandboxPaymentRequest req = createPaymentRequest(new BigDecimal("200000"), "Sanctioned Entity Bank Ltd", "India-to-USA");

        RiskManagementService.RiskEvaluationResult result = riskService.evaluatePreFlightRisk(req, "SBX-SANC-01");

        assertFalse(result.passed());
        assertTrue(result.isBlocked());
        assertEquals("BLOCK", result.decision());
        assertEquals("RULE-OFAC-SANCTIONS", result.primaryRisk().getRuleId());
        assertEquals("HIGH", result.primaryRisk().getSeverity());
        assertTrue(result.primaryRisk().getExplanation().contains("restricted entity screening list"));
        verify(riskRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("Resubmitting a payment reference with an unresolved BLOCK is blocked")
    void resubmissionOfUnresolvedBlockedPayment_isBlocked() {
        String existingRef = "SBX-FLAGGED-01";
        when(riskRepository.existsByTransactionReferenceAndDecisionIgnoreCaseAndResolutionStatusIgnoreCase(
                eq(existingRef), eq("BLOCK"), eq("UNDER_REVIEW"))).thenReturn(true);

        SandboxPaymentRequest req = createPaymentRequest(new BigDecimal("300000"), "Wells Fargo", "India-to-USA");

        RiskManagementService.RiskEvaluationResult result = riskService.evaluatePreFlightRisk(req, existingRef);

        assertFalse(result.passed());
        assertTrue(result.isBlocked());
        assertEquals("BLOCK", result.decision());
        assertEquals("RULE-RESUBMISSION-FLAG", result.primaryRisk().getRuleId());
        assertTrue(result.primaryRisk().getExplanation().contains("previous risk flag"));
    }

    @Test
    @DisplayName("Resolving a risk assessment updates status, reviewer, and notes")
    void resolveRisk_updatesEntityFields() {
        PaymentRiskAssessmentEntity existing = new PaymentRiskAssessmentEntity();
        existing.setAssessmentId("RISK-TEST-99");
        existing.setResolutionStatus("UNDER_REVIEW");

        when(riskRepository.findByAssessmentId("RISK-TEST-99")).thenReturn(Optional.of(existing));

        Optional<RiskAssessmentResponse> resp = riskService.resolveRisk("RISK-TEST-99", "APPROVED", "KYC verified by ops", "Compliance Officer Anita");

        assertTrue(resp.isPresent());
        assertEquals("APPROVED", existing.getResolutionStatus());
        assertEquals("KYC verified by ops", existing.getResolutionNotes());
        assertEquals("Compliance Officer Anita", existing.getResolvedBy());
        assertNotNull(existing.getResolvedAt());
    }

    @Test
    @DisplayName("getActiveRisks returns mapped PaymentRisk list")
    void getActiveRisks_returnsMappedList() {
        PaymentRiskAssessmentEntity entity = new PaymentRiskAssessmentEntity();
        entity.setAssessmentId("RISK-01");
        entity.setTransactionReference("SBX-01");
        entity.setSeverity("HIGH");
        entity.setResolutionStatus("UNDER_REVIEW");
        entity.setAssessmentTimestamp(LocalDateTime.now());

        when(riskRepository.findAllByOrderByAssessmentTimestampDesc()).thenReturn(List.of(entity));

        List<PaymentRisk> risks = riskService.getActiveRisks();
        assertEquals(1, risks.size());
        assertEquals("SBX-01", risks.get(0).transactionId());
        assertEquals("HIGH", risks.get(0).riskLevel());
    }

    @Test
    @DisplayName("3x historical multiplier detects MEDIUM risk for 350k and 425k when 6-tx average is 106,666.67")
    void historical3xMultiplier_detectsMediumRiskFor350kAnd425k() {
        CrossBorderTransactionRepository txRepo = mock(CrossBorderTransactionRepository.class);
        RiskManagementService serviceWithHistory = new RiskManagementService(riskRepository, txRepo, null);

        List<BigDecimal> priorAmounts = List.of(
                new BigDecimal("100000"),
                new BigDecimal("100000"),
                new BigDecimal("120000"),
                new BigDecimal("80000"),
                new BigDecimal("140000"),
                new BigDecimal("100000")
        ); // Sum = 640,000, Avg = 106,666.67, 3x Threshold = 320,000.01
        List<CrossBorderTransactionEntity> history = new java.util.ArrayList<>();
        for (int i = 0; i < priorAmounts.size(); i++) {
            CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
            tx.setPaymentReference("SBX-HIST-" + i);
            tx.setSenderName("Acme Corp India Private Limited");
            tx.setDestinationBank("JPMorgan Chase");
            tx.setPrincipalAmount(priorAmounts.get(i));
            tx.setSourceCurrency("INR");
            tx.setPaymentStatus("SANDBOX_COMPLETED");
            tx.setCreatedAt(LocalDateTime.now().minusDays(i + 1));
            history.add(tx);
        }
        when(txRepo.findAllByOrderByCreatedAtDesc()).thenReturn(history);

        SandboxPaymentRequest req350k = createPaymentRequestWithSender(
                new BigDecimal("350000"), "Acme Corp India Private Limited", "JPMorgan Chase");
        RiskManagementService.RiskEvaluationResult res350k = serviceWithHistory.evaluatePreFlightRisk(req350k, "SBX-350K");
        assertFalse(res350k.passed());
        assertEquals("REVIEW", res350k.decision());
        assertEquals("MEDIUM", res350k.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT", res350k.primaryRisk().getRuleId());
        assertEquals(6, res350k.primaryRisk().getHistoricalCount());
        assertEquals(3.0, res350k.primaryRisk().getAppliedMultiplier());

        SandboxPaymentRequest req425k = createPaymentRequestWithSender(
                new BigDecimal("425000"), "Acme Corp India Private Limited", "JPMorgan Chase");
        RiskManagementService.RiskEvaluationResult res425k = serviceWithHistory.evaluatePreFlightRisk(req425k, "SBX-425K");
        assertFalse(res425k.passed());
        assertEquals("REVIEW", res425k.decision());
        assertEquals("MEDIUM", res425k.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT", res425k.primaryRisk().getRuleId());

        SandboxPaymentRequest req200k = createPaymentRequestWithSender(
                new BigDecimal("200000"), "Acme Corp India Private Limited", "JPMorgan Chase");
        RiskManagementService.RiskEvaluationResult res200k = serviceWithHistory.evaluatePreFlightRisk(req200k, "SBX-200K");
        assertTrue(res200k.passed());
        assertEquals("PASS", res200k.decision());
        assertEquals("LOW", res200k.primaryRisk().getSeverity());
        assertEquals("HISTORICAL_BASELINE", res200k.primaryRisk().getBaselineType());
    }

    @Test
    @DisplayName("Test A: 5-tx history totaling 440,000 (avg 88,000, 3x 264,000) flags 700,000 as MEDIUM")
    void testA_validHistoryFiveTx_flags700kAsMedium() {
        CrossBorderTransactionRepository txRepo = mock(CrossBorderTransactionRepository.class);
        RiskManagementService serviceWithHistory = new RiskManagementService(riskRepository, txRepo, null);

        List<BigDecimal> amounts = List.of(
                new BigDecimal("100000"),
                new BigDecimal("100000"),
                new BigDecimal("50000"),
                new BigDecimal("40000"),
                new BigDecimal("150000")
        ); // Total = 440,000, Count = 5, Avg = 88,000, 3x = 264,000
        List<CrossBorderTransactionEntity> history = new java.util.ArrayList<>();
        for (int i = 0; i < amounts.size(); i++) {
            CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
            tx.setPaymentReference("SBX-HITESH-" + i);
            tx.setSenderName("Hitesh Dharva");
            tx.setDestinationBank("Correspondent Bank B");
            tx.setPrincipalAmount(amounts.get(i));
            tx.setSourceCurrency("INR");
            tx.setPaymentStatus("SANDBOX_COMPLETED");
            tx.setCreatedAt(LocalDateTime.now().minusDays(i + 1));
            history.add(tx);
        }
        when(txRepo.findAllByOrderByCreatedAtDesc()).thenReturn(history);

        SandboxPaymentRequest req350k = createPaymentRequestWithSender(
                new BigDecimal("350000"), "Hitesh Dharva", "Correspondent Bank B");
        RiskManagementService.RiskEvaluationResult resMed = serviceWithHistory.evaluatePreFlightRisk(req350k, "SBX-350K-HITESH");

        assertFalse(resMed.passed());
        assertEquals("REVIEW", resMed.decision());
        assertEquals("MEDIUM", resMed.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT", resMed.primaryRisk().getRuleId());
        assertEquals("HISTORICAL_BASELINE", resMed.primaryRisk().getBaselineType());
        assertEquals(5, resMed.primaryRisk().getHistoricalCount());
        assertEquals(0, new BigDecimal("88000.00").compareTo(resMed.primaryRisk().getHistoricalAverage()));
        assertEquals(0, new BigDecimal("264000.00").compareTo(resMed.primaryRisk().getCalculatedThreshold()));

        SandboxPaymentRequest req700k = createPaymentRequestWithSender(
                new BigDecimal("700000"), "Hitesh Dharva", "Correspondent Bank B");
        RiskManagementService.RiskEvaluationResult resHigh = serviceWithHistory.evaluatePreFlightRisk(req700k, "SBX-700K");

        assertFalse(resHigh.passed());
        assertEquals("BLOCK", resHigh.decision());
        assertEquals("HIGH", resHigh.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT-HIGH", resHigh.primaryRisk().getRuleId());
        assertEquals(5.0, resHigh.primaryRisk().getAppliedMultiplier());
        assertEquals(0, new BigDecimal("440000.00").compareTo(resHigh.primaryRisk().getCalculatedThreshold()));
    }

    @Test
    @DisplayName("Test B: Zero history applies NEW_CUSTOMER_BASELINE for 700,000 and INSUFFICIENT_HISTORY for 150,000")
    void testB_zeroHistory_appliesNewCustomerPolicyWithoutFakeAverage() {
        CrossBorderTransactionRepository txRepo = mock(CrossBorderTransactionRepository.class);
        when(txRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        RiskManagementService serviceWithHistory = new RiskManagementService(riskRepository, txRepo, null);

        SandboxPaymentRequest req700k = createPaymentRequestWithSender(
                new BigDecimal("700000"), "New Customer Zero", "Correspondent Bank B");
        RiskManagementService.RiskEvaluationResult res700k = serviceWithHistory.evaluatePreFlightRisk(req700k, "SBX-NEW-700K");

        assertFalse(res700k.passed());
        assertEquals("REVIEW", res700k.decision());
        assertEquals("MEDIUM", res700k.primaryRisk().getSeverity());
        assertEquals("RULE-NEW-CUSTOMER-HIGH-VALUE", res700k.primaryRisk().getRuleId());
        assertEquals("NEW_CUSTOMER_BASELINE", res700k.primaryRisk().getBaselineType());
        assertNull(res700k.primaryRisk().getHistoricalAverage());
        assertEquals(0, res700k.primaryRisk().getHistoricalCount());
        assertEquals(0, new BigDecimal("250000").compareTo(res700k.primaryRisk().getCalculatedThreshold()));

        SandboxPaymentRequest req150k = createPaymentRequestWithSender(
                new BigDecimal("150000"), "New Customer Zero", "Correspondent Bank B");
        RiskManagementService.RiskEvaluationResult res150k = serviceWithHistory.evaluatePreFlightRisk(req150k, "SBX-NEW-150K");

        assertTrue(res150k.passed());
        assertEquals("LOW", res150k.primaryRisk().getSeverity());
        assertEquals("INSUFFICIENT_HISTORY", res150k.primaryRisk().getBaselineType());
        assertNull(res150k.primaryRisk().getHistoricalAverage());
        assertNull(res150k.primaryRisk().getCalculatedThreshold());
        assertTrue(res150k.primaryRisk().getExplanation().contains("INSUFFICIENT TRANSACTION HISTORY"));
    }

    @Test
    @DisplayName("5x historical multiplier flags extreme anomaly (> 1,332,500 on 266,500 avg) as HIGH")
    void high5xMultiplier_detectsHighRiskForExtremeAmount() {
        CrossBorderTransactionRepository txRepo = mock(CrossBorderTransactionRepository.class);
        RiskManagementService serviceWithHistory = new RiskManagementService(riskRepository, txRepo, null);

        List<BigDecimal> amounts = List.of(
                new BigDecimal("266500"),
                new BigDecimal("266500"),
                new BigDecimal("266500")
        ); // Avg = 266,500, 3x = 799,500, 5x = 1,332,500
        List<CrossBorderTransactionEntity> history = new java.util.ArrayList<>();
        for (int i = 0; i < amounts.size(); i++) {
            CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
            tx.setPaymentReference("SBX-5X-" + i);
            tx.setSenderName("Corporate Baseline Co");
            tx.setDestinationBank("Correspondent Bank A");
            tx.setPrincipalAmount(amounts.get(i));
            tx.setSourceCurrency("INR");
            tx.setPaymentStatus("SANDBOX_COMPLETED");
            tx.setCreatedAt(LocalDateTime.now().minusDays(i + 1));
            history.add(tx);
        }
        when(txRepo.findAllByOrderByCreatedAtDesc()).thenReturn(history);

        SandboxPaymentRequest req850k = createPaymentRequestWithSender(
                new BigDecimal("850000"), "Corporate Baseline Co", "Correspondent Bank A");
        RiskManagementService.RiskEvaluationResult res850k = serviceWithHistory.evaluatePreFlightRisk(req850k, "SBX-850K");
        assertFalse(res850k.passed());
        assertEquals("MEDIUM", res850k.primaryRisk().getSeverity());

        // 1,332,501 exceeds 5x threshold (1,332,500) -> HIGH severity via 5x rule (if LRS cap is raised or evaluated before LRS in demo)
        serviceWithHistory.updateRiskConfig(java.util.Map.of("lrsBlockThresholdInr", 5000000));
        SandboxPaymentRequest req1332501 = createPaymentRequestWithSender(
                new BigDecimal("1332501"), "Corporate Baseline Co", "Correspondent Bank A");
        RiskManagementService.RiskEvaluationResult resHigh = serviceWithHistory.evaluatePreFlightRisk(req1332501, "SBX-5X-HIGH");
        assertFalse(resHigh.passed());
        assertEquals("HIGH", resHigh.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT-HIGH", resHigh.primaryRisk().getRuleId());
        assertEquals(5.0, resHigh.primaryRisk().getAppliedMultiplier());
    }

    @Test
    @DisplayName("11 eligible transactions (avg 762,246) classify 700,000 as LOW and never trigger new-customer fallback")
    void elevenHistoricalTransactions_classifies700kAsLowWithoutNewCustomerFallback() {
        CrossBorderTransactionRepository txRepo = mock(CrossBorderTransactionRepository.class);
        RiskManagementService serviceWithHistory = new RiskManagementService(riskRepository, txRepo, null);

        // 11 transactions totaling 8,384,706 -> average = 762,246.00, 3x = 2,286,738.00
        List<CrossBorderTransactionEntity> history = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) {
            CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
            tx.setPaymentReference("SBX-11TX-" + i);
            tx.setCustomerId("Hitesh Dharva");
            tx.setSenderName("Hitesh Dharva");
            tx.setDestinationBank("Correspondent Bank A");
            tx.setPrincipalAmount(new BigDecimal("762246"));
            tx.setSourceCurrency("INR");
            tx.setPaymentStatus("SANDBOX_COMPLETED");
            tx.setCreatedAt(LocalDateTime.now().minusDays(i + 1));
            history.add(tx);
        }
        when(txRepo.findAllByOrderByCreatedAtDesc()).thenReturn(history);

        SandboxPaymentRequest req700k = createPaymentRequestWithSender(
                new BigDecimal("700000"), "Hitesh Dharva", "Correspondent Bank A");
        RiskManagementService.RiskEvaluationResult res = serviceWithHistory.evaluatePreFlightRisk(req700k, "SBX-700K-11TX");

        assertTrue(res.passed(), "700k is well below 3x threshold (2,286,738) and must pass as LOW");
        assertEquals("PASS", res.decision());
        assertEquals("LOW", res.primaryRisk().getSeverity());
        assertEquals("RULE-AUTOMATED-SCREENING-PASS", res.primaryRisk().getRuleId());
        assertEquals("HISTORICAL_BASELINE", res.primaryRisk().getBaselineType());
        assertEquals(11, res.primaryRisk().getHistoricalCount());
        assertEquals(0, new BigDecimal("762246.00").compareTo(res.primaryRisk().getHistoricalAverage()));
        assertEquals(0, new BigDecimal("2286738.00").compareTo(res.primaryRisk().getCalculatedThreshold()));
    }

    private SandboxPaymentRequest createPaymentRequestWithSender(BigDecimal amount, String senderName, String destinationBank) {
        return new SandboxPaymentRequest(
                amount,
                new BigDecimal("83.10"),
                amount.divide(new BigDecimal("83.10"), 2, java.math.RoundingMode.HALF_UP),
                new BigDecimal("450.00"),
                new BigDecimal("150.00"),
                "ROUTE-A",
                "SBI Direct Clearing",
                "Direct",
                "FEDWIRE",
                "State Bank of India",
                destinationBank,
                "Commercial Invoice Settlement",
                null,
                senderName,
                "VERIFIED_DEMO_KYC",
                "HDFC-4321",
                "TechForward Global LLC",
                "CHECKING",
                destinationBank,
                "****9012",
                "021*****1",
                "New York, NY",
                "FEDWIRE",
                "MOCK_SIMULATION"
        );
    }

    private SandboxPaymentRequest createPaymentRequest(BigDecimal amount, String destinationBank, String corridor) {
        return new SandboxPaymentRequest(
                amount,
                null,
                new BigDecimal("83.10"),
                new BigDecimal("450.00"),
                new BigDecimal("150.00"),
                "ROUTE-A",
                "SBI Direct Clearing",
                "Direct",
                "Same Day",
                "State Bank of India",
                destinationBank,
                "Commercial Invoice Settlement",
                null
        );
    }
}
