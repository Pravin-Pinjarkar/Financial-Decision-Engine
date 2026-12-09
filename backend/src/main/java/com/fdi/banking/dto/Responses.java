package com.fdi.banking.dto;

import com.fdi.banking.model.*;
import java.util.*;

public final class Responses {
        private Responses() {
        }

        public record LoginResponse(String token, String userId, String role, String displayName, String customerId) {
                public LoginResponse(String userId, String role, String displayName, String customerId) {
                        this(null, userId, role, displayName, customerId);
                }
        }

        public record NegotiationCase(
                        NegotiationRequest request,
                        Customer customer,
                        Loan loan,
                        FinancialTwin twin,
                        List<Simulation> simulations,
                        List<RepaymentProposal> proposals,
                        List<NegotiationMessage> messages,
                        List<AuditEvent> audit) {
        }

        public record FinancialProfileResponse(
                        String customerId,
                        String customerName,
                        double monthlyIncome,
                        double monthlyExpenses,
                        double otherObligations,
                        double savingsBalance,
                        double emergencyReserve,
                        double otherIncome,
                        double currentEmi,
                        double outstandingBalance,
                        double interestRate,
                        int remainingTenureMonths,
                        FinancialMetrics metrics,
                        double availableBankBalance,
                        double investments,
                        double totalSavingsAndAssets,
                        double monthlyGoalContributions,
                        double remainingAfterGoals,
                        List<Loan.LoanDetail> loans) {
                public FinancialProfileResponse(
                                String customerId,
                                String customerName,
                                double monthlyIncome,
                                double monthlyExpenses,
                                double otherObligations,
                                double savingsBalance,
                                double emergencyReserve,
                                double otherIncome,
                                double currentEmi,
                                double outstandingBalance,
                                double interestRate,
                                int remainingTenureMonths,
                                FinancialMetrics metrics) {
                        this(customerId, customerName, monthlyIncome, monthlyExpenses, otherObligations,
                                        savingsBalance, emergencyReserve, otherIncome, currentEmi,
                                        outstandingBalance, interestRate, remainingTenureMonths, metrics,
                                        metrics != null ? metrics.getAvailableBalance() : 0.0,
                                        0.0,
                                        (metrics != null ? metrics.getAvailableBalance() : 0.0) + savingsBalance + emergencyReserve,
                                        metrics != null ? metrics.getMonthlyGoalContributions() : 0.0,
                                        metrics != null ? metrics.getRemainingAfterGoals() : (metrics != null ? metrics.getDisposableIncome() : 0.0),
                                        List.of());
                }
        }

        public record SimulationResponse(
                        String simulationId,
                        String scenarioType,
                        FinancialTwinState current,
                        FinancialTwinState simulated,
                        SimulationImpact impact,
                        Simulation savedSimulation) {
        }

        public record FinancialTwinState(
                        double monthlyIncome,
                        double monthlyExpenses,
                        double otherObligations,
                        double savingsBalance,
                        double emergencyReserve,
                        double currentEmi,
                        double outstandingBalance,
                        double interestRate,
                        int remainingTenureMonths,
                        FinancialMetrics metrics,
                        double availableBankBalance,
                        double investments) {
                public FinancialTwinState(
                                double monthlyIncome,
                                double monthlyExpenses,
                                double otherObligations,
                                double savingsBalance,
                                double emergencyReserve,
                                double currentEmi,
                                double outstandingBalance,
                                double interestRate,
                                int remainingTenureMonths,
                                FinancialMetrics metrics) {
                        this(monthlyIncome, monthlyExpenses, otherObligations, savingsBalance, emergencyReserve,
                                        currentEmi, outstandingBalance, interestRate, remainingTenureMonths, metrics,
                                        metrics != null ? metrics.getAvailableBalance() : 0.0, 0.0);
                }
        }

        public record SimulationImpact(
                        double incomeChange,
                        double expenseChange,
                        double obligationChange,
                        double emiChange,
                        double interestRateChange,
                        double disposableIncomeChange,
                        String stressChange,
                        String riskChange) {
        }

        public record RepaymentPlanCandidate(
                        String planName,
                        double emi,
                        int tenure,
                        double estimatedTotalRepayment,
                        String estimatedStress,
                        String estimatedRisk,
                        String expectedRecovery,
                        String policyConstraintStatus,
                        double finalPayment,
                        double totalInterest,
                        double storedContractualEmi,
                        double estimatedContractualRemainingOutflow,
                        double theoreticalReducingBalanceRepayment,
                        double totalRepaymentDifference,
                        double monthlyCashFlowRelief,
                        double postRestructuringCashFlow,
                        String mathematicalStatus,
                        String affordabilityStatus,
                        String proposalType) {
                public RepaymentPlanCandidate(
                                String planName,
                                double emi,
                                int tenure,
                                double estimatedTotalRepayment,
                                String estimatedStress,
                                String estimatedRisk,
                                String expectedRecovery,
                                String policyConstraintStatus) {
                        this(
                                        planName,
                                        emi,
                                        tenure,
                                        estimatedTotalRepayment,
                                        estimatedStress,
                                        estimatedRisk,
                                        expectedRecovery,
                                        policyConstraintStatus,
                                        emi,
                                        0.0,
                                        emi,
                                        emi * tenure,
                                        estimatedTotalRepayment,
                                        0.0,
                                        0.0,
                                        0.0,
                                        "ILLUSTRATIVE_SCENARIO",
                                        "FINANCIAL_DATA_UNAVAILABLE",
                                        "ILLUSTRATIVE_SCENARIO");
                }
        }
}
