package com.liquidex.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "decisions")
public class DecisionHistoryDocument {

    @Id
    private String id;
    private String bankId;
    private String timestamp;
    private String mode;
    private Integer transfersCount;
    private Double totalTransferCost;
    private String scenarioDescription;
    private String decisionType;
    private String solverUsed;
    private String status;
    private Double objectiveValue;
    private String modelName;
    private String summary;

    public DecisionHistoryDocument() {}

    public DecisionHistoryDocument(String id, String timestamp, String mode, Integer transfersCount, Double totalTransferCost, String scenarioDescription) {
        this.id = id;
        this.timestamp = timestamp;
        this.mode = mode;
        this.transfersCount = transfersCount;
        this.totalTransferCost = totalTransferCost;
        this.scenarioDescription = scenarioDescription;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBankId() { return bankId; }
    public void setBankId(String bankId) { this.bankId = bankId; }

    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public Integer getTransfersCount() { return transfersCount; }
    public void setTransfersCount(Integer transfersCount) { this.transfersCount = transfersCount; }

    public Double getTotalTransferCost() { return totalTransferCost; }
    public void setTotalTransferCost(Double totalTransferCost) { this.totalTransferCost = totalTransferCost; }

    public String getScenarioDescription() { return scenarioDescription; }
    public void setScenarioDescription(String scenarioDescription) { this.scenarioDescription = scenarioDescription; }

    public String getDecisionType() { return decisionType; }
    public void setDecisionType(String decisionType) { this.decisionType = decisionType; }

    public String getSolverUsed() { return solverUsed; }
    public void setSolverUsed(String solverUsed) { this.solverUsed = solverUsed; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Double getObjectiveValue() { return objectiveValue; }
    public void setObjectiveValue(Double objectiveValue) { this.objectiveValue = objectiveValue; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
}
