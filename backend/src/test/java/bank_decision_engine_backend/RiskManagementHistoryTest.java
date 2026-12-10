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
                "USR-CUST-1", "gautam@bank.test", "Gautam Singh",
                FinviewRole.CUSTOMER, "BANK-A", "Bank A", "CUST-GAUTAM-1"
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
                "State Bank of India", "Citibank NA", "Supplier Invoice", "SBX-8C8CD6F2",
                "Gautam Singh", kycStatus, "ACC-001",
                recipientName, "BUSINESS", "Citibank NA",
                "XXXX1234", "021000089", "New York, NY", "FEDWIRE", "MOCK_SIMULATION"
        );
    }

    private CrossBorderTransactionEntity buildTx(String ref, String custId, BigDecimal amount, String status, String beneficiary) {
        return buildTx(ref, custId, amount, status, "APPROVED", beneficiary);
    }

    private CrossBorderTransactionEntity buildTx(String ref, String custId, BigDecimal amount, String status, String riskDecision, String beneficiary) {
        CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
        tx.setBankId("BANK-A");
        tx.setPaymentReference(ref);
        tx.setCustomerId(custId);
        tx.setSenderName("Gautam Singh");
        tx.setPrincipalAmount(amount);
        tx.setSourceCurrency("INR");
        tx.setPaymentStatus(status);
        tx.setRiskDecision(riskDecision);
        tx.setBeneficiaryName(beneficiary);
        tx.setDestinationBank("Citibank NA");
        tx.setCreatedAt(LocalDateTime.now().minusDays(2));
        return tx;
    }

    private List<CrossBorderTransactionEntity> gautamFourTransactions() {
        return List.of(
                buildTx("SBX-9BA3D2E0", "CUST-GAUTAM-1", new BigDecimal("650000"), "SANDBOX_COMPLETED", "APPROVED", "Acme US"),
                buildTx("SBX-90B4986D", "CUST-GAUTAM-1", new BigDecimal("400000"), "SANDBOX_COMPLETED", "UNDER_REVIEW", "Acme US"),
                buildTx("SBX-53EFEF2D", "CUST-GAUTAM-1", new BigDecimal("200000"), "COMPLETED", "APPROVED", "Acme US"),
                buildTx("SBX-57B5EF3A", "CUST-GAUTAM-1", new BigDecimal("100000"), "COMPLETED", "APPROVED", "Acme US")
        );
    }

    @Test
    void testA_gautam700kWithFourTransactionsIsNotHighAndPassesEvenForNewBeneficiary() {
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(gautamFourTransactions());

        // Total = 1,350,000, Count = 4, Avg = 337,500, 3x Threshold = 1,012,500, Current = 700,000
        // Old 250,000 RULE-NEW-BENEFICIARY is completely removed -> PASS / LOW even for first-time beneficiary!
        var result = riskService.evaluatePreFlightRisk(
                buildRequest(new BigDecimal("700000"), "Brand New Global Beneficiary", "YES"), "SBX-8C8CD6F2");
        assertTrue(result.passed());
        assertEquals("PASS", result.decision());
        assertEquals("LOW", result.primaryRisk().getSeverity());
        assertNotEquals("RULE-NEW-BENEFICIARY", result.primaryRisk().getRuleId());
        assertEquals(4, result.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("1350000"), result.primaryRisk().getHistoricalTotal());
        assertEquals(new BigDecimal("337500.00"), result.primaryRisk().getHistoricalAverage());
        assertEquals(new BigDecimal("1012500.00"), result.primaryRisk().getCalculatedThreshold());
    }

    @Test
    void testB_mandatoryAmountsUpToThreshold1012500AreNotHighAndPass() {
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(gautamFourTransactions());

        for (String amt : List.of("700000", "800000", "1000000", "1012500.00")) {
            var result = riskService.evaluatePreFlightRisk(
                    buildRequest(new BigDecimal(amt), "Acme US", "YES"), "SBX-47D9D68A");
            assertTrue(result.passed(), "Amount " + amt + " <= 1012500 should pass");
            assertEquals("PASS", result.decision(), "Amount " + amt + " should be PASS");
            assertEquals("LOW", result.primaryRisk().getSeverity(), "Amount " + amt + " should be LOW");
            assertEquals("APPROVED", result.primaryRisk().getResolutionStatus(), "Amount " + amt + " should be APPROVED");
            assertEquals(4, result.primaryRisk().getHistoricalCount());
            assertEquals(new BigDecimal("1350000"), result.primaryRisk().getHistoricalTotal());
            assertEquals(new BigDecimal("337500.00"), result.primaryRisk().getHistoricalAverage());
            assertEquals(new BigDecimal("1012500.00"), result.primaryRisk().getCalculatedThreshold());
        }
    }

    @Test
    void testC_paymentAboveThreshold1100000IsHigh() {
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(gautamFourTransactions());

        var result = riskService.evaluatePreFlightRisk(
                buildRequest(new BigDecimal("1100000"), "Acme US", "YES"), "SBX-8C8CD6F2");
        assertFalse(result.passed());
        assertEquals("REVIEW", result.decision());
        assertEquals("HIGH", result.primaryRisk().getSeverity());
        assertEquals("UNDER_REVIEW", result.primaryRisk().getResolutionStatus());
        assertEquals("RULE-UNUSUAL-AMOUNT-HIGH", result.primaryRisk().getRuleId());
        assertEquals(new BigDecimal("1012500.00"), result.primaryRisk().getCalculatedThreshold());
    }

    @Test
    void testD_zeroHistoryReturnsInsufficientHistoryWithNo250kFallback() {
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

        var result = riskService.evaluatePreFlightRisk(
                buildRequest(new BigDecimal("700000"), "Acme US", "YES"), "SBX-8C8CD6F2");
        assertTrue(result.passed());
        assertEquals("PASS", result.decision());
        assertEquals("LOW", result.primaryRisk().getSeverity());
        assertEquals("INSUFFICIENT_HISTORY", result.primaryRisk().getBaselineType());
        assertEquals(0, result.primaryRisk().getHistoricalCount());
        assertNull(result.primaryRisk().getHistoricalAverage());
        assertNull(result.primaryRisk().getCalculatedThreshold());
    }

    @Test
    void testE_failedRejectedPendingAndOtherCustomerTransactionsExcluded() {
        CrossBorderTransactionEntity otherCustomerTx = buildTx("SBX-OTHER", "CUST-OTHER-999", new BigDecimal("5000000"), "SANDBOX_COMPLETED", "Other");
        otherCustomerTx.setSenderName("Other Customer");
        List<CrossBorderTransactionEntity> txs = List.of(
                buildTx("SBX-1", "CUST-GAUTAM-1", new BigDecimal("100000"), "SANDBOX_COMPLETED", "Acme US"),
                buildTx("SBX-2", "CUST-GAUTAM-1", new BigDecimal("999999"), "SANDBOX_FAILED", "Acme US"),
                buildTx("SBX-3", "CUST-GAUTAM-1", new BigDecimal("888888"), "REJECTED", "Acme US"),
                buildTx("SBX-4", "CUST-GAUTAM-1", new BigDecimal("777777"), "CANCELLED", "Acme US"),
                buildTx("SBX-5", "CUST-GAUTAM-1", new BigDecimal("666666"), "PROCESSING", "Acme US"),
                buildTx("SBX-6", "CUST-GAUTAM-1", new BigDecimal("555555"), "PENDING", "Acme US"),
                otherCustomerTx
        );
        when(txRepository.findAllByOrderByCreatedAtDesc()).thenReturn(txs);

        var result = riskService.evaluatePreFlightRisk(buildRequest(new BigDecimal("100000"), "Acme US", "YES"), "SBX-8C8CD6F2");
        assertEquals(1, result.primaryRisk().getHistoricalCount());
        assertEquals(new BigDecimal("100000.00"), result.primaryRisk().getHistoricalAverage());
        assertEquals(new BigDecimal("300000.00"), result.primaryRisk().getCalculatedThreshold());
    }
}
