package bank_decision_engine_backend.service;

import org.springframework.stereotype.Service;

import bank_decision_engine_backend.model.MarketResponse;
import bank_decision_engine_backend.model.OptimizationResponse;
import bank_decision_engine_backend.model.PaymentRequest;
import bank_decision_engine_backend.model.PaymentRoute;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class CrossBorderPaymentService {

    public static final BigDecimal ROUTE_A_CAPACITY_INR = new BigDecimal("5000000");
    public static final BigDecimal ROUTE_B_CAPACITY_INR = new BigDecimal("2500000");
    public static final BigDecimal ROUTE_C_CAPACITY_INR = new BigDecimal("1000000");

    public static final Map<String, BigDecimal> DEFAULT_ROUTE_CAPACITIES = Map.of(
            "A", ROUTE_A_CAPACITY_INR,
            "B", ROUTE_B_CAPACITY_INR,
            "C", ROUTE_C_CAPACITY_INR
    );

    public static Optional<BigDecimal> resolveDefaultRouteCapacity(String routeId, String routeName) {
        if (routeId != null) {
            String normId = routeId.trim().toUpperCase();
            if (DEFAULT_ROUTE_CAPACITIES.containsKey(normId)) {
                return Optional.of(DEFAULT_ROUTE_CAPACITIES.get(normId));
            }
        }
        if (routeName != null) {
            String normName = routeName.trim().toLowerCase();
            if (normName.contains("correspondent bank a")) return Optional.of(ROUTE_A_CAPACITY_INR);
            if (normName.contains("correspondent bank b")) return Optional.of(ROUTE_B_CAPACITY_INR);
            if (normName.contains("payment network c")) return Optional.of(ROUTE_C_CAPACITY_INR);
        }
        return Optional.empty();
    }

    private final GreedyOptimizationService greedyOptimizationService;

    public CrossBorderPaymentService(GreedyOptimizationService greedyOptimizationService) {
        this.greedyOptimizationService = greedyOptimizationService;
    }

    /**
     * Default realistic Bank-to-Bank demonstration routes.
     * Note: These values are strictly simulated demonstration data.
     */
    public List<PaymentRoute> getDefaultRoutes() {
        return List.of(
                new PaymentRoute(
                        "A",
                        "Correspondent Bank A",
                        "Indian Bank",
                        "US Bank",
                        List.of("Correspondent Bank A - Singapore", "Correspondent Bank A - New York"),
                        "Indian Bank → Singapore → New York → US Bank",
                        "INR",
                        "USD",
                        CostCalculationService.REFERENCE_FX_RATE,
                        new BigDecimal("1200"),
                        new BigDecimal("500"),
                        36,
                        ROUTE_A_CAPACITY_INR,
                        true,
                        "Medium",
                        "OPERATIONAL",
                        new BigDecimal("450.00")
                ),
                new PaymentRoute(
                        "B",
                        "Correspondent Bank B",
                        "Indian Bank",
                        "US Bank",
                        List.of("Correspondent Bank B - London", "Correspondent Bank B - New York"),
                        "Indian Bank → London → New York → US Bank",
                        "INR",
                        "USD",
                        CostCalculationService.REFERENCE_FX_RATE,
                        new BigDecimal("1500"),
                        new BigDecimal("300"),
                        12,
                        ROUTE_B_CAPACITY_INR,
                        true,
                        "Low",
                        "OPERATIONAL",
                        new BigDecimal("150.00")
                ),
                new PaymentRoute(
                        "C",
                        "Payment Network C",
                        "Indian Bank",
                        "US Bank",
                        List.of("Payment Network C - Hong Kong", "Partner Bank - New York"),
                        "Indian Bank → Hong Kong → New York → US Bank",
                        "INR",
                        "USD",
                        CostCalculationService.REFERENCE_FX_RATE,
                        new BigDecimal("800"),
                        new BigDecimal("400"),
                        8,
                        ROUTE_C_CAPACITY_INR,
                        true,
                        "Low",
                        "OPERATIONAL",
                        new BigDecimal("150.00")
                )
        );
    }

    /**
     * Executes Cross-Border Route Optimization via Greedy Algorithm.
     */
    public OptimizationResponse optimize(PaymentRequest request) {
        List<PaymentRoute> candidateRoutes;
        if (request.routeOverrides() != null && !request.routeOverrides().isEmpty()) {
            candidateRoutes = request.routeOverrides();
        } else {
            candidateRoutes = getDefaultRoutes();
        }
        return greedyOptimizationService.optimize(request, candidateRoutes);
    }

    /**
     * Market indicators for treasury dashboard.
     */
    public MarketResponse getMarketData() {
        List<PaymentRoute> routes = getDefaultRoutes();
        BigDecimal totalFee = routes.stream()
                .map(r -> r.transactionFee().add(r.intermediaryFee()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal averageFee = totalFee.divide(
                BigDecimal.valueOf(routes.size()),
                2,
                RoundingMode.HALF_UP
        );

        return new MarketResponse(
                CostCalculationService.REFERENCE_FX_RATE,
                new BigDecimal("0.12"),
                "Operational",
                routes.size(),
                averageFee,
                "USD"
        );
    }
}
