package bank_decision_engine_backend;

import bank_decision_engine_backend.model.OptimizationResponse;
import bank_decision_engine_backend.model.PaymentRequest;
import bank_decision_engine_backend.model.PaymentRoute;
import bank_decision_engine_backend.model.SandboxPaymentRequest;
import bank_decision_engine_backend.repository.CrossBorderTransactionRepository;
import bank_decision_engine_backend.repository.FxQuoteRepository;
import bank_decision_engine_backend.repository.PaymentRiskAssessmentRepository;
import bank_decision_engine_backend.repository.PaymentStatusEventRepository;
import bank_decision_engine_backend.repository.TransactionRepository;
import bank_decision_engine_backend.service.CostCalculationService;
import bank_decision_engine_backend.service.CrossBorderPaymentService;
import bank_decision_engine_backend.service.GreedyOptimizationService;
import bank_decision_engine_backend.service.MockSandboxPaymentProvider;
import bank_decision_engine_backend.service.RiskManagementService;
import bank_decision_engine_backend.service.RouteFeasibilityService;
import bank_decision_engine_backend.service.SandboxPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class RouteCapacityAndTimelineTest {

    private RouteFeasibilityService feasibilityService;
    private CrossBorderPaymentService crossBorderPaymentService;
    private MockSandboxPaymentProvider mockProvider;

    @Mock
    private CrossBorderTransactionRepository crossBorderTxRepository;
    @Mock
    private FxQuoteRepository fxQuoteRepository;
    @Mock
    private PaymentStatusEventRepository statusEventRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private PaymentRiskAssessmentRepository riskAssessmentRepository;

    private SandboxPaymentService sandboxPaymentService;

    @BeforeEach
    void setUp() {
        feasibilityService = new RouteFeasibilityService();
        GreedyOptimizationService greedyService = new GreedyOptimizationService(
                feasibilityService, new CostCalculationService()
        );
        crossBorderPaymentService = new CrossBorderPaymentService(greedyService);
        mockProvider = new MockSandboxPaymentProvider();
        RiskManagementService riskService = new RiskManagementService(
                riskAssessmentRepository, crossBorderTxRepository, null
        );
        sandboxPaymentService = new SandboxPaymentService(
                mockProvider, riskService, crossBorderTxRepository,
                fxQuoteRepository, statusEventRepository, transactionRepository, null
        );
    }

    private PaymentRoute routeById(String id) {
        return crossBorderPaymentService.getDefaultRoutes().stream()
                .filter(r -> id.equalsIgnoreCase(r.routeId()))
                .findFirst()
                .orElseThrow();
    }

    private PaymentRequest req(String amount) {
        return new PaymentRequest(
                "Indian Bank", "US Bank", "India", "United States",
                "INR", "USD", new BigDecimal(amount), 48, "COST", List.of()
        );
    }

    @Test
    void defaultRouteCapacitiesMatchUpdatedLimits() {
        assertEquals(0, new BigDecimal("5000000").compareTo(routeById("A").routeCapacity()));
        assertEquals(0, new BigDecimal("2500000").compareTo(routeById("B").routeCapacity()));
        assertEquals(0, new BigDecimal("1000000").compareTo(routeById("C").routeCapacity()));
    }

    @Test
    void routeCapacityBoundariesAllNineCases() {
        PaymentRoute routeA = routeById("A");
        PaymentRoute routeB = routeById("B");
        PaymentRoute routeC = routeById("C");

        // Route A: 50,00,000
        assertTrue(feasibilityService.evaluateFeasibility(routeA, req("4000000")).feasible());
        assertTrue(feasibilityService.evaluateFeasibility(routeA, req("5000000")).feasible());
        assertFalse(feasibilityService.evaluateFeasibility(routeA, req("5000001")).feasible());

        // Route B: 25,00,000
        assertTrue(feasibilityService.evaluateFeasibility(routeB, req("2000000")).feasible());
        assertTrue(feasibilityService.evaluateFeasibility(routeB, req("2500000")).feasible());
        assertFalse(feasibilityService.evaluateFeasibility(routeB, req("2500001")).feasible());

        // Route C: 10,00,000
        assertTrue(feasibilityService.evaluateFeasibility(routeC, req("900000")).feasible());
        assertTrue(feasibilityService.evaluateFeasibility(routeC, req("1000000")).feasible());
        assertFalse(feasibilityService.evaluateFeasibility(routeC, req("1000001")).feasible());
    }

    @Test
    void optimizerFallsBackToRouteAWhenAmountExceedsRouteBAndC() {
        OptimizationResponse res = crossBorderPaymentService.optimize(req("4000000"));
        assertNotNull(res.selectedRoute());
        assertEquals("A", res.selectedRoute().route().routeId());

        OptimizationResponse overAll = crossBorderPaymentService.optimize(req("5000001"));
        assertNull(overAll.selectedRoute());
    }

    @Test
    void sandboxSubmitRejectsPaymentExceedingRouteCapacity() {
        SandboxPaymentRequest overRouteC = new SandboxPaymentRequest(
                new BigDecimal("1000001"), new BigDecimal("83.30"), new BigDecimal("12004.81"),
                new BigDecimal("800"), new BigDecimal("400"),
                "C", "Payment Network C", "Indian Bank -> Hong Kong -> New York -> US Bank", "FEDWIRE",
                "Indian Bank", "US Bank", "Supplier Invoice", "SBX-CAP-C1",
                "Gautam Singh", "YES", "ACC-001",
                "Acme US", "BUSINESS", "Citibank NA",
                "1234567890", "021000089", "New York, NY", "FEDWIRE", "MOCK_SIMULATION"
        );
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> sandboxPaymentService.submitPayment(overRouteC)
        );
        assertTrue(ex.getMessage().contains("exceeds maximum route capacity"));
    }

    @Test
    void timelineDescriptionsContainNoDisclaimers() {
        var processing = mockProvider.submit(
                "SBX-CLEAN-1", new BigDecimal("500000"), "INR", "USD",
                new BigDecimal("83.10"), "B", Map.of()
        );
        assertEquals("PROCESSING", processing.status());
        assertEquals("Payment instruction accepted and is being processed.", processing.message());
        assertFalse(processing.message().toLowerCase().contains("no real funds"));
        assertFalse(processing.message().contains("MOCK"));

        var completed = mockProvider.simulateTransition("SBX-CLEAN-1", "SANDBOX_COMPLETED");
        assertEquals("SANDBOX_COMPLETED", completed.status());
        assertEquals("Payment settlement successfully completed.", completed.message());
        assertFalse(completed.message().toLowerCase().contains("no real funds"));
        assertFalse(completed.message().contains("SANDBOX"));
    }

    @Test
    void inrToUsdConversionUses93RateAcrossAllExamples() {
        assertEquals(0, new BigDecimal("93.00").compareTo(CostCalculationService.REFERENCE_FX_RATE));
        assertEquals("1075.27", CostCalculationService.convertInrToUsd(new BigDecimal("100000"), null).toPlainString());
        assertEquals("2150.54", CostCalculationService.convertInrToUsd(new BigDecimal("200000"), null).toPlainString());
        assertEquals("4301.08", CostCalculationService.convertInrToUsd(new BigDecimal("400000"), null).toPlainString());
        assertEquals("5376.34", CostCalculationService.convertInrToUsd(new BigDecimal("500000"), null).toPlainString());
        assertEquals("6989.25", CostCalculationService.convertInrToUsd(new BigDecimal("650000"), null).toPlainString());
        assertEquals("7526.88", CostCalculationService.convertInrToUsd(new BigDecimal("700000"), null).toPlainString());
        assertEquals("8602.15", CostCalculationService.convertInrToUsd(new BigDecimal("800000"), null).toPlainString());
        assertEquals("10752.69", CostCalculationService.convertInrToUsd(new BigDecimal("1000000"), null).toPlainString());

        for (PaymentRoute route : crossBorderPaymentService.getDefaultRoutes()) {
            assertEquals(0, new BigDecimal("93.00").compareTo(route.fxRate()),
                    "Route " + route.routeId() + " should use 93.00 INR/USD");
        }
    }
}
