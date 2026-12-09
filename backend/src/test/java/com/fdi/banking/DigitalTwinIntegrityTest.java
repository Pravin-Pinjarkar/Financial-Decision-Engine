package com.fdi.banking;

import com.fdi.banking.dto.Requests;
import com.fdi.banking.dto.Responses.FinancialProfileResponse;
import com.fdi.banking.model.*;
import com.fdi.banking.repository.*;
import com.fdi.banking.service.DigitalTwinService;
import com.fdi.banking.service.FinancialAnalysisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DigitalTwinIntegrityTest {

    private FinancialTwinRepository twins;
    private CustomerRepository customers;
    private LoanRepository loans;
    private FinancialProfileRepository profiles;
    private SimulationRepository simulations;
    private FinancialGoalRepository goals;
    private DigitalTwinService service;

    private Customer storedCustomer;
    private FinancialProfile storedProfile;
    private Loan storedLoan;
    private List<FinancialGoal> storedGoals;
    private FinancialTwin storedTwin;

    @BeforeEach
    void setup() {
        twins = mock(FinancialTwinRepository.class);
        customers = mock(CustomerRepository.class);
        loans = mock(LoanRepository.class);
        profiles = mock(FinancialProfileRepository.class);
        simulations = mock(SimulationRepository.class);
        goals = mock(FinancialGoalRepository.class);
        service = new DigitalTwinService(twins, customers, loans, profiles, simulations, goals, new FinancialAnalysisService());

        storedGoals = new ArrayList<>();

        when(customers.save(any())).thenAnswer(inv -> {
            storedCustomer = inv.getArgument(0);
            return storedCustomer;
        });
        when(customers.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(storedCustomer));

        when(profiles.save(any())).thenAnswer(inv -> {
            storedProfile = inv.getArgument(0);
            return storedProfile;
        });
        when(profiles.findByCustomerId(anyString())).thenAnswer(inv -> Optional.ofNullable(storedProfile));

        when(loans.save(any())).thenAnswer(inv -> {
            storedLoan = inv.getArgument(0);
            return storedLoan;
        });
        when(loans.findByCustomerId(anyString())).thenAnswer(inv -> Optional.ofNullable(storedLoan));

        doAnswer(inv -> {
            storedGoals.clear();
            return null;
        }).when(goals).deleteByCustomerId(anyString());
        when(goals.save(any())).thenAnswer(inv -> {
            FinancialGoal g = inv.getArgument(0);
            storedGoals.add(g);
            return g;
        });
        when(goals.findByCustomerId(anyString())).thenAnswer(inv -> new ArrayList<>(storedGoals));

        when(twins.save(any())).thenAnswer(inv -> {
            storedTwin = inv.getArgument(0);
            return storedTwin;
        });
        when(twins.findTopByCustomerIdOrderByVersionDesc(anyString())).thenAnswer(inv -> Optional.ofNullable(storedTwin));
    }

    @Test
    void testsA_to_E_savingsDisposableGoalsBalanceAndInvestments() {
        // TEST A: 45,000 + 250,000 + 150,000 + 50,000 = 495,000
        // TEST B: 125,000 - 57,000 - 13,843.48 - 7,000 = 47,156.52
        // TEST D: availableBalance = 45,000 (never replaced by disposableIncome)
        // TEST E: investments = 50,000 persisted in FinancialProfile, FinancialTwin, and FinancialProfileResponse
        Requests.OnboardingRequest req = new Requests.OnboardingRequest(
                "CUST-INT-1", "Riya Patel", "riya@banka.in", "9876543210", "1993-03-10",
                "Salaried", "Architect", "Mumbai",
                125000, 0, "Monthly", "Stable",
                25000, 12000, 5000, 5000, 3000, 0, 4000, 3000, // sum = 57,000
                true, List.of(new Requests.OnboardingRequest.LoanItem("Personal Loan", 300000, 10.0, 0, 24)), // EMI = 13,843.48
                4000, 2000, 0, 1000, // sum = 7,000
                45000, 250000, 150000, 50000, // total = 495,000
                List.of(
                        new Requests.OnboardingRequest.GoalItem("House Purchase", 650000, 0, "2029-12-06", 0),
                        new Requests.OnboardingRequest.GoalItem("Emergency Fund", 200000, 0, "2028-12-06", 0)
                )
        );

        FinancialTwin twin = service.saveOnboarding("CUST-INT-1", req);

        assertEquals(495000.0, twin.getTotalSavingsAndAssets(), 0.01);
        assertEquals(45000.0, twin.getAvailableBankBalance(), 0.01);
        assertEquals(45000.0, twin.getFinancialMetrics().getAvailableBalance(), 0.01);
        assertEquals(50000.0, twin.getInvestments(), 0.01);
        assertEquals(50000.0, storedProfile.getInvestments(), 0.01);

        assertEquals(47156.52, twin.getFinancialMetrics().getDisposableIncome(), 0.01);
        double expectedGoals = storedGoals.stream().mapToDouble(FinancialGoal::getMonthlyContribution).sum();
        assertEquals(Math.round(expectedGoals * 100.0) / 100.0, twin.getMonthlyGoalContributions(), 0.01);
        assertEquals(Math.round((47156.52 - expectedGoals) * 100.0) / 100.0, twin.getRemainingAfterGoals(), 0.01);

        FinancialProfileResponse profResp = service.profile("CUST-INT-1");
        assertEquals(45000.0, profResp.availableBankBalance(), 0.01);
        assertEquals(50000.0, profResp.investments(), 0.01);
        assertEquals(495000.0, profResp.totalSavingsAndAssets(), 0.01);
        assertEquals(47156.52, profResp.metrics().getDisposableIncome(), 0.01);
    }

    @Test
    void testC_exactGoalContributionSumAndRemainingCashFlow() {
        // Set exact persisted goals matching TEST C (18,055.56 + 8,333.33 = 26,388.89)
        storedCustomer = Customer.builder().id("CUST-C").bankId("BANK-A").name("Test C").build();
        storedProfile = FinancialProfile.builder()
                .id("PROFILE-CUST-C").bankId("BANK-A").customerId("CUST-C")
                .monthlyIncome(125000).otherIncome(0).monthlyExpenses(57000).otherObligations(7000)
                .availableBalance(45000).savings(250000).emergencyReserve(150000).investments(50000)
                .build();
        storedLoan = Loan.builder()
                .id("LOAN-CUST-C").bankId("BANK-A").customerId("CUST-C")
                .loanAccount("LN-CUST-C").outstanding(300000).emi(13843.48).interestRate(10.0).remainingTenure(24)
                .build();
        storedGoals.add(FinancialGoal.builder().id("G1").customerId("CUST-C").goalType("House Purchase").monthlyContribution(18055.56).build());
        storedGoals.add(FinancialGoal.builder().id("G2").customerId("CUST-C").goalType("Car Purchase").monthlyContribution(8333.33).build());

        FinancialTwin twin = service.get("CUST-C");
        assertEquals(47156.52, twin.getFinancialMetrics().getDisposableIncome(), 0.01);
        assertEquals(26388.89, twin.getMonthlyGoalContributions(), 0.01);
        assertEquals(20767.63, twin.getRemainingAfterGoals(), 0.01);
    }

    @Test
    void testF_multipleLoansPreservedIndividuallyAndAggregated() {
        Requests.OnboardingRequest req = new Requests.OnboardingRequest(
                "CUST-F", "Vikram", "vikram@banka.in", "9876543210", "1990-01-01",
                "Salaried", "Manager", "Pune",
                150000, 0, "Monthly", "Stable",
                30000, 10000, 3000, 4000, 2000, 0, 2000, 1000,
                true,
                List.of(
                        new Requests.OnboardingRequest.LoanItem("Home Loan", 1200000, 8.5, 0, 120),
                        new Requests.OnboardingRequest.LoanItem("Car Loan", 300000, 10.0, 0, 24)
                ),
                0, 0, 0, 0, 50000, 100000, 50000, 25000, List.of()
        );

        FinancialTwin twin = service.saveOnboarding("CUST-F", req);

        double emi1 = DigitalTwinService.calculateMonthlyEmi(1200000, 8.5, 120);
        double emi2 = DigitalTwinService.calculateMonthlyEmi(300000, 10.0, 24);
        double expectedTotalEmi = Math.round((emi1 + emi2) * 100.0) / 100.0;

        assertEquals(2, twin.getLoans().size());
        assertEquals("Home Loan", twin.getLoans().get(0).getLoanType());
        assertEquals(1200000.0, twin.getLoans().get(0).getOutstanding(), 0.01);
        assertEquals(120, twin.getLoans().get(0).getRemainingTenure());
        assertEquals(emi1, twin.getLoans().get(0).getEmi(), 0.01);

        assertEquals("Car Loan", twin.getLoans().get(1).getLoanType());
        assertEquals(300000.0, twin.getLoans().get(1).getOutstanding(), 0.01);
        assertEquals(24, twin.getLoans().get(1).getRemainingTenure());
        assertEquals(emi2, twin.getLoans().get(1).getEmi(), 0.01);

        assertEquals(1500000.0, twin.getLoan().getOutstanding(), 0.01);
        assertEquals(expectedTotalEmi, twin.getLoan().getEmi(), 0.01);
        assertEquals(2, service.profile("CUST-F").loans().size());
    }

    @Test
    void testG_backwardCompatibilityLegacyTwinWithoutInvestmentsOrLoansList() {
        FinancialTwin legacy = FinancialTwin.builder()
                .id("TWIN-LEGACY-1")
                .bankId("BANK-A")
                .customerId("CUST-LEG")
                .income(80000)
                .expenses(30000)
                .otherObligations(5000)
                .savings(100000)
                .emergencyReserve(40000)
                .loan(FinancialTwin.LoanSnapshot.builder()
                        .loanAccount("LN-CUST-LEG").outstanding(200000).emi(10000).interestRate(11.0).remainingTenure(24).build())
                .financialMetrics(FinancialMetrics.builder()
                        .disposableIncome(35000).availableBalance(25000)
                        .repaymentCapacity("Strong").financialStress("Low").repaymentRisk("Low").build())
                .version(1)
                .state("ACTIVE")
                .createdAt(Instant.now())
                .build();

        FinancialTwin normalized = service.normalizeLegacyTwin(legacy);
        assertEquals(0.0, normalized.getInvestments(), 0.01);
        assertEquals(25000.0, normalized.getAvailableBankBalance(), 0.01);
        assertEquals(165000.0, normalized.getTotalSavingsAndAssets(), 0.01);
        assertEquals(1, normalized.getLoans().size());
        assertEquals(200000.0, normalized.getLoans().get(0).getOutstanding(), 0.01);
    }
}
