package bank_decision_engine_backend.model.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Persisted Risk Assessment Record.
 * Collection: payment_risk_assessments
 *
 * Stores risk findings, severity, triggered rule, and resolution actions.
 * Clearly separates demo rules from production compliance integrations.
 */
@Document(collection = "payment_risk_assessments")
public class PaymentRiskAssessmentEntity {

    @Id
    private String id;

    @Indexed
    private String bankId;

    @Indexed(unique = true)
    private String assessmentId;

    @Indexed
    private String transactionReference;

    private String customerId;
    private String ruleId;
    private String ruleName;

    /** Severity: LOW, MEDIUM, HIGH */
    @Indexed
    private String severity;

    /** Numeric risk score: 0-100 */
    private Integer riskScore;

    /** Decision: PASS, REVIEW, BLOCK */
    @Indexed
    private String decision;

    private String explanation;
    private String stage;

    /** Assessment Type: PRE_TRANSACTION, POST_TRANSACTION, SIMULATION */
    private String assessmentType;

    /** Simulation indicator */
    private boolean simulated;

    /** Resolution Status: UNDER_REVIEW, RESOLVED, DISMISSED, FLAGGED, APPROVED */
    @Indexed
    private String resolutionStatus;

    private String countryCorridor;
    private BigDecimal amount;
    private String currency;

    private String resolutionNotes;
    private String resolvedBy;
    private LocalDateTime resolvedAt;

    private LocalDateTime assessmentTimestamp;

    // Historical transaction snapshot & recommended action
    private Integer historicalCount;
    private List<String> historicalReferences;
    private BigDecimal historicalTotal;
    private BigDecimal historicalAverage;
    private Double appliedMultiplier;
    private BigDecimal calculatedThreshold;
    private String baselineType;
    private String recommendedAction;

    public PaymentRiskAssessmentEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBankId() { return bankId; }
    public void setBankId(String bankId) { this.bankId = bankId; }

    public String getAssessmentId() { return assessmentId; }
    public void setAssessmentId(String assessmentId) { this.assessmentId = assessmentId; }

    public String getTransactionReference() { return transactionReference; }
    public void setTransactionReference(String transactionReference) { this.transactionReference = transactionReference; }

    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }

    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }

    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }

    public String getResolutionStatus() { return resolutionStatus; }
    public void setResolutionStatus(String resolutionStatus) { this.resolutionStatus = resolutionStatus; }

    public String getCountryCorridor() { return countryCorridor; }
    public void setCountryCorridor(String countryCorridor) { this.countryCorridor = countryCorridor; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getResolutionNotes() { return resolutionNotes; }
    public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }

    public String getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(String resolvedBy) { this.resolvedBy = resolvedBy; }

    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime resolvedAt) { this.resolvedAt = resolvedAt; }

    public LocalDateTime getAssessmentTimestamp() { return assessmentTimestamp; }
    public void setAssessmentTimestamp(LocalDateTime assessmentTimestamp) { this.assessmentTimestamp = assessmentTimestamp; }

    public String getCustomerId() { return customerId; }
    public void setCustomerId(String customerId) { this.customerId = customerId; }

    public Integer getRiskScore() { return riskScore; }
    public void setRiskScore(Integer riskScore) { this.riskScore = riskScore; }

    public String getAssessmentType() { return assessmentType; }
    public void setAssessmentType(String assessmentType) { this.assessmentType = assessmentType; }

    public boolean isSimulated() { return simulated; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }

    public Integer getHistoricalCount() { return historicalCount; }
    public void setHistoricalCount(Integer historicalCount) { this.historicalCount = historicalCount; }

    public List<String> getHistoricalReferences() { return historicalReferences; }
    public void setHistoricalReferences(List<String> historicalReferences) { this.historicalReferences = historicalReferences; }

    public BigDecimal getHistoricalTotal() { return historicalTotal; }
    public void setHistoricalTotal(BigDecimal historicalTotal) { this.historicalTotal = historicalTotal; }

    public BigDecimal getHistoricalAverage() { return historicalAverage; }
    public void setHistoricalAverage(BigDecimal historicalAverage) { this.historicalAverage = historicalAverage; }

    public Double getAppliedMultiplier() { return appliedMultiplier; }
    public void setAppliedMultiplier(Double appliedMultiplier) { this.appliedMultiplier = appliedMultiplier; }

    public BigDecimal getCalculatedThreshold() { return calculatedThreshold; }
    public void setCalculatedThreshold(BigDecimal calculatedThreshold) { this.calculatedThreshold = calculatedThreshold; }

    public String getBaselineType() { return baselineType; }
    public void setBaselineType(String baselineType) { this.baselineType = baselineType; }

    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
}
