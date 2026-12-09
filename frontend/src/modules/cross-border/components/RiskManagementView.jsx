import React, { useState } from "react";
import {
  ShieldAlert,
  AlertTriangle,
  Clock,
  CheckCircle2,
  RefreshCw,
  ArrowRight,
  ShieldCheck,
  AlertCircle,
  HelpCircle,
  Building,
  Layers,
  Send,
  Check,
  XCircle,
  FileCheck,
} from "lucide-react";
import { StatCard, Card } from "./common/Card";
import { Badge, RiskBadge, StatusBadge } from "./common/Badge";
import { LoadingSpinner, EmptyState } from "./common/LoadingSpinner";
import { Modal } from "./common/Modal";

import { cbFetch as fetch } from "../cbFetch";

import { apiUrl } from "@/lib/apiConfig";

const API_BASE_URL = apiUrl("/api/cross-border");

export function RiskManagementView({
  risks = [],
  transactions = [],
  loading = false,
  error = "",
  onRetry,
}) {
  const [selectedRisk, setSelectedRisk] = useState(null);
  const [resolving, setResolving] = useState(false);
  const [actionSuccessMessage, setActionSuccessMessage] = useState("");
  const [simScenario, setSimScenario] = useState("UNUSUAL_AMOUNT");
  const [simAmount, setSimAmount] = useState("450000");
  const [simulating, setSimulating] = useState(false);
  const [selectedTxRef, setSelectedTxRef] = useState("");
  const [assessingExisting, setAssessingExisting] = useState(false);

  const handleRunSimulation = async () => {
    try {
      setSimulating(true);
      setActionSuccessMessage("");
      const res = await fetch(`${API_BASE_URL}/risk/simulate`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          scenario: simScenario,
          amountInr: Number(simAmount) || 450000,
        }),
      });
      if (res.ok) {
        setActionSuccessMessage(
          `[DEMO / SANDBOX SIMULATION] Risk simulation (${simScenario}) executed and persisted to payment_risk_assessments.`
        );
        if (onRetry) onRetry();
      } else {
        const err = await res.json().catch(() => ({}));
        alert("Simulation failed: " + (err.error || res.statusText));
      }
    } catch (e) {
      alert("Simulation error: " + e.message);
    } finally {
      setSimulating(false);
    }
  };

  const handleAssessExisting = async () => {
    const refToAssess =
      selectedTxRef ||
      transactions[0]?.paymentReference ||
      transactions[0]?.transactionId;
    if (!refToAssess) return;
    try {
      setAssessingExisting(true);
      setActionSuccessMessage("");
      const res = await fetch(`${API_BASE_URL}/risk/assess-existing`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ paymentReference: refToAssess }),
      });
      if (res.ok) {
        const data = await res.json();
        setActionSuccessMessage(
          `Post-transaction monitoring completed for ${refToAssess}: ${data.severity} (${data.decision}).`
        );
        if (onRetry) onRetry();
      } else {
        const err = await res.json().catch(() => ({}));
        alert("Assessment failed: " + (err.error || res.statusText));
      }
    } catch (e) {
      alert("Assessment error: " + e.message);
    } finally {
      setAssessingExisting(false);
    }
  };

  // Summary Metrics calculated strictly from real persisted risks
  const totalCount = risks.length;
  const highCount = risks.filter(
    (r) => (r.severity || r.riskLevel || "").toUpperCase() === "HIGH"
  ).length;
  const mediumCount = risks.filter(
    (r) => (r.severity || r.riskLevel || "").toUpperCase() === "MEDIUM"
  ).length;
  const underReviewCount = risks.filter(
    (r) => (r.resolutionStatus || r.status || "").toUpperCase() === "UNDER_REVIEW"
  ).length;

  const formatDate = (dateStr) => {
    if (!dateStr) return "—";
    try {
      const d = new Date(dateStr);
      return d.toLocaleDateString("en-US", {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
    } catch {
      return String(dateStr);
    }
  };

  // Resolution Action Handler
  const handleResolveAction = async (assessmentId, action) => {
    try {
      setResolving(true);
      setActionSuccessMessage("");
      const res = await fetch(`${API_BASE_URL}/risk/resolve`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          assessmentId,
          action,
          notes: `Action '${action}' applied by authorized Compliance Officer`,
          reviewer: "Compliance Desk",
        }),
      });

      if (res.ok) {
        setActionSuccessMessage(`Risk assessment successfully updated to '${action}' status.`);
        setSelectedRisk(null);
        if (onRetry) onRetry(); // reload list
      } else {
        const err = await res.json();
        alert("Failed to update risk assessment: " + (err.error || res.statusText));
      }
    } catch (e) {
      alert("Error updating risk assessment: " + e.message);
    } finally {
      setResolving(false);
    }
  };

  if (loading && risks.length === 0) {
    return (
      <div className="view-content">
        <LoadingSpinner text="Fetching persisted risk assessments from MongoDB..." center />
      </div>
    );
  }

  return (
    <div className="view-content risk-management-view">
      {/* Error Alert with Retry */}
      {error && (
        <div className="alert alert-danger" role="alert">
          <AlertCircle size={20} className="alert-icon" />
          <div className="alert-content">
            <span className="alert-title">Unable to Load Risk Feed</span>
            <p className="alert-message">{error}</p>
          </div>
          {onRetry && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onRetry}
            >
              <RefreshCw size={14} />
              <span>Retry</span>
            </button>
          )}
        </div>
      )}

      {actionSuccessMessage && (
        <div className="alert alert-success" role="alert">
          <CheckCircle2 size={18} className="alert-icon" />
          <span>{actionSuccessMessage}</span>
        </div>
      )}

      {/* Summary KPI Cards */}
      <div className="stat-cards-grid">
        <StatCard
          title="Total Risk Assessments"
          value={totalCount.toString()}
          subtitle="Persisted in payment_risk_assessments"
          icon={ShieldCheck}
        />
        <StatCard
          title="High Severity Flags"
          value={highCount.toString()}
          subtitle={highCount > 0 ? "Mandatory compliance blocks active" : "No blocking alerts"}
          icon={ShieldAlert}
          alert={highCount > 0}
        />
        <StatCard
          title="Medium Risk Factors"
          value={mediumCount.toString()}
          subtitle="Corridor latency / intermediary checks"
          icon={AlertTriangle}
          alert={mediumCount > 0}
        />
        <StatCard
          title="Pending Compliance Review"
          value={underReviewCount.toString()}
          subtitle={underReviewCount > 0 ? "Action required to unblock routes" : "All items cleared"}
          icon={Clock}
          alert={underReviewCount > 0}
        />
      </div>

      {/* Main Risk Table */}
      <Card
        title="Active Risk Evaluations & Remediation Desk"
        subtitle="Audited risk findings from the decision engine"
      >
        {risks.length === 0 ? (
          <EmptyState
            icon={ShieldCheck}
            title="No active risk assessments"
            description="The risk engine currently reports no active flags. All corridors are operating within standard parameters."
          />
        ) : (
          <div className="table-responsive">
            <table className="enterprise-table risk-table">
              <thead>
                <tr>
                  <th>Assessment ID</th>
                  <th>Payment Ref</th>
                  <th>Amount</th>
                  <th>Severity</th>
                  <th>Triggered Rule</th>
                  <th>Detected Reason</th>
                  <th>Assessed At</th>
                  <th>Decision</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {risks.map((r, idx) => {
                  const id = r.assessmentId || r.transactionId || `RISK-${idx}`;
                  const ref = r.transactionReference || r.transactionId || "—";
                  const sev = (r.severity || r.riskLevel || "MEDIUM").toUpperCase();
                  const dec = (r.decision || (sev === "HIGH" ? "BLOCK" : "REVIEW")).toUpperCase();
                  const st = (r.resolutionStatus || r.status || "UNDER_REVIEW").toUpperCase();

                  return (
                    <tr key={id} className="risk-row">
                      <td>
                        <span className="mono-cell bold">{id}</span>
                      </td>
                      <td>
                        <span className="mono-cell">{ref}</span>
                      </td>
                      <td>
                        <span className="mono-cell">
                          {r.amount != null ? `INR ${Number(r.amount).toLocaleString()}` : "—"}
                        </span>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            sev === "HIGH"
                              ? "badge-danger"
                              : sev === "MEDIUM"
                              ? "badge-warning"
                              : "badge-success"
                          }`}
                        >
                          {sev}
                        </span>
                      </td>
                      <td>
                        <span className="bold">{r.ruleName || r.stage || "Corridor Rule"}</span>
                        {r.ruleId && <span className="sub-code mono-cell">{r.ruleId}</span>}
                      </td>
                      <td className="risk-explanation-cell">
                        <p className="explanation-text">{r.explanation || r.reason || "Review required"}</p>
                      </td>
                      <td>
                        <span className="date-cell">{formatDate(r.assessmentTimestamp)}</span>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            dec === "BLOCK"
                              ? "badge-danger"
                              : dec === "REVIEW"
                              ? "badge-warning"
                              : "badge-success"
                          }`}
                        >
                          {dec}
                        </span>
                      </td>
                      <td>
                        <StatusBadge status={st} />
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-secondary btn-xs"
                          onClick={() => setSelectedRisk(r)}
                        >
                          <span>Review</span>
                          <ArrowRight size={12} />
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      {/* Review & Resolution Modal */}
      {selectedRisk && (
        <Modal
          isOpen={Boolean(selectedRisk)}
          onClose={() => setSelectedRisk(null)}
          title={`Remediate Risk Assessment: ${selectedRisk.assessmentId || selectedRisk.transactionId}`}
          subtitle="Authorized review actions for this compliance item"
          maxWidth="640px"
          footer={
            <div className="modal-footer-actions">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setSelectedRisk(null)}
                disabled={resolving}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-success"
                onClick={() => handleResolveAction(selectedRisk.assessmentId || selectedRisk.transactionId, "APPROVED")}
                disabled={resolving}
              >
                <Check size={14} />
                <span>Approve & Unblock</span>
              </button>
              <button
                type="button"
                className="btn btn-warning"
                onClick={() => handleResolveAction(selectedRisk.assessmentId || selectedRisk.transactionId, "FLAGGED")}
                disabled={resolving}
              >
                <AlertTriangle size={14} />
                <span>Flag for Investigation</span>
              </button>
            </div>
          }
        >
          <div className="risk-modal-body">
            <div className="risk-modal-header-box">
              <div>
                <span className="modal-label">Triggered Rule</span>
                <h4 className="modal-rule-title">
                  {selectedRisk.ruleName || selectedRisk.stage || "Corridor Rule"}
                </h4>
                {selectedRisk.ruleId && (
                  <span className="mono-cell">{selectedRisk.ruleId}</span>
                )}
              </div>
              <span
                className={`badge ${
                  (selectedRisk.severity || "").toUpperCase() === "HIGH"
                    ? "badge-danger"
                    : (selectedRisk.severity || "").toUpperCase() === "LOW"
                    ? "badge-success"
                    : "badge-warning"
                }`}
              >
                {(selectedRisk.severity || selectedRisk.riskLevel || "MEDIUM").toUpperCase()} SEVERITY
              </span>
            </div>

            <div className="risk-modal-fields-grid">
              <div className="modal-field-box">
                <span className="modal-field-lbl">Associated Payment Reference</span>
                <span className="modal-field-val mono-cell">
                  {selectedRisk.transactionReference || selectedRisk.transactionId || "—"}
                </span>
              </div>

              <div className="modal-field-box">
                <span className="modal-field-lbl">Corridor</span>
                <span className="modal-field-val">
                  {selectedRisk.countryCorridor || "India-to-USA (INR → USD)"}
                </span>
              </div>

              <div className="modal-field-box">
                <span className="modal-field-lbl">Decision</span>
                <span className="modal-field-val bold">
                  {selectedRisk.decision || "BLOCK / REVIEW"}
                </span>
              </div>

              <div className="modal-field-box">
                <span className="modal-field-lbl">Current State</span>
                <span className="modal-field-val">
                  {selectedRisk.resolutionStatus || selectedRisk.status || "UNDER_REVIEW"}
                </span>
              </div>
            </div>

            <div className="risk-modal-notes-box">
              <span className="modal-label">Finding Explanation</span>
              <p className="explanation-paragraph">
                {selectedRisk.explanation || selectedRisk.reason || "Additional verification needed before payment route execution."}
              </p>
            </div>

            <div className="modal-compliance-notice">
              <span className="compliance-notice-title">Compliance Disclaimer:</span>
              <p className="compliance-notice-desc">
                This rule evaluation is part of the FinDecision cross-border routing demonstration.
                It illustrates mandatory risk blocking behavior without connecting to real law-enforcement intelligence networks.
              </p>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
