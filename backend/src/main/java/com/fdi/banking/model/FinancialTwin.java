package com.fdi.banking.model;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "fdi_financial_twins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FinancialTwin {
    @Id
    private String id;

    @Indexed
    @Builder.Default
    private String bankId = "BANK-A";

    @Indexed
    private String customerId;
    private double income;
    private double expenses;
    private double otherObligations;
    private double savings;
    private double emergencyReserve;
    @Builder.Default
    private double investments = 0.0;
    @Builder.Default
    private double availableBankBalance = 0.0;
    @Builder.Default
    private double totalSavingsAndAssets = 0.0;
    @Builder.Default
    private double monthlyGoalContributions = 0.0;
    @Builder.Default
    private double remainingAfterGoals = 0.0;
    private LoanSnapshot loan;
    @Builder.Default
    private List<LoanSnapshot> loans = new ArrayList<>();
    private FinancialMetrics financialMetrics;
    private int version;
    private String state;
    private Instant createdAt;
    private Instant updatedAt;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LoanSnapshot {
        private String loanAccount;
        private String loanType;
        private double outstanding;
        private double emi;
        private double interestRate;
        private int remainingTenure;
    }
}
