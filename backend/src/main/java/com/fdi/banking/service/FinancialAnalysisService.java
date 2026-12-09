package com.fdi.banking.service;

import com.fdi.banking.model.FinancialMetrics;
import org.springframework.stereotype.Service;

@Service
public class FinancialAnalysisService {

    public FinancialMetrics analyze(double income, double expenses, double obligations, double emi) {
        double disposableBeforeGoals = Math.round((income - expenses - obligations - emi) * 100.0) / 100.0;
        String capacity = disposableBeforeGoals >= 10000 ? "Strong"
                : disposableBeforeGoals >= 5000 ? "Moderate"
                : disposableBeforeGoals >= 0 ? "Limited"
                : "Insufficient";
        String stress = disposableBeforeGoals < 0 ? "Very High"
                : disposableBeforeGoals < 3000 ? "High"
                : disposableBeforeGoals < 8000 ? "Medium"
                : "Low";
        String risk = disposableBeforeGoals < 0 ? "High"
                : disposableBeforeGoals < 5000 ? "Medium"
                : "Low";
        return FinancialMetrics.builder()
                .disposableIncome(disposableBeforeGoals)
                .availableBalance(0.0)
                .monthlyGoalContributions(0.0)
                .remainingAfterGoals(disposableBeforeGoals)
                .repaymentCapacity(capacity)
                .financialStress(stress)
                .repaymentRisk(risk)
                .build();
    }

    public double totalRepayment(double emi, int tenure) {
        return emi * tenure;
    }
}
