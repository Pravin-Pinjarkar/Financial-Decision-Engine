package bank_decision_engine_backend;

import bank_decision_engine_backend.model.entity.CrossBorderTransactionEntity;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.FxQuoteRepository;
import bank_decision_engine_backend.repository.PaymentStatusEventRepository;
import bank_decision_engine_backend.repository.TransactionRepository;
import bank_decision_engine_backend.service.RiskManagementService;
import bank_decision_engine_backend.service.SandboxPaymentProvider;
import bank_decision_engine_backend.service.SandboxPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
}
