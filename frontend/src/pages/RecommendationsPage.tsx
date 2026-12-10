import React, { useEffect, useState } from 'react';
import { Check, ChevronDown, ChevronRight, Edit3, Lightbulb, X, ShieldCheck } from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { finviewApi } from '@/services/finviewApi';
import type { RecommendationItem } from '@/types/finview';

const SEVERITY_BADGE: Record<string, string> = {
  HIGH: 'bg-red-50 text-red-700 border-red-200',
  MEDIUM: 'bg-amber-50 text-amber-700 border-amber-200',
  LOW: 'bg-emerald-50 text-emerald-700 border-emerald-200',
};

const STATUS_BADGE: Record<string, string> = {
  PENDING: 'bg-slate-100 text-slate-700 border-slate-200',
  APPROVE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  REJECT: 'bg-red-50 text-red-700 border-red-200',
  REJECTED: 'bg-red-50 text-red-700 border-red-200',
  MODIFY: 'bg-blue-50 text-blue-700 border-blue-200',
  MODIFIED: 'bg-blue-50 text-blue-700 border-blue-200',
};

export default function RecommendationsPage({
  moduleFilter,
  title,
  subtitle,
}: {
  moduleFilter?: string;
  title?: string;
  subtitle?: string;
} = {}) {
  const { session } = useAuth();
  const [items, setItems] = useState<RecommendationItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<RecommendationItem | null>(null);
  const [decision, setDecision] = useState<'APPROVE' | 'REJECT' | 'MODIFY'>('APPROVE');
  const [notes, setNotes] = useState('');
  const [revisedSeverity, setRevisedSeverity] = useState('MEDIUM');
  const [revisedAction, setRevisedAction] = useState('');
  const [additionalVerification, setAdditionalVerification] = useState('Enhanced Correspondent Due Diligence');
  const [revisedReviewStatus, setRevisedReviewStatus] = useState('APPROVED_WITH_CONDITIONS');
  const [modificationReason, setModificationReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [expandedHistory, setExpandedHistory] = useState<Record<string, boolean>>({});

  const canDecide = session?.role === 'PAYMENT_FX_OFFICER';

  const load = (background = false) => {
    if (!background) {
      setLoading(true);
    }
    finviewApi
      .getRecommendations(background)
      .then((list) => {
        const all = list || [];
        setItems(moduleFilter ? all.filter((item) => item.module === moduleFilter) : all);
        setError(null);
      })
      .catch((err) => setError(err?.message || 'Failed to load recommendations'))
      .finally(() => {
        if (!background) {
          setLoading(false);
        }
      });
  };

  useEffect(() => {
    load(false);
    const timer = setInterval(() => {
      load(true);
    }, 10000);
    return () => clearInterval(timer);
  }, [moduleFilter]);

  const openModal = (item: RecommendationItem, mode: 'APPROVE' | 'REJECT' | 'MODIFY') => {
    setSelected(item);
    setDecision(mode);
    setNotes(item.reviewerNotes || '');
    const mp = (item.modifiedParameters || {}) as Record<string, unknown>;
    setRevisedSeverity(String(mp.revisedSeverity || item.severity || 'MEDIUM'));
    setRevisedAction(String(mp.revisedAction || item.recommendedAction || ''));
    setAdditionalVerification(
      String(mp.additionalVerification || 'Enhanced Correspondent Due Diligence'),
    );
    setRevisedReviewStatus(String(mp.revisedReviewStatus || 'APPROVED_WITH_CONDITIONS'));
    setModificationReason(String(mp.modificationReason || ''));
  };

  const handleConfirm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setSubmitting(true);
    try {
      const modifiedParameters: Record<string, unknown> | undefined =
        decision === 'MODIFY'
          ? {
              revisedSeverity,
              revisedAction,
              additionalVerification,
              revisedReviewStatus,
              modificationReason,
              reviewerComments: notes,
            }
          : undefined;
      await finviewApi.decideRecommendation(selected.recommendationKey, {
        decision,
        notes,
        modifiedParameters,
      });
      setSelected(null);
      window.dispatchEvent(new CustomEvent('finview:xb-updated'));
      load(false);
    } catch (err: any) {
      setError(err?.message || 'Failed to submit decision');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-xs font-semibold text-[#B45309] uppercase tracking-wider">
            <Lightbulb className="w-4 h-4" />
            Decision Intelligence & Explainability
          </div>
          <h1 className="text-xl font-bold text-[#0F172A] mt-1">
            {title || `Recommendations Center — ${session?.bankName || 'Platform'}`}
          </h1>
          <p className="text-sm text-slate-600 mt-1">
            {subtitle ||
              'Unified module recommendations with explainability drivers. Approvals are restricted to Payment / FX Officer.'}
          </p>
        </div>
        <div className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg border border-slate-200 bg-slate-50 text-xs font-medium text-slate-600">
          <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />
          Live auto-sync (10s)
        </div>
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {error}
        </div>
      )}

      {loading ? (
        <div className="bg-white border border-slate-200 rounded-xl p-8 text-center text-sm text-slate-500">
          Analyzing module recommendations...
        </div>
      ) : items.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl p-8 text-center text-sm text-slate-500">
          <ShieldCheck className="w-8 h-8 text-emerald-600 mx-auto mb-2" />
          All bank intelligence checks are within normal operating tolerances.
        </div>
      ) : (
        <div className="space-y-4">
          {items.map((item) => (
            <div
              key={item.recommendationKey}
              className="bg-white border border-slate-200 rounded-xl p-5 shadow-xs"
            >
              <div className="flex flex-col lg:flex-row lg:items-start lg:justify-between gap-4">
                <div className="space-y-2 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-[11px] font-mono font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-700">
                      {item.recommendationKey}
                    </span>
                    <span className="text-[11px] font-semibold px-2 py-0.5 rounded bg-blue-50 text-[#16325C]">
                      {item.module}
                    </span>
                    <span
                      className={`text-[11px] font-semibold px-2 py-0.5 rounded border ${
                        SEVERITY_BADGE[item.severity] || SEVERITY_BADGE.LOW
                      }`}
                    >
                      {item.severity}
                    </span>
                    <span
                      className={`text-[11px] font-semibold px-2 py-0.5 rounded border ${
                        STATUS_BADGE[item.status] || STATUS_BADGE.PENDING
                      }`}
                    >
                      {item.status}
                    </span>
                  </div>

                  <h3 className="text-base font-bold text-[#0F172A]">{item.title}</h3>
                  <p className="text-sm text-slate-600">{item.summary}</p>
                  <div className="rounded-lg bg-slate-50 border border-slate-200 px-3.5 py-2.5 text-xs text-slate-800">
                    <span className="font-semibold text-[#16325C]">Recommended Action: </span>
                    {item.recommendedAction}
                  </div>

                  {/* Explainability Drivers */}
                  {item.explainabilityFactors?.length > 0 && (
                    <div className="pt-2">
                      <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 mb-1.5">
                        Explainability Factors
                      </div>
                      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2">
                        {item.explainabilityFactors.map((f, idx) => (
                          <div
                            key={`${item.recommendationKey}-${idx}`}
                            className="flex items-center justify-between px-3 py-1.5 rounded-md border border-slate-200 bg-white text-xs"
                          >
                            <span className="text-slate-600">{f.factor}</span>
                            <span className="font-mono font-semibold text-slate-900">{f.value}</span>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}

                  {/* Expandable Historical Transaction Analysis */}
                  {item.historicalAnalysis && (
                    <div className="pt-2">
                      <button
                        type="button"
                        onClick={() =>
                          setExpandedHistory((prev) => ({
                            ...prev,
                            [item.recommendationKey]: !prev[item.recommendationKey],
                          }))
                        }
                        className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#B45309] hover:text-[#9A4D1A] transition cursor-pointer"
                      >
                        {expandedHistory[item.recommendationKey] ? (
                          <ChevronDown className="w-3.5 h-3.5" />
                        ) : (
                          <ChevronRight className="w-3.5 h-3.5" />
                        )}
                        <span>Historical Transaction Analysis</span>
                      </button>

                      {expandedHistory[item.recommendationKey] && (
                        <div className="mt-2 rounded-xl border border-slate-200 bg-slate-50/70 p-4 space-y-3 text-xs">
                          <p className="text-slate-700 leading-relaxed">
                            {item.historicalAnalysis.explanation}
                          </p>
                          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2.5">
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Tx Considered</span>
                              <strong className="text-slate-900 font-mono">
                                {item.historicalAnalysis.transactionsConsidered}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Total History</span>
                              <strong className="text-slate-900 font-mono">
                                ₹{Number(item.historicalAnalysis.totalHistoricalAmount || 0).toLocaleString()}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Historical Avg</span>
                              <strong className="text-slate-900 font-mono">
                                ₹{Number(item.historicalAnalysis.historicalAverage || 0).toLocaleString()}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Multiplier</span>
                              <strong className="text-slate-900 font-mono">
                                {item.historicalAnalysis.appliedMultiplier}x
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Risk Threshold</span>
                              <strong className="text-[#B45309] font-mono">
                                ₹{Number(item.historicalAnalysis.calculatedThreshold || 0).toLocaleString()}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Current Payment</span>
                              <strong className="text-slate-900 font-mono">
                                ₹{Number(item.historicalAnalysis.currentPaymentAmount || 0).toLocaleString()}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Threshold Exceeded</span>
                              <strong className={`font-mono ${item.historicalAnalysis.historicalThresholdExceeded ? 'text-red-700' : 'text-emerald-700'}`}>
                                {item.historicalAnalysis.historicalThresholdExceeded ? 'YES' : 'NO'}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Historical Risk</span>
                              <strong className="text-slate-900">
                                {item.historicalAnalysis.historicalRiskSeverity || 'LOW'}
                              </strong>
                            </div>
                            <div className="bg-white border border-slate-200 rounded-lg p-2.5">
                              <span className="text-[10px] text-slate-500 uppercase block">Compliance / Execution</span>
                              <strong className="text-slate-900">
                                {item.historicalAnalysis.complianceDecision || 'REVIEW'} / {item.historicalAnalysis.paymentExecutionStatus || 'PENDING'}
                              </strong>
                            </div>
                          </div>

                          {item.historicalAnalysis.previousTransactions?.length > 0 && (
                            <div>
                              <div className="text-[10px] font-semibold uppercase tracking-wider text-slate-500 mb-1.5">
                                Eligible Previous Transactions ({item.historicalAnalysis.riskResult})
                              </div>
                              <div className="flex flex-wrap gap-1.5">
                                {item.historicalAnalysis.previousTransactions.map((pt) => (
                                  <span
                                    key={pt.paymentReference}
                                    className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md bg-white border border-slate-200 font-mono text-[11px] text-slate-700"
                                  >
                                    <span>{pt.paymentReference}:</span>
                                    <strong>₹{Number(pt.amount || 0).toLocaleString()}</strong>
                                  </span>
                                ))}
                              </div>
                            </div>
                          )}
                        </div>
                      )}
                    </div>
                  )}

                  {(item.reviewerName || item.reviewerEmail) && (
                    <div className="text-xs text-slate-500 pt-1">
                      Last reviewed by <strong>{item.reviewerName || 'Payment Officer'}</strong>
                      {item.reviewerNotes ? ` — "${item.reviewerNotes}"` : ''}
                    </div>
                  )}
                </div>

                {canDecide && item.status === 'PENDING' && (
                  <div className="flex flex-row lg:flex-col gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => openModal(item, 'APPROVE')}
                      className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold transition"
                    >
                      <Check className="w-3.5 h-3.5" /> Approve
                    </button>
                    <button
                      type="button"
                      onClick={() => openModal(item, 'MODIFY')}
                      className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-lg border border-blue-200 bg-blue-50 hover:bg-blue-100 text-[#16325C] text-xs font-semibold transition"
                    >
                      <Edit3 className="w-3.5 h-3.5" /> Modify
                    </button>
                    <button
                      type="button"
                      onClick={() => openModal(item, 'REJECT')}
                      className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-lg border border-red-200 bg-red-50 hover:bg-red-100 text-red-700 text-xs font-semibold transition"
                    >
                      <X className="w-3.5 h-3.5" /> Reject
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Human-in-the-Loop Decision Modal */}
      {selected && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl max-w-lg w-full p-6 shadow-xl">
            <h3 className="text-lg font-bold text-[#0F172A]">
              Confirm Recommendation Decision: {decision}
            </h3>
            <p className="text-xs text-slate-600 mt-1">
              {selected.recommendationKey} — {selected.title}
            </p>

            <form onSubmit={handleConfirm} className="space-y-4 mt-4">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Reviewer Rationale / Audit Notes
                </label>
                <textarea
                  rows={3}
                  required
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="Document rationale for FinView compliance audit trail..."
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-[#2563EB] focus:outline-none"
                />
              </div>

              {decision === 'MODIFY' && (
                <div className="space-y-3 rounded-xl border border-slate-200 bg-slate-50 p-3.5">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <div>
                      <label className="block text-xs font-semibold text-slate-700 mb-1">
                        Revised Risk Severity
                      </label>
                      <select
                        value={revisedSeverity}
                        onChange={(e) => setRevisedSeverity(e.target.value)}
                        className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-[#B45309] focus:outline-none"
                      >
                        <option value="LOW">LOW</option>
                        <option value="MEDIUM">MEDIUM</option>
                        <option value="HIGH">HIGH</option>
                        <option value="CRITICAL">CRITICAL</option>
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-semibold text-slate-700 mb-1">
                        Revised Review Status
                      </label>
                      <select
                        value={revisedReviewStatus}
                        onChange={(e) => setRevisedReviewStatus(e.target.value)}
                        className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-[#B45309] focus:outline-none"
                      >
                        <option value="APPROVED_WITH_CONDITIONS">Approved with Conditions</option>
                        <option value="UNDER_REVIEW">Under Compliance Review</option>
                        <option value="ESCALATED">Escalated to Senior Officer</option>
                        <option value="CLEARED">Cleared for Settlement</option>
                      </select>
                    </div>
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1">
                      Additional Verification Required
                    </label>
                    <select
                      value={additionalVerification}
                      onChange={(e) => setAdditionalVerification(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-[#B45309] focus:outline-none"
                    >
                      <option value="None">None</option>
                      <option value="Enhanced Correspondent Due Diligence">
                        Enhanced Correspondent Due Diligence
                      </option>
                      <option value="Beneficiary KYC Re-Verification">
                        Beneficiary KYC Re-Verification
                      </option>
                      <option value="Source of Funds Documentation">
                        Source of Funds Documentation
                      </option>
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1">
                      Revised Recommended Action
                    </label>
                    <input
                      type="text"
                      value={revisedAction}
                      onChange={(e) => setRevisedAction(e.target.value)}
                      placeholder="Specify revised compliance or routing action..."
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-[#B45309] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1">
                      Modification Reason
                    </label>
                    <input
                      type="text"
                      value={modificationReason}
                      onChange={(e) => setModificationReason(e.target.value)}
                      placeholder="Explain why parameters or severity were adjusted..."
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-[#B45309] focus:outline-none"
                    />
                  </div>
                </div>
              )}

              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setSelected(null)}
                  className="px-4 py-2 rounded-lg border border-slate-200 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-4 py-2 rounded-lg bg-[#16325C] hover:bg-[#0F2444] text-white text-xs font-semibold"
                >
                  {submitting ? 'Recording Decision...' : `Record ${decision}`}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

