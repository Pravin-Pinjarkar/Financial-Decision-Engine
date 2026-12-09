package com.liquidex.service;

import com.liquidex.dto.DecisionHistoryDto;
import com.liquidex.dto.OptimizationResultDto;
import com.liquidex.model.DecisionHistoryDocument;
import com.liquidex.repository.DecisionHistoryRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class DecisionHistoryService {

    private final DecisionHistoryRepository decisionHistoryRepository;
    private final List<DecisionHistoryDto> inMemoryHistory = new ArrayList<>();

    public DecisionHistoryService(DecisionHistoryRepository decisionHistoryRepository) {
        this.decisionHistoryRepository = decisionHistoryRepository;
    }

    public void recordDecision(OptimizationResultDto optResult) {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("M/d/yyyy, h:mm:ss a"));
        String mode = optResult.getMode() != null ? optResult.getMode() : "LOCAL_DEMO";
        int transfersCount = optResult.getRecommendations() != null ? optResult.getRecommendations().size() : 0;
        double cost = optResult.getTotalTransferCost() != null ? optResult.getTotalTransferCost() : 0.0;
        
        String scenarioDesc = "Normal Operation";
        if (optResult.getScenario() != null) {
            scenarioDesc = String.format("Shock: %.1f, Funding Δ: %.1f%%, FX: %.1f",
                    optResult.getScenario().getWithdrawalShock(),
                    optResult.getScenario().getFundingCostChange(),
                    optResult.getScenario().getFxShock());
        }

        DecisionHistoryDto dto = new DecisionHistoryDto(null, timestamp, mode, transfersCount, cost, scenarioDesc);
        dto.setDecisionType("SCENARIO_REBALANCING");
        dto.setSolverUsed("Greedy / Rebalancing Engine");
        dto.setStatus("COMPLETED");
        dto.setObjectiveValue(cost);
        dto.setModelName("Branch Liquidity Rebalancing");
        dto.setSummary(transfersCount + " inter-branch transfer(s), total cost " + String.format("%.2f", cost));

        try {
            DecisionHistoryDocument doc = new DecisionHistoryDocument(null, timestamp, mode, transfersCount, cost, scenarioDesc);
            doc.setBankId(com.finview.platform.security.BankContext.resolveBankIdOrDefault("BANK-A"));
            doc.setDecisionType(dto.getDecisionType());
            doc.setSolverUsed(dto.getSolverUsed());
            doc.setStatus(dto.getStatus());
            doc.setObjectiveValue(dto.getObjectiveValue());
            doc.setModelName(dto.getModelName());
            doc.setSummary(dto.getSummary());
            DecisionHistoryDocument saved = decisionHistoryRepository.save(doc);
            dto.setId(saved.getId());
        } catch (Exception e) {
            // Fallback in memory
            inMemoryHistory.add(0, dto);
        }
    }

    public void recordLpDecision(String decisionType, String solverUsed, String status,
                                 Double objectiveValue, String modelName, String summary) {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("M/d/yyyy, h:mm:ss a"));
        DecisionHistoryDto dto = new DecisionHistoryDto(
                null,
                timestamp,
                solverUsed != null ? solverUsed : "LP_SOLVER",
                0,
                0.0,
                summary != null ? summary : "LP Optimization Run"
        );
        dto.setDecisionType(decisionType);
        dto.setSolverUsed(solverUsed);
        dto.setStatus(status);
        dto.setObjectiveValue(objectiveValue);
        dto.setModelName(modelName);
        dto.setSummary(summary);

        try {
            DecisionHistoryDocument doc = new DecisionHistoryDocument(
                    null, timestamp, dto.getMode(), 0, 0.0, dto.getScenarioDescription()
            );
            doc.setBankId(com.finview.platform.security.BankContext.resolveBankIdOrDefault("BANK-A"));
            doc.setDecisionType(decisionType);
            doc.setSolverUsed(solverUsed);
            doc.setStatus(status);
            doc.setObjectiveValue(objectiveValue);
            doc.setModelName(modelName);
            doc.setSummary(summary);
            DecisionHistoryDocument saved = decisionHistoryRepository.save(doc);
            dto.setId(saved.getId());
        } catch (Exception e) {
            inMemoryHistory.add(0, dto);
        }
    }

    public List<DecisionHistoryDto> getHistory() {
        try {
            List<DecisionHistoryDocument> docs = decisionHistoryRepository.findAll().stream()
                    .filter(d -> com.finview.platform.security.BankContext.matchesCurrentBank(d.getBankId()))
                    .sorted(java.util.Comparator.comparing(DecisionHistoryDocument::getId, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
                    .limit(50)
                    .toList();
            if (!docs.isEmpty()) {
                return docs.stream()
                        .map(d -> {
                            DecisionHistoryDto dto = new DecisionHistoryDto(
                                    d.getId(), d.getTimestamp(), d.getMode(),
                                    d.getTransfersCount(), d.getTotalTransferCost(), d.getScenarioDescription()
                            );
                            dto.setDecisionType(d.getDecisionType() != null ? d.getDecisionType() : "SCENARIO_REBALANCING");
                            dto.setSolverUsed(d.getSolverUsed() != null ? d.getSolverUsed() : d.getMode());
                            dto.setStatus(d.getStatus() != null ? d.getStatus() : "COMPLETED");
                            dto.setObjectiveValue(d.getObjectiveValue());
                            dto.setModelName(d.getModelName() != null ? d.getModelName() : d.getScenarioDescription());
                            dto.setSummary(d.getSummary() != null ? d.getSummary() : d.getScenarioDescription());
                            return dto;
                        })
                        .collect(Collectors.toList());
            }
        } catch (Exception e) {
            // MongoDB unreadable, return memory list
        }
        return inMemoryHistory;
    }
}
