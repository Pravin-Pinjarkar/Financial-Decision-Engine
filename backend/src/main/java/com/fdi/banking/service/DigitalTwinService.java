package com.fdi.banking.service;

import com.fdi.banking.dto.*;
import com.fdi.banking.dto.Responses.*;
import com.fdi.banking.event.NegotiationLifecycleEvent;
import com.fdi.banking.model.*;
import com.fdi.banking.repository.*;
import com.finview.platform.security.BankContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class DigitalTwinService {
    private final FinancialTwinRepository twins;
    private final CustomerRepository customers;
    private final LoanRepository loans;
    private final FinancialProfileRepository profiles;
    private final SimulationRepository simulations;
    private final FinancialGoalRepository goals;
    private final FinancialAnalysisService analysis;
    private final ApplicationEventPublisher eventPublisher;

    public DigitalTwinService(
            FinancialTwinRepository t,
            CustomerRepository c,
            LoanRepository l,
            FinancialProfileRepository p,
            SimulationRepository s,
            FinancialGoalRepository g,
            FinancialAnalysisService a) {
        this(t, c, l, p, s, g, a, null);
    }

    @Autowired
    public DigitalTwinService(
            FinancialTwinRepository t,
            CustomerRepository c,
            LoanRepository l,
            FinancialProfileRepository p,
            SimulationRepository s,
            FinancialGoalRepository g,
            FinancialAnalysisService a,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        twins = t;
        customers = c;
        loans = l;
        profiles = p;
        simulations = s;
        goals = g;
        analysis = a;
        this.eventPublisher = eventPublisher;
    }

    public FinancialTwin get(String customerId) {
        var source = buildFromSource(customerId);
        var latest = twins.findTopByCustomerIdOrderByVersionDesc(customerId).orElse(null);
        if (latest != null && sameSource(latest, source))
            return normalizeLegacyTwin(latest);
        int version = latest == null ? 1 : latest.getVersion() + 1;
        source.setId("TWIN-" + UUID.randomUUID());
        source.setVersion(version);
        return twins.save(source);
    }

    public List<FinancialTwin> history(String customerId) {
        if (BankContext.getCurrentPrincipal() != null) {
            customers.findById(customerId).ifPresent(c -> BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer"));
        }
        return twins.findByCustomerIdOrderByVersionDesc(customerId).stream()
                .filter(t -> BankContext.matchesCurrentBank(t.getBankId()))
                .map(this::normalizeLegacyTwin)
                .toList();
    }

    public FinancialTwin normalizeLegacyTwin(FinancialTwin t) {
        if (t == null) {
            return null;
        }
        double avail = t.getAvailableBankBalance() > 0
                ? t.getAvailableBankBalance()
                : (t.getFinancialMetrics() != null ? t.getFinancialMetrics().getAvailableBalance() : 0.0);
        double inv = t.getInvestments();
        double totalAssets = t.getTotalSavingsAndAssets() > 0
                ? t.getTotalSavingsAndAssets()
                : round2(avail + t.getSavings() + t.getEmergencyReserve() + inv);
        List<FinancialTwin.LoanSnapshot> loansList = (t.getLoans() != null && !t.getLoans().isEmpty())
                ? t.getLoans()
                : (t.getLoan() != null && t.getLoan().getOutstanding() > 0
                        ? List.of(t.getLoan())
                        : List.of());

        return FinancialTwin.builder()
                .id(t.getId())
                .bankId(t.getBankId())
                .customerId(t.getCustomerId())
                .income(t.getIncome())
                .expenses(t.getExpenses())
                .otherObligations(t.getOtherObligations())
                .savings(t.getSavings())
                .emergencyReserve(t.getEmergencyReserve())
                .investments(inv)
                .availableBankBalance(avail)
                .totalSavingsAndAssets(totalAssets)
                .monthlyGoalContributions(t.getMonthlyGoalContributions())
                .remainingAfterGoals(t.getRemainingAfterGoals() != 0 || t.getMonthlyGoalContributions() > 0
                        ? t.getRemainingAfterGoals()
                        : (t.getFinancialMetrics() != null ? t.getFinancialMetrics().getDisposableIncome() : 0.0))
                .loan(t.getLoan())
                .loans(loansList)
                .financialMetrics(t.getFinancialMetrics())
                .version(t.getVersion())
                .state(t.getState())
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    boolean sameSource(FinancialTwin a, FinancialTwin b) {
        if (a == null && b == null)
            return true;
        if (a == null || b == null)
            return false;

        double aAvail = a.getAvailableBankBalance() > 0 ? a.getAvailableBankBalance()
                : (a.getFinancialMetrics() != null ? a.getFinancialMetrics().getAvailableBalance() : 0.0);
        double bAvail = b.getAvailableBankBalance() > 0 ? b.getAvailableBankBalance()
                : (b.getFinancialMetrics() != null ? b.getFinancialMetrics().getAvailableBalance() : 0.0);

        boolean sameProfile = Math.abs(a.getIncome() - b.getIncome()) < .001 &&
                Math.abs(a.getExpenses() - b.getExpenses()) < .001 &&
                Math.abs(a.getOtherObligations() - b.getOtherObligations()) < .001 &&
                Math.abs(a.getSavings() - b.getSavings()) < .001 &&
                Math.abs(a.getEmergencyReserve() - b.getEmergencyReserve()) < .001 &&
                Math.abs(a.getInvestments() - b.getInvestments()) < .001 &&
                Math.abs(aAvail - bAvail) < .001 &&
                Math.abs(a.getMonthlyGoalContributions() - b.getMonthlyGoalContributions()) < .001;

        if (!sameProfile)
            return false;

        var l = a.getLoan();
        var n = b.getLoan();
        if (l == null && n == null)
            return true;
        if (l == null || n == null)
            return false;

        return Math.abs(l.getEmi() - n.getEmi()) < .001 &&
                Math.abs(l.getOutstanding() - n.getOutstanding()) < .001 &&
                Math.abs(l.getInterestRate() - n.getInterestRate()) < .001 &&
                l.getRemainingTenure() == n.getRemainingTenure();
    }

    private FinancialTwin buildFromSource(String customerId) {
        Customer cust = customers.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: " + customerId));
        BankContext.assertResourceBelongsToCurrentBank(cust.getBankId(), "customer");
        String effectiveBankId = (cust.getBankId() != null && !cust.getBankId().isBlank())
                ? cust.getBankId()
                : BankContext.resolveBankIdOrDefault("BANK-A");
        var l = loans.findByCustomerId(customerId).orElse(null);
        var p = profiles.findByCustomerId(customerId).orElse(null);

        double income = p != null ? p.getMonthlyIncome() + p.getOtherIncome() : 0;
        double expenses = p != null ? p.getMonthlyExpenses() : 0;
        double obligations = p != null ? p.getOtherObligations() : 0;
        double savings = p != null ? p.getSavings() : 0;
        double emergencyReserve = p != null ? p.getEmergencyReserve() : 0;
        double investments = p != null ? p.getInvestments() : 0;
        double availableBankBalance = p != null ? p.getAvailableBalance() : 0;
        double totalSavingsAndAssets = round2(availableBankBalance + savings + emergencyReserve + investments);

        double monthlyGoalContributions = 0.0;
        if (goals != null) {
            monthlyGoalContributions = round2(goals.findByCustomerId(customerId).stream()
                    .mapToDouble(FinancialGoal::getMonthlyContribution)
                    .sum());
        }

        double emi = l != null ? l.getEmi() : 0;
        double outstanding = l != null ? l.getOutstanding() : 0;
        double rate = l != null ? l.getInterestRate() : 0;
        int tenure = l != null ? Math.max(1, l.getRemainingTenure()) : 1;
        String loanAccount = l != null ? l.getLoanAccount() : "NO-LOAN-" + customerId;
        String productType = l != null ? l.getProductType() : "No Loans";

        var m = analysis.analyze(income, expenses, obligations, emi);
        m.setAvailableBalance(availableBankBalance);
        m.setMonthlyGoalContributions(monthlyGoalContributions);
        double remainingAfterGoals = round2(m.getDisposableIncome() - monthlyGoalContributions);
        m.setRemainingAfterGoals(remainingAfterGoals);

        List<FinancialTwin.LoanSnapshot> individualLoans = new ArrayList<>();
        if (l != null && l.getLoanDetails() != null && !l.getLoanDetails().isEmpty()) {
            for (var d : l.getLoanDetails()) {
                individualLoans.add(FinancialTwin.LoanSnapshot.builder()
                        .loanAccount(loanAccount)
                        .loanType(d.getLoanType())
                        .outstanding(d.getOutstandingPrincipal())
                        .emi(d.getMonthlyEmi())
                        .interestRate(d.getInterestRate())
                        .remainingTenure(d.getRemainingTenure())
                        .build());
            }
        } else if (l != null && outstanding > 0) {
            individualLoans.add(FinancialTwin.LoanSnapshot.builder()
                    .loanAccount(loanAccount)
                    .loanType(productType)
                    .outstanding(outstanding)
                    .emi(emi)
                    .interestRate(rate)
                    .remainingTenure(tenure)
                    .build());
        }

        return FinancialTwin.builder()
                .bankId(effectiveBankId)
                .customerId(customerId)
                .income(income)
                .expenses(expenses)
                .otherObligations(obligations)
                .savings(savings)
                .emergencyReserve(emergencyReserve)
                .investments(investments)
                .availableBankBalance(availableBankBalance)
                .totalSavingsAndAssets(totalSavingsAndAssets)
                .monthlyGoalContributions(monthlyGoalContributions)
                .remainingAfterGoals(remainingAfterGoals)
                .loan(FinancialTwin.LoanSnapshot.builder()
                        .loanAccount(loanAccount)
                        .loanType(productType)
                        .outstanding(outstanding)
                        .emi(emi)
                        .interestRate(rate)
                        .remainingTenure(tenure)
                        .build())
                .loans(individualLoans)
                .financialMetrics(m)
                .state("ACTIVE")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    public static double calculateMonthlyEmi(double principal, double annualRatePercent, int tenureMonths) {
        if (!Double.isFinite(principal) || principal <= 0) {
            throw new IllegalArgumentException("Loan outstanding principal must be greater than zero.");
        }
        if (!Double.isFinite(annualRatePercent) || annualRatePercent < 0 || annualRatePercent > 100) {
            throw new IllegalArgumentException("Annual interest rate must be between 0% and 100%.");
        }
        if (tenureMonths < 1) {
            throw new IllegalArgumentException("Remaining loan tenure must be at least 1 month.");
        }
        double emi;
        if (annualRatePercent == 0.0) {
            emi = principal / tenureMonths;
        } else {
            double r = annualRatePercent / 12.0 / 100.0;
            double factor = Math.pow(1.0 + r, tenureMonths);
            emi = (principal * r * factor) / (factor - 1.0);
        }
        return Math.round(emi * 100.0) / 100.0;
    }

    public static double calculateGoalContribution(
            double targetAmount,
            double currentSavings,
            String targetDateStr,
            LocalDate referenceDate) {
        if (targetAmount <= 0) {
            throw new IllegalArgumentException("Financial goal target amount must be greater than zero.");
        }
        if (currentSavings < 0) {
            throw new IllegalArgumentException("Current savings allocated to a goal cannot be negative.");
        }
        if (targetDateStr == null || targetDateStr.isBlank()) {
            throw new IllegalArgumentException("Financial goal target date is required.");
        }
        LocalDate targetDate;
        try {
            targetDate = LocalDate.parse(targetDateStr.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid target date format. Expected YYYY-MM-DD.");
        }
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now();
        if (targetDate.isBefore(today)) {
            throw new IllegalArgumentException("Goal target date (" + targetDate + ") cannot be earlier than today (" + today + ").");
        }
        double remainingAmount = Math.max(0.0, targetAmount - currentSavings);
        if (remainingAmount == 0.0) {
            return 0.0;
        }
        Period period = Period.between(today, targetDate);
        double months = period.getYears() * 12.0 + period.getMonths()
                + (period.getDays() > 0 ? period.getDays() / (double) targetDate.lengthOfMonth() : 0.0);
        double effectiveMonths = Math.max(1.0, months);
        return Math.round((remainingAmount / effectiveMonths) * 100.0) / 100.0;
    }

    @Transactional
    public FinancialTwin saveOnboarding(String customerId, Requests.OnboardingRequest req) {
        if (req.fullName() == null || req.fullName().isBlank()) {
            throw new IllegalArgumentException("Step 1 incomplete: Full name is required.");
        }
        if (req.email() == null || req.email().isBlank() || !req.email().contains("@")) {
            throw new IllegalArgumentException("Step 1 incomplete: Valid email address is required.");
        }
        if ((req.primaryMonthlyIncome() + req.otherMonthlyIncome()) <= 0) {
            throw new IllegalArgumentException("Step 2 incomplete: Total monthly income must be greater than zero.");
        }
        Customer c = customers.findById(customerId).orElseGet(() -> {
            String bId = BankContext.resolveBankIdOrDefault("BANK-A");
            return Customer.builder()
                    .id(customerId)
                    .bankId(bId)
                    .status("ACTIVE")
                    .onboardingCompleted(false)
                    .build();
        });
        BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer");
        String effectiveBankId = (c.getBankId() != null && !c.getBankId().isBlank())
                ? c.getBankId()
                : BankContext.resolveBankIdOrDefault("BANK-A");
        c.setBankId(effectiveBankId);
        boolean wasAlreadyCompleted = c.isOnboardingCompleted();

        if (req.fullName() != null && !req.fullName().isBlank())
            c.setName(req.fullName().trim());
        if (req.email() != null && !req.email().isBlank())
            c.setEmail(req.email().trim());
        if (req.contact() != null && !req.contact().isBlank())
            c.setContact(req.contact().trim());
        c.setDob(req.dob());
        c.setEmploymentType(req.employmentType());
        c.setOccupation(req.occupation());
        c.setCity(req.city());
        c.setOnboardingCompleted(true);
        c.setOnboardingCompletedAt(Instant.now());
        customers.save(c);

        FinancialProfile p = profiles.findByCustomerId(customerId)
                .orElseGet(() -> FinancialProfile.builder()
                        .id("PROFILE-" + customerId)
                        .bankId(effectiveBankId)
                        .customerId(customerId)
                        .build());
        p.setBankId(effectiveBankId);

        double totalExpenses = req.rentExpenses() + req.foodExpenses() + req.utilitiesExpenses() +
                req.transportExpenses() + req.healthcareExpenses() + req.educationExpenses() +
                req.entertainmentExpenses() + req.otherExpenses();

        double totalObligations = req.familySupportObligation() + req.insuranceObligation() +
                req.educationObligation() + req.otherObligationsBreakdown();

        p.setMonthlyIncome(req.primaryMonthlyIncome());
        p.setOtherIncome(req.otherMonthlyIncome());
        p.setPrimaryIncome(req.primaryMonthlyIncome());
        p.setIncomeFrequency(req.incomeFrequency());
        p.setIncomeStability(req.incomeStability());

        p.setMonthlyExpenses(totalExpenses);
        p.setRentExpenses(req.rentExpenses());
        p.setFoodExpenses(req.foodExpenses());
        p.setUtilitiesExpenses(req.utilitiesExpenses());
        p.setTransportExpenses(req.transportExpenses());
        p.setHealthcareExpenses(req.healthcareExpenses());
        p.setEducationExpenses(req.educationExpenses());
        p.setEntertainmentExpenses(req.entertainmentExpenses());
        p.setOtherExpenses(req.otherExpenses());

        p.setOtherObligations(totalObligations);
        p.setFamilySupportObligation(req.familySupportObligation());
        p.setInsuranceObligation(req.insuranceObligation());
        p.setEducationObligation(req.educationObligation());
        p.setOtherObligationsBreakdown(req.otherObligationsBreakdown());

        p.setAvailableBalance(req.availableBalance());
        p.setSavings(req.savings());
        p.setEmergencyReserve(req.emergencyFund());
        p.setInvestments(req.investments());
        profiles.save(p);

        if (req.hasExistingLoans() && req.loansList() != null && !req.loansList().isEmpty()) {
            double totalEmi = 0;
            double totalOutstanding = 0;
            double weightedRateSum = 0;
            int maxTenure = 1;

            List<Loan.LoanDetail> loanDetails = new ArrayList<>();
            for (var item : req.loansList()) {
                double computedEmi = calculateMonthlyEmi(
                        item.outstandingPrincipal(), item.interestRate(), item.remainingTenure());
                totalEmi += computedEmi;
                totalOutstanding += item.outstandingPrincipal();
                weightedRateSum += (item.interestRate() * item.outstandingPrincipal());
                maxTenure = Math.max(maxTenure, item.remainingTenure());
                loanDetails.add(Loan.LoanDetail.builder()
                        .loanType(item.loanType())
                        .outstandingPrincipal(item.outstandingPrincipal())
                        .interestRate(item.interestRate())
                        .remainingTenure(item.remainingTenure())
                        .monthlyEmi(computedEmi)
                        .build());
            }
            totalEmi = Math.round(totalEmi * 100.0) / 100.0;

            double avgRate = totalOutstanding > 0 ? Math.round((weightedRateSum / totalOutstanding) * 100.0) / 100.0
                    : req.loansList().get(0).interestRate();
            String prodType = req.loansList().size() == 1 ? req.loansList().get(0).loanType()
                    : "Multiple Loans (" + req.loansList().size() + ")";

            Loan l = loans.findByCustomerId(customerId)
                    .orElseGet(() -> Loan.builder().id("LOAN-" + customerId).bankId(effectiveBankId).customerId(customerId).build());
            l.setBankId(effectiveBankId);
            l.setLoanAccount("LN-" + customerId);
            l.setOutstanding(totalOutstanding);
            l.setEmi(totalEmi);
            l.setInterestRate(avgRate);
            l.setRemainingTenure(maxTenure);
            l.setProductType(prodType);
            l.setStatus("ACTIVE");
            l.setLoanDetails(loanDetails);
            loans.save(l);
        } else {
            Loan l = loans.findByCustomerId(customerId)
                    .orElseGet(() -> Loan.builder().id("LOAN-" + customerId).bankId(effectiveBankId).customerId(customerId).build());
            l.setBankId(effectiveBankId);
            l.setLoanAccount("NO-LOAN-" + customerId);
            l.setOutstanding(0);
            l.setEmi(0);
            l.setInterestRate(0);
            l.setRemainingTenure(1);
            l.setProductType("No Loans");
            l.setStatus("NO_ACTIVE_LOAN");
            l.setLoanDetails(new ArrayList<>());
            loans.save(l);
        }

        goals.deleteByCustomerId(customerId);
        if (req.goalsList() != null) {
            LocalDate today = LocalDate.now();
            Instant calcTime = Instant.now();
            for (var gi : req.goalsList()) {
                if (gi.goalType() != null && !gi.goalType().isBlank()) {
                    double safeSavings = Math.max(0.0, gi.currentSavings());
                    double computedMonthly = calculateGoalContribution(gi.targetAmount(), safeSavings, gi.targetDate(), today);
                    goals.save(FinancialGoal.builder()
                            .id("GOAL-" + UUID.randomUUID())
                            .bankId(effectiveBankId)
                            .customerId(customerId)
                            .goalType(gi.goalType())
                            .targetAmount(gi.targetAmount())
                            .currentSavings(safeSavings)
                            .targetDate(gi.targetDate())
                            .monthlyContribution(computedMonthly)
                            .calculationTimestamp(calcTime)
                            .build());
                }
            }
        }

        FinancialTwin source = buildFromSource(customerId);
        var latest = twins.findTopByCustomerIdOrderByVersionDesc(customerId).orElse(null);
        // Prevent accidental duplicate Digital Twin creation on rapid double-submission
        if (wasAlreadyCompleted && latest != null && latest.getCreatedAt() != null
                && latest.getCreatedAt().isAfter(Instant.now().minusSeconds(10))) {
            source.setId(latest.getId());
            source.setVersion(latest.getVersion());
            source.setCreatedAt(latest.getCreatedAt());
            source.setUpdatedAt(Instant.now());
            return twins.save(source);
        }
        int version = latest == null ? 1 : latest.getVersion() + 1;
        source.setId("TWIN-" + UUID.randomUUID());
        source.setVersion(version);
        FinancialTwin saved = twins.save(source);
        if (eventPublisher != null) {
            if (!wasAlreadyCompleted) {
                eventPublisher.publishEvent(NegotiationLifecycleEvent.customerOnboarded(customerId, saved.getId()));
            } else {
                eventPublisher
                        .publishEvent(NegotiationLifecycleEvent.customerProfileUpdated(customerId, saved.getId()));
            }
        }
        return saved;
    }

    public List<FinancialGoal> getGoals(String customerId) {
        if (BankContext.getCurrentPrincipal() != null) {
            customers.findById(customerId).ifPresent(c -> BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer"));
        }
        return goals.findByCustomerId(customerId).stream()
                .filter(g -> BankContext.matchesCurrentBank(g.getBankId()))
                .toList();
    }

    public FinancialProfileResponse profile(String customerId) {
        var c = customers.findById(customerId).orElseThrow();
        BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer");
        var p = profiles.findByCustomerId(customerId).orElseThrow();
        var l = loans.findByCustomerId(customerId).orElse(null);
        double emi = l != null ? l.getEmi() : 0;
        double outstanding = l != null ? l.getOutstanding() : 0;
        double rate = l != null ? l.getInterestRate() : 0;
        int tenure = l != null ? l.getRemainingTenure() : 1;

        var m = analysis.analyze(p.getMonthlyIncome() + p.getOtherIncome(), p.getMonthlyExpenses(),
                p.getOtherObligations(), emi);
        double availBank = p.getAvailableBalance();
        m.setAvailableBalance(availBank);

        double goalContrib = goals != null
                ? round2(goals.findByCustomerId(customerId).stream().mapToDouble(FinancialGoal::getMonthlyContribution).sum())
                : 0.0;
        m.setMonthlyGoalContributions(goalContrib);
        double remainingAfterGoals = round2(m.getDisposableIncome() - goalContrib);
        m.setRemainingAfterGoals(remainingAfterGoals);

        double totalAssets = round2(availBank + p.getSavings() + p.getEmergencyReserve() + p.getInvestments());
        List<Loan.LoanDetail> loanDetails = (l != null && l.getLoanDetails() != null && !l.getLoanDetails().isEmpty())
                ? l.getLoanDetails()
                : (l != null && outstanding > 0
                        ? List.of(Loan.LoanDetail.builder()
                                .loanType(l.getProductType())
                                .outstandingPrincipal(outstanding)
                                .interestRate(rate)
                                .remainingTenure(tenure)
                                .monthlyEmi(emi)
                                .build())
                        : List.of());

        return new FinancialProfileResponse(
                customerId, c.getName(), p.getMonthlyIncome(), p.getMonthlyExpenses(),
                p.getOtherObligations(), p.getSavings(), p.getEmergencyReserve(), p.getOtherIncome(),
                emi, outstanding, rate, tenure, m,
                availBank, p.getInvestments(), totalAssets, goalContrib, remainingAfterGoals, loanDetails);
    }

    public SimulationResponse simulate(String customerId, Requests.SimulationRequest r) {
        if (r == null) {
            throw new IllegalArgumentException("Simulation request cannot be null");
        }
        if (r.scenarioType() == null) {
            throw new IllegalArgumentException("Scenario type is required for simulation");
        }

        var b = get(customerId);
        var current = state(b);
        double income = b.getIncome(), expenses = b.getExpenses(), obligations = b.getOtherObligations();
        double emi = b.getLoan() != null ? b.getLoan().getEmi() : 0.0;
        double rate = b.getLoan() != null ? b.getLoan().getInterestRate() : 0.0;
        int tenure = b.getLoan() != null ? b.getLoan().getRemainingTenure() : 1;
        double outstanding = b.getLoan() != null ? b.getLoan().getOutstanding() : 0.0;

        switch (r.scenarioType()) {
            case INCOME_CHANGE -> {
                double pct = r.incomeChangePercent() == null ? 0 : r.incomeChangePercent();
                if (pct < -100.0) {
                    throw new IllegalArgumentException("Income reduction cannot exceed 100%");
                }
                if (pct > 1000.0) {
                    throw new IllegalArgumentException("Income increase percentage cannot exceed 1000%");
                }
                income = income * (1 + pct / 100.0);
            }
            case EXPENSE_CHANGE -> {
                double delta = r.expenseChange() == null ? 0 : r.expenseChange();
                if (expenses + delta < 0) {
                    throw new IllegalArgumentException("Expense change cannot reduce monthly expenses below zero");
                }
                expenses = expenses + delta;
            }
            case INTEREST_RATE_CHANGE -> {
                if (b.getLoan() == null || outstanding <= 0) {
                    throw new IllegalArgumentException(
                            "Cannot simulate interest rate change: customer has no active loan outstanding");
                }
                if (r.interestRate() == null) {
                    throw new IllegalArgumentException("Interest rate is required for INTEREST_RATE_CHANGE scenario");
                }
                if (r.interestRate() < 0.0 || r.interestRate() > 100.0) {
                    throw new IllegalArgumentException("Interest rate must be between 0% and 100%");
                }
                rate = r.interestRate();
                emi = monthlyPayment(outstanding, rate, tenure);
            }
            case EMI_TENURE_CHANGE -> {
                if (b.getLoan() == null || outstanding <= 0) {
                    throw new IllegalArgumentException(
                            "Cannot simulate EMI or tenure change: customer has no active loan outstanding");
                }
                if (r.emi() == null && r.tenure() == null) {
                    throw new IllegalArgumentException(
                            "Either EMI or tenure must be provided for EMI_TENURE_CHANGE scenario");
                }
                if (r.emi() != null && r.tenure() == null) {
                    if (r.emi() <= 0) {
                        throw new IllegalArgumentException("EMI must be greater than zero");
                    }
                    emi = r.emi();
                    tenure = calculateTenure(outstanding, rate, emi);
                } else if (r.tenure() != null && r.emi() == null) {
                    if (r.tenure() <= 0) {
                        throw new IllegalArgumentException("Tenure must be greater than zero");
                    }
                    tenure = r.tenure();
                    emi = monthlyPayment(outstanding, rate, tenure);
                } else {
                    // Both supplied: validate mathematical consistency
                    if (r.emi() <= 0) {
                        throw new IllegalArgumentException("EMI must be greater than zero");
                    }
                    if (r.tenure() <= 0) {
                        throw new IllegalArgumentException("Tenure must be greater than zero");
                    }
                    int minTenure = calculateTenure(outstanding, rate, r.emi());
                    if (r.tenure() < minTenure) {
                        throw new IllegalArgumentException(String.format(
                                "Supplied EMI of %.2f cannot amortize outstanding loan of %.2f within %d months (minimum %d months required)",
                                r.emi(), outstanding, r.tenure(), minTenure));
                    }
                    emi = r.emi();
                    tenure = r.tenure();
                }
            }
            case NEW_OBLIGATION -> {
                if (r.newObligation() == null) {
                    throw new IllegalArgumentException("New obligation amount is required for NEW_OBLIGATION scenario");
                }
                if (r.newObligation() < 0) {
                    throw new IllegalArgumentException("New obligation amount cannot be negative");
                }
                obligations = obligations + r.newObligation();
            }
            case COMBINED -> {
                if (r.simulatedIncome() != null) {
                    if (r.simulatedIncome() < 0) {
                        throw new IllegalArgumentException("Simulated income cannot be negative");
                    }
                    income = r.simulatedIncome();
                } else if (r.incomeChangePercent() != null) {
                    income = income * (1 + r.incomeChangePercent() / 100.0);
                }

                if (r.simulatedExpenses() != null) {
                    if (r.simulatedExpenses() < 0) {
                        throw new IllegalArgumentException("Simulated expenses cannot be negative");
                    }
                    expenses = r.simulatedExpenses();
                } else if (r.expenseChange() != null) {
                    expenses = Math.max(0, expenses + r.expenseChange());
                }

                if (r.newObligation() != null) {
                    if (r.newObligation() < 0) {
                        throw new IllegalArgumentException("New obligation amount cannot be negative");
                    }
                    obligations = obligations + r.newObligation();
                }

                if (r.interestRate() != null) {
                    if (r.interestRate() < 0.0 || r.interestRate() > 100.0) {
                        throw new IllegalArgumentException("Interest rate must be between 0% and 100%");
                    }
                    rate = r.interestRate();
                }

                if (r.emi() != null && r.emi() > 0) {
                    emi = r.emi();
                }
                if (r.tenure() != null && r.tenure() > 0) {
                    tenure = r.tenure();
                }
            }
        }
        if (income < 0 || expenses < 0 || obligations < 0 || emi < 0 || rate < 0 || tenure <= 0) {
            throw new IllegalArgumentException("Calculated simulation values are invalid");
        }
        var m = analysis.analyze(income, expenses, obligations, emi);

        // BK-02: Preserve baseline available balance stock metric from digital twin
        // baseline
        double baselineAvailableBalance = b.getAvailableBankBalance() > 0
                ? b.getAvailableBankBalance()
                : (current.metrics() != null ? current.metrics().getAvailableBalance() : 0.0);
        m.setAvailableBalance(baselineAvailableBalance);
        double goalContrib = b.getMonthlyGoalContributions() > 0
                ? b.getMonthlyGoalContributions()
                : (current.metrics() != null ? current.metrics().getMonthlyGoalContributions() : 0.0);
        m.setMonthlyGoalContributions(goalContrib);
        m.setRemainingAfterGoals(round2(m.getDisposableIncome() - goalContrib));

        // BK-05: Make simulation impact comparisons null-safe
        var currentMetrics = current.metrics();
        String currentStress = currentMetrics != null && currentMetrics.getFinancialStress() != null
                ? currentMetrics.getFinancialStress()
                : "";
        String currentRisk = currentMetrics != null && currentMetrics.getRepaymentRisk() != null
                ? currentMetrics.getRepaymentRisk()
                : "";
        String simStress = m.getFinancialStress() != null ? m.getFinancialStress() : "";
        String simRisk = m.getRepaymentRisk() != null ? m.getRepaymentRisk() : "";
        double currentDisposable = currentMetrics != null ? currentMetrics.getDisposableIncome() : 0.0;

        var impact = new SimulationImpact(
                income - current.monthlyIncome(),
                expenses - current.monthlyExpenses(),
                obligations - current.otherObligations(),
                emi - current.currentEmi(),
                rate - current.interestRate(),
                m.getDisposableIncome() - currentDisposable,
                Objects.equals(simStress, currentStress) ? "Unchanged" : simStress,
                Objects.equals(simRisk, currentRisk) ? "Unchanged" : simRisk);

        var sim = Simulation.builder()
                .id("SIM-" + UUID.randomUUID())
                .bankId(b.getBankId() != null ? b.getBankId() : BankContext.resolveBankIdOrDefault("BANK-A"))
                .customerId(customerId)
                .name(r.name() != null ? r.name() : r.scenarioType().name())
                .changeDescription(r.changeDescription())
                .scenarioType(r.scenarioType())
                .baseTwinId(b.getId())
                .baseTwinVersion(b.getVersion())
                .simulatedState(Simulation.SimulationState.builder()
                        .income(income)
                        .expenses(expenses)
                        .obligations(obligations)
                        .emi(emi)
                        .tenure(tenure)
                        .rate(rate)
                        .balance(m.getDisposableIncome())
                        .build())
                .impact(m)
                .estimatedTotalRepayment(analysis.totalRepayment(emi, tenure))
                .createdAt(Instant.now())
                .build();
        sim = simulations.save(sim);
        var simState = new FinancialTwinState(income, expenses, obligations, b.getSavings(), b.getEmergencyReserve(),
                emi, outstanding, rate, tenure, m, baselineAvailableBalance, b.getInvestments());
        return new SimulationResponse(sim.getId(), r.scenarioType().name(), current, simState, impact, sim);
    }

    public int calculateTenure(double principal, double annualRate, double emi) {
        if (principal <= 0)
            return 1;
        if (emi <= 0)
            throw new IllegalArgumentException("EMI must be greater than zero");
        double r = annualRate / 1200.0;
        if (r == 0) {
            return Math.max(1, (int) Math.ceil(principal / emi));
        }
        double monthlyInterest = principal * r;
        if (emi <= monthlyInterest) {
            throw new IllegalArgumentException(String.format(
                    "Monthly EMI (%.2f) must exceed monthly interest charges (%.2f) to amortize the loan",
                    emi, monthlyInterest));
        }
        double ratio = (principal * r) / emi;
        double months = -Math.log(1.0 - ratio) / Math.log(1.0 + r);
        return Math.max(1, (int) Math.ceil(months));
    }

    private FinancialTwinState state(FinancialTwin b) {
        var l = b.getLoan();
        double emi = l != null ? l.getEmi() : 0.0;
        double outstanding = l != null ? l.getOutstanding() : 0.0;
        double rate = l != null ? l.getInterestRate() : 0.0;
        int tenure = l != null ? l.getRemainingTenure() : 1;
        double availBank = b.getAvailableBankBalance() > 0
                ? b.getAvailableBankBalance()
                : (b.getFinancialMetrics() != null ? b.getFinancialMetrics().getAvailableBalance() : 0.0);
        return new FinancialTwinState(
                b.getIncome(), b.getExpenses(), b.getOtherObligations(),
                b.getSavings(), b.getEmergencyReserve(), emi,
                outstanding, rate, tenure, b.getFinancialMetrics(), availBank, b.getInvestments());
    }

    public double monthlyPayment(double principal, double annualRate, int months) {
        if (principal <= 0 || months <= 0)
            return 0;
        double r = annualRate / 1200.0;
        if (r == 0)
            return principal / months;
        return principal * r * Math.pow(1 + r, months) / (Math.pow(1 + r, months) - 1);
    }

    public List<Simulation> simulations(String customerId) {
        if (BankContext.getCurrentPrincipal() != null) {
            customers.findById(customerId).ifPresent(c -> BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer"));
        }
        return simulations.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .filter(s -> BankContext.matchesCurrentBank(s.getBankId()))
                .toList();
    }

    public void deleteSimulation(String customerId, String id) {
        var sim = simulations.findById(id).orElseThrow();
        BankContext.assertResourceBelongsToCurrentBank(sim.getBankId(), "simulation");
        if (!customerId.equals(sim.getCustomerId())) {
            throw new IllegalArgumentException("Simulation does not belong to this customer");
        }
        simulations.delete(sim);
    }
}
