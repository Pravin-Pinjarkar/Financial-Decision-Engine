package bank_decision_engine_backend;

import bank_decision_engine_backend.model.SandboxPaymentRequest;
import bank_decision_engine_backend.model.entity.CrossBorderTransactionEntity;
import bank_decision_engine_backend.model.entity.PaymentRiskAssessmentEntity;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.PaymentRiskAssessmentRepository;
import bank_decision_engine_backend.service.RiskManagementService;
import com.finview.platform.model.FinviewRole;
import com.finview.platform.security.FinviewPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RiskManagementHistoryTest {

    @Mock
    private PaymentRiskAssessmentRepository riskRepository;
    @Mock
    private CrossBorderTransactionRepository txRepository;

    private RiskManagementService riskService;

    @BeforeEach
    void setUp() {
        riskService = new RiskManagementService(riskRepository, txRepository, null);
        FinviewPrincipal principal = new FinviewPrincipal(
                "USR-CUST-1", "alice@bank.test", "Alice Corp",
                FinviewRole.CUSTOMER, "BANK-A", "Bank A", "CUST-A-1001"
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
        when(riskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private SandboxPaymentRequest buildRequest(BigDecimal amount, String recipientName, String kycStatus) {
        return new SandboxPaymentRequest(
                amount, new BigDecimal("83.10"), new BigDecimal("1200.00"),
                new BigDecimal("500"), BigDecimal.ZERO,
                "ROUTE-1", "Fedwire Direct", "SBI -> Citi -> Fedwire", "FEDWIRE",
                "State Bank of India", "Citibank NA", "Supplier Invoice", "SBX-CURRENT",
                "Alice Corp", kycStatus, "ACC-001",
                recipientName, "BUSINESS", "Citibank NA",
                "XXXX1234", "021000089", "New York, NY", "FEDWIRE", "MOCK_SIMULATION"
        );
    }

    private CrossBorderTransactionEntity buildTx(String ref, String custId, BigDecimal amount, String status, String beneficiary) {
        CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
        tx.setBankId("BANK-A");
        tx.setPaymentReference(ref);
        tx.setCustomerId(custId);
        tx.setSenderName("Alice Corp");
        tx.setPrincipalAmount(amount);
        tx.setSourceCurrency("INR");
        tx.setPaymentStatus(status);
        tx.setBeneficiaryName(beneficiary);
        tx.setDestinationBank("Citibank NA");
        tx.setCreatedAt(LocalDateTime.now().minusDays(2));
        return tx;
    }

    @Test
    void newCustomerHasZeroHistoryAndNewCustomerBaseline() {
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        var result = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("50000"), "Acme US", "YES"), "SBX-CURRENT");

        assertFalse(result.isBlocked());
        assertEquals("PASS", result.decision());
        PaymentRiskAssessmentEntity assessment = result.primaryRisk();
        assertEquals(0, assessment.getHistoricalCount());
        assertNull(assessment.getHistoricalAverage());
        assertEquals("NEW_CUSTOMER_BASELINE", assessment.getBaselineType());
    }

    @Test
    void existingCustomerFiveCompletedTransactionsComputesExactAverage() {
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-1", "CUST-A-1001", new BigDecimal("100000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-2", "USR-CUST-1", new BigDecimal("120000"), "COMPLETED", "Acme US"),
                buildTx("SBX-3", "CUST-A-1001", new BigDecimal("80000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-4", "CUST-A-1001", new BigDecimal("100000"), "COMPLETED", "Acme US"),
                buildTx("SBX-5", "CUST-A-1001", new BigDecimal("100000"), "SANDBOX_COMPLETED", "Acme US")
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        var result = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("110000"), "Acme US", "YES"), "SBX-CURRENT");
        assertEquals("PASS", result.decision());
        assertEquals(5, result.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("100000.00"), result.primaryRisk().getHistoricalAverage());
        assertEquals("HISTORICAL_BASELINE", result.primaryRisk().getBaselineType());
    }

    @Test
    void unusualTransactionTriggersDeviationReview() {
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-1", "CUST-A-1001", new BigDecimal("50000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-2", "CUST-A-1001", new BigDecimal("50000"), "COMPLETED", "Acme US")
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        // 220,000 > 3x * 50,000 (= 150,000) and > 200,000 floor -> MEDIUM REVIEW
        var result = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("220000"), "Acme US", "YES"), "SBX-CURRENT");
        assertEquals("REVIEW", result.decision());
        assertEquals("MEDIUM", result.primaryRisk().getSeverity());
        assertEquals("RULE-UNUSUAL-AMOUNT", result.primaryRisk().getRuleId());
        assertEquals(2, result.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("50000.00"), result.primaryRisk().getHistoricalAverage());
    }

    @Test
    void failedRejectedPendingTransactionsAreExcludedFromHistory() {
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-1", "CUST-A-1001", new BigDecimal("100000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-2", "CUST-A-1001", new BigDecimal("999999"), "SANDBOX_FAILED", "Acme US"),
                buildTx("SBX-3", "CUST-A-1001", new BigDecimal("888888"), "REJECTED", "Acme US"),
                buildTx("SBX-4", "CUST-A-1001", new BigDecimal("777777"), "CANCELLED", "Acme US"),
                buildTx("SBX-5", "CUST-A-1001", new BigDecimal("666666"), "PROCESSING", "Acme US"),
                buildTx("SBX-6", "CUST-A-1001", new BigDecimal("555555"), "PENDING", "Acme US")
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        var result = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("100000"), "Acme US", "YES"), "SBX-CURRENT");
        assertEquals(1, result.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("100000.00"), result.primaryRisk().getHistoricalAverage());
    }

    @Test
    void newBeneficiaryAndIncompleteKycEnforced() {
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-1", "CUST-A-1001", new BigDecimal("200000"), "SANDBOX_COMPLETED", "Acme US")
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        // New beneficiary > 250,000 triggers RULE-NEW-BENEFICIARY
        var benResult = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("300000"), "Brand New Vendor LLC", "YES"), "SBX-CURRENT");
        assertEquals("REVIEW", benResult.decision());
        assertEquals("RULE-NEW-BENEFICIARY", benResult.primaryRisk().getRuleId());

        // Incomplete KYC blocks immediately
        var kycResult = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("50000"), "Acme US", "NO"), "SBX-CURRENT");
        assertTrue(kycResult.isBlocked());
        assertEquals("RULE-KYC-INCOMPLETE", kycResult.primaryRisk().getRuleId());
    }

    @Test
    void actualFourTransactionBaselineDoesNotClassify700kAsHigh() {
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-H1", "CUST-A-1001", new BigDecimal("650000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-H2", "CUST-A-1001", new BigDecimal("400000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-H3", "CUST-A-1001", new BigDecimal("200000"), "COMPLETED", "Acme US"),
                buildTx("SBX-H4", "CUST-A-1001", new BigDecimal("100000"), "COMPLETED", "Acme US")
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        // Total = 1,350,000, Count = 4, Avg = 337,500, 3x Threshold = 1,012,500, Current = 700,000
        var existingBenResult = riskService.evaluatePreFlightRisk(
                buildRequest(new BigDecimal("700000"), "Acme US", "YES"), "SBX-CURRENT");
        assertEquals("PASS", existingBenResult.decision());
        assertEquals("LOW", existingBenResult.primaryRisk().getSeverity());
        assertEquals(4, existingBenResult.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("1350000"), existingBenResult.primaryRisk().getHistoricalTotal());
        assertEquals(new BigDecimal("337500.00"), existingBenResult.primaryRisk().getHistoricalAverage());
        assertEquals(new BigDecimal("1012500.00"), existingBenResult.primaryRisk().getCalculatedThreshold());

        // First-time beneficiary: independent compliance rule is MEDIUM/REVIEW (never HIGH),
        // and buildHistoricalAnalysis reports historicalThresholdExceeded = false, historicalRiskSeverity = LOW
        var newBenResult = riskService.evaluatePreFlightRisk(
                buildRequest(new BigDecimal("700000"), "New Global Partner", "YES"), "SBX-CURRENT-2");
        assertEquals("REVIEW", newBenResult.decision());
        assertEquals("MEDIUM", newBenResult.primaryRisk().getSeverity());
        assertEquals("RULE-NEW-BENEFICIARY", newBenResult.primaryRisk().getRuleId());

        var analysis = riskService.buildHistoricalAnalysis(
                "SBX-CURRENT-2", "Alice Corp", new BigDecimal("700000"),
                "RULE-NEW-BENEFICIARY", "MEDIUM", newBenResult.primaryRisk().getExplanation());
        assertEquals(4, analysis.get("transactionsConsidered"));
        assertEquals(new BigDecimal("337500.00"), analysis.get("historicalAverage"));
        assertEquals(new BigDecimal("1012500.00"), analysis.get("calculatedThreshold"));
        assertEquals(false, analysis.get("historicalThresholdExceeded"));
        assertEquals("LOW", analysis.get("historicalRiskSeverity"));
    }
}
