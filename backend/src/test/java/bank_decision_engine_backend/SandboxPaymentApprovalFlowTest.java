package bank_decision_engine_backend;

import bank_decision_engine_backend.model.PaymentRiskException;
import bank_decision_engine_backend.model.SandboxPaymentRequest;
import bank_decision_engine_backend.model.entity.CrossBorderTransactionEntity;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.FxQuoteRepository;
import bank_decision_engine_backend.repository.PaymentRiskAssessmentRepository;
import bank_decision_engine_backend.repository.PaymentStatusEventRepository;
import bank_decision_engine_backend.repository.TransactionRepository;
import bank_decision_engine_backend.service.RiskManagementService;
import bank_decision_engine_backend.service.SandboxPaymentProvider;
import bank_decision_engine_backend.service.SandboxPaymentService;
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
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SandboxPaymentApprovalFlowTest {

    @Mock
    private SandboxPaymentProvider sandboxProvider;
    @Mock
    private FxQuoteRepository fxQuoteRepository;
    @Mock
    private PaymentStatusEventRepository statusEventRepository;
    @Mock
    private CrossBorderTransactionRepository crossBorderTxRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private RiskManagementService riskManagementService;

    private SandboxPaymentService sandboxPaymentService;
    private CrossBorderTransactionEntity heldTx;

    @BeforeEach
    void setUp() {
        sandboxPaymentService = new SandboxPaymentService(
                sandboxProvider, riskManagementService, crossBorderTxRepository,
                fxQuoteRepository, statusEventRepository, transactionRepository, null
        );
        heldTx = new CrossBorderTransactionEntity();
        heldTx.setBankId("BANK-A");
        heldTx.setPaymentReference("SBX-APPROVE-1");
        heldTx.setTransactionId("SBX-APPROVE-1");
        heldTx.setPrincipalAmount(new BigDecimal("700000"));
        heldTx.setEstimatedRecipientAmount(new BigDecimal("8423.59"));
        heldTx.setSourceCurrency("INR");
        heldTx.setDestinationCurrency("USD");
        heldTx.setFxRate(new BigDecimal("83.10"));
        heldTx.setPaymentStatus("PENDING");
        heldTx.setRiskDecision("UNDER_REVIEW");
        heldTx.setCreatedAt(LocalDateTime.now());
    }

    @Test
    void approvalExecutesSandboxPaymentAndIsIdempotent() {
        when(crossBorderTxRepository.findByPaymentReference("SBX-APPROVE-1")).thenReturn(Optional.of(heldTx));
        when(crossBorderTxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sandboxProvider.getProviderMode()).thenReturn("MOCK_SIMULATION");
        when(sandboxProvider.submit(eq("SBX-APPROVE-1"), any(), anyString(), anyString(), any(), any(), anyMap()))
                .thenReturn(new SandboxPaymentProvider.SandboxSubmitResult("PROCESSING", "SIM-1", "Submitted", "SANDBOX", "MOCK_SIMULATION", LocalDateTime.now()));
        when(sandboxProvider.simulateTransition("SBX-APPROVE-1", "SANDBOX_COMPLETED"))
                .thenReturn(new SandboxPaymentProvider.SandboxSubmitResult("SANDBOX_COMPLETED", "SIM-DONE-1", "Settled", "SANDBOX", "MOCK_SIMULATION", LocalDateTime.now()));

        var result = sandboxPaymentService.executeApprovedPayment("SBX-APPROVE-1", "Pravin Officer");
        assertEquals("APPROVED", result.getRiskDecision());
        assertEquals("SANDBOX_COMPLETED", result.getPaymentStatus());
        assertEquals("SIM-DONE-1", result.getProviderReference());
        assertNotNull(result.getSettledAt());

        // Repeated approval click must be idempotent (no second provider submit)
        var repeated = sandboxPaymentService.executeApprovedPayment("SBX-APPROVE-1", "Pravin Officer");
        assertEquals("SANDBOX_COMPLETED", repeated.getPaymentStatus());
        verify(sandboxProvider, times(1)).submit(anyString(), any(), anyString(), anyString(), any(), any(), anyMap());
    }

    @Test
    void failedSandboxExecutionKeepsComplianceApprovedAndAllowsSafeRetry() {
        when(crossBorderTxRepository.findByPaymentReference("SBX-APPROVE-1")).thenReturn(Optional.of(heldTx));
        when(crossBorderTxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sandboxProvider.submit(eq("SBX-APPROVE-1"), any(), anyString(), anyString(), any(), any(), anyMap()))
                .thenThrow(new RuntimeException("Provider timeout"))
                .thenReturn(new SandboxPaymentProvider.SandboxSubmitResult("SANDBOX_COMPLETED", "SIM-RETRY-1", "Settled", "SANDBOX", "MOCK_SIMULATION", LocalDateTime.now()));

        var failed = sandboxPaymentService.executeApprovedPayment("SBX-APPROVE-1", "Pravin Officer");
        assertEquals("APPROVED", failed.getRiskDecision());
        assertEquals("FAILED", failed.getPaymentStatus());
        assertEquals("Provider timeout", failed.getFailureReason());

        // Safe retry succeeds without duplicating payment
        var retried = sandboxPaymentService.retryApprovedPayment("SBX-APPROVE-1", "Pravin Officer");
        assertEquals("APPROVED", retried.getRiskDecision());
        assertEquals("SANDBOX_COMPLETED", retried.getPaymentStatus());
        assertEquals("SIM-RETRY-1", retried.getProviderReference());
    }

    @Test
    void rejectionUpdatesRiskDecisionAndPaymentStatusToRejected() {
        when(crossBorderTxRepository.findByPaymentReference("SBX-APPROVE-1")).thenReturn(Optional.of(heldTx));
        when(crossBorderTxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var rejected = sandboxPaymentService.rejectHeldPayment("SBX-APPROVE-1", "Unverified vendor", "Pravin Officer");
        assertEquals("REJECTED", rejected.getRiskDecision());
        assertEquals("REJECTED", rejected.getPaymentStatus());
        assertEquals("Unverified vendor", rejected.getFailureReason());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submitPaymentRoutes800kDirectlyToSandboxAndHolds1100kForOfficerApproval() {
        PaymentRiskAssessmentRepository riskRepo = mock(PaymentRiskAssessmentRepository.class);
        when(riskRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        RiskManagementService realRiskService = new RiskManagementService(riskRepo, crossBorderTxRepository, null);
        SandboxPaymentService realSubmitService = new SandboxPaymentService(
                sandboxProvider, realRiskService, crossBorderTxRepository,
                fxQuoteRepository, statusEventRepository, transactionRepository, null
        );

        FinviewPrincipal principal = new FinviewPrincipal(
                "USR-CUST-1", "gautam@bank.test", "Gautam Singh",
                FinviewRole.CUSTOMER, "BANK-A", "Bank A", "CUST-GAUTAM-1"
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );

        CrossBorderTransactionEntity h1 = buildHistTx("SBX-9BA3D2E0", "650000", "SANDBOX_COMPLETED", "APPROVED");
        CrossBorderTransactionEntity h2 = buildHistTx("SBX-90B4986D", "400000", "SANDBOX_COMPLETED", "UNDER_REVIEW");
        CrossBorderTransactionEntity h3 = buildHistTx("SBX-53EFEF2D", "200000", "COMPLETED", "APPROVED");
        CrossBorderTransactionEntity h4 = buildHistTx("SBX-57B5EF3A", "100000", "COMPLETED", "APPROVED");
        when(crossBorderTxRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(h1, h2, h3, h4));
        when(crossBorderTxRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sandboxProvider.getProviderMode()).thenReturn("MOCK_SIMULATION");
        when(sandboxProvider.getQuote(anyString(), anyString(), any()))
                .thenReturn(new SandboxPaymentProvider.ProviderQuoteResult(
                        "Q-800K", "REF-800K", new BigDecimal("83.10"), new BigDecimal("500"),
                        "INR", new BigDecimal("9626.96"), LocalDateTime.now().plusMinutes(20),
                        false, "MOCK_SIMULATION", "Test quote"));
        when(sandboxProvider.submit(anyString(), any(), anyString(), anyString(), any(), any(), anyMap()))
                .thenReturn(new SandboxPaymentProvider.SandboxSubmitResult("PROCESSING", "SIM-800K", "Submitted", "SANDBOX", "MOCK_SIMULATION", LocalDateTime.now()));

        // CASE A: 800,000 <= 1,012,500 -> goes directly to sandbox, NOT held as UNDER_REVIEW
        SandboxPaymentRequest req800k = new SandboxPaymentRequest(
                new BigDecimal("800000"), new BigDecimal("83.10"), new BigDecimal("9626.96"),
                new BigDecimal("500"), BigDecimal.ZERO,
                "ROUTE-1", "Fedwire Direct", "SBI -> Citi -> Fedwire", "FEDWIRE",
                "State Bank of India", "Citibank NA", "Supplier Invoice", "SBX-47D9D68A",
                "Gautam Singh", "YES", "ACC-001",
                "Acme US", "BUSINESS", "Citibank NA",
                "1234567890", "021000089", "New York, NY", "FEDWIRE", "MOCK_SIMULATION"
        );
        var res800k = realSubmitService.submitPayment(req800k);
        assertEquals("PROCESSING", res800k.status());
        verify(sandboxProvider, times(1)).submit(anyString(), eq(new BigDecimal("800000")), anyString(), anyString(), any(), any(), anyMap());

        // CASE B: 1,100,000 > 1,012,500 -> held as UNDER_REVIEW (PaymentRiskException), does NOT submit to sandbox
        SandboxPaymentRequest req1100k = new SandboxPaymentRequest(
                new BigDecimal("1100000"), new BigDecimal("83.10"), new BigDecimal("13237.06"),
                new BigDecimal("500"), BigDecimal.ZERO,
                "ROUTE-1", "Fedwire Direct", "SBI -> Citi -> Fedwire", "FEDWIRE",
                "State Bank of India", "Citibank NA", "Supplier Invoice", "SBX-1100K",
                "Gautam Singh", "YES", "ACC-001",
                "Acme US", "BUSINESS", "Citibank NA",
                "1234567890", "021000089", "New York, NY", "FEDWIRE", "MOCK_SIMULATION"
        );
        assertThrows(PaymentRiskException.class, () -> realSubmitService.submitPayment(req1100k));
        verify(sandboxProvider, times(1)).submit(anyString(), any(), anyString(), anyString(), any(), any(), anyMap());
    }

    private CrossBorderTransactionEntity buildHistTx(String ref, String amount, String status, String riskDecision) {
        CrossBorderTransactionEntity tx = new CrossBorderTransactionEntity();
        tx.setBankId("BANK-A");
        tx.setPaymentReference(ref);
        tx.setCustomerId("CUST-GAUTAM-1");
        tx.setSenderName("Gautam Singh");
        tx.setPrincipalAmount(new BigDecimal(amount));
        tx.setSourceCurrency("INR");
        tx.setPaymentStatus(status);
        tx.setRiskDecision(riskDecision);
        tx.setBeneficiaryName("Acme US");
        tx.setDestinationBank("Citibank NA");
        tx.setCreatedAt(LocalDateTime.now().minusDays(2));
        return tx;
    }
}
