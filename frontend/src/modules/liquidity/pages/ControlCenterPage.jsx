import React, { useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/context/AuthContext';
import TopHeader from '../components/TopHeader';
import KpiCard from '../components/KpiCard';
import DataPanel from '../components/DataPanel';
import InfoTooltip from '../components/InfoTooltip';
import { useTreasury } from '../context/TreasuryContext';
import { formatMoney } from '../utils/formatters';
import { computeDatabaseLiquidityMetrics } from '../utils/liquidityMetrics';
import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  BarElement,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend,
} from 'chart.js';
import { Bar, Line } from 'react-chartjs-2';
import { RefreshCw, AlertTriangle } from 'lucide-react';

ChartJS.register(CategoryScale, LinearScale, BarElement, PointElement, LineElement, Title, Tooltip, Legend);

export default function ControlCenterPage() {
  const navigate = useNavigate();
  const { session } = useAuth();
  const isManager = session?.role === 'MANAGER';
  const { summary, branches, forecast, constraints, decisionHistory, errors, loading, refreshAll } = useTreasury();

  const metrics = useMemo(
    () => computeDatabaseLiquidityMetrics({ summary, branches, constraints }),
    [summary, branches, constraints]
  );

  const apiError = errors?.summary || errors?.branches || errors?.history;
  const safeForecast = Array.isArray(forecast) ? forecast : [];
  const hasForecastInflows = safeForecast.some((f) => f.inflows != null || f.outflows != null);
  const recentDecisions = Array.isArray(decisionHistory) ? decisionHistory.slice(0, 6) : [];

  const renderEmpty = (message) => (
    <div style={{ height: '100%', minHeight: '160px', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', color: '#64748b', fontSize: '12px', textAlign: 'center', padding: '16px' }}>
      <div>{message}</div>
    </div>
  );

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      <TopHeader
        title="Liquidity Overview"
        onRefresh={refreshAll}
        onRunOptimization={isManager ? undefined : () => navigate('/intelligence/liquidity/optimization')}
      />

      {apiError && (
        <div style={{ padding: '10px 14px', background: '#fef2f2', border: '1px solid #fca5a5', borderRadius: '8px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '12px', color: '#991b1b' }}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <AlertTriangle size={14} /> Database / API request failed: {apiError}
          </span>
          <button type="button" className="secondary" onClick={refreshAll} style={{ padding: '4px 10px', fontSize: '11px' }}>
            <RefreshCw size={12} /> Retry
          </button>
        </div>
      )}

      {/* Essential KPI Summary */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px' }}>
        <KpiCard
          label="Total Available Liquidity"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.availableLiquidity) : 'No records'}
          infoTitle="Total Available Liquidity"
          infoText="Sum of BranchDocument.cash across all persisted branches in MongoDB (branches collection) for the active bank."
        />
        <KpiCard
          label="Required Liquidity"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.requiredLiquidity) : 'No records'}
          infoTitle="Required Liquidity"
          infoText="Sum of BranchDocument.minimum across all persisted branches in MongoDB (branches collection)."
        />
        <KpiCard
          label="Liquidity Buffer"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.liquidityBuffer) : 'No records'}
          infoTitle="Liquidity Buffer"
          infoText="Calculated as Total Available Liquidity minus Required Liquidity (sum(cash) - sum(minimum)) in ₹ Crores."
        />
        <KpiCard
          label="Liquidity Utilization"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? `${metrics.utilizationPct.toFixed(1)}%` : 'No records'}
          infoTitle="Liquidity Utilization"
          infoText="Ratio of Required Liquidity to Total Available Liquidity: (Required / Available) × 100."
        />
      </div>

      {/* Main Visualizations */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '16px' }}>
        <DataPanel
          title={
            <span style={{ display: 'inline-flex', alignItems: 'center' }}>
              Branch Liquidity Breakdown
              <InfoTooltip title="Branch Liquidity Breakdown" text="Available cash vs minimum required buffer per persisted BranchDocument record." />
            </span>
          }
        >
          <div style={{ height: '240px' }}>
            {loading && metrics.branchBreakdown.length === 0 ? (
              renderEmpty('Loading branch liquidity records...')
            ) : metrics.branchBreakdown.length > 0 ? (
              <Bar
                data={{
                  labels: metrics.branchBreakdown.map((b) => b.name),
                  datasets: [
                    { label: 'Available (₹ Cr)', data: metrics.branchBreakdown.map((b) => b.cash), backgroundColor: '#0f172a', borderRadius: 4 },
                    { label: 'Required (₹ Cr)', data: metrics.branchBreakdown.map((b) => b.minimum), backgroundColor: '#b45309', borderRadius: 4 },
                  ],
                }}
                options={{ responsive: true, maintainAspectRatio: false }}
              />
            ) : (
              renderEmpty('No liquidity records available in branches collection.')
            )}
          </div>
        </DataPanel>

        <DataPanel
          title={
            <span style={{ display: 'inline-flex', alignItems: 'center' }}>
              Liquidity Trend
              <InfoTooltip title="Liquidity Trend" text="Persisted trajectory from /api/forecast. Empty when no forecast schedule is stored." />
            </span>
          }
        >
          <div style={{ height: '240px' }}>
            {safeForecast.length > 0 ? (
              <Line
                data={{
                  labels: safeForecast.map((f) => f.day),
                  datasets: [
                    { label: 'Projected (₹ Cr)', data: safeForecast.map((f) => f.projected), borderColor: '#0f172a', tension: 0.25 },
                    { label: 'Minimum (₹ Cr)', data: safeForecast.map((f) => f.minimum), borderColor: '#b45309', borderDash: [5, 5] },
                  ],
                }}
                options={{ responsive: true, maintainAspectRatio: false }}
              />
            ) : (
              renderEmpty('No persisted liquidity trend records available.')
            )}
          </div>
        </DataPanel>

        <DataPanel
          title={
            <span style={{ display: 'inline-flex', alignItems: 'center' }}>
              Cash Inflow vs Outflow
              <InfoTooltip title="Cash Inflow vs Outflow" text="Derived from persisted cashflow records when available in MongoDB." />
            </span>
          }
        >
          <div style={{ height: '240px' }}>
            {hasForecastInflows ? (
              <Bar
                data={{
                  labels: safeForecast.map((f) => f.day),
                  datasets: [
                    { label: 'Inflows (₹ Cr)', data: safeForecast.map((f) => f.inflows), backgroundColor: '#0f172a', borderRadius: 4 },
                    { label: 'Outflows (₹ Cr)', data: safeForecast.map((f) => f.outflows), backgroundColor: '#b45309', borderRadius: 4 },
                  ],
                }}
                options={{ responsive: true, maintainAspectRatio: false }}
              />
            ) : (
              renderEmpty('No persisted cashflow inflow/outflow records available.')
            )}
          </div>
        </DataPanel>
      </div>

      {/* Recent Optimization Runs & Decisions */}
      <DataPanel
        title={
          <span style={{ display: 'inline-flex', alignItems: 'center' }}>
            Recent Optimization Runs & Decisions
            <InfoTooltip title="Recent Decisions" text="Latest persisted runs from the MongoDB decisions collection (/api/history)." />
          </span>
        }
      >
        {recentDecisions.length > 0 ? (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid #cbd5e1', textAlign: 'left', color: '#64748b' }}>
                  <th style={{ padding: '7px 8px' }}>Decision ID</th>
                  <th style={{ padding: '7px 8px' }}>Date</th>
                  <th style={{ padding: '7px 8px' }}>Type</th>
                  <th style={{ padding: '7px 8px' }}>Solver</th>
                  <th style={{ padding: '7px 8px' }}>Status</th>
                  <th style={{ padding: '7px 8px', textAlign: 'right' }}>Objective</th>
                </tr>
              </thead>
              <tbody>
                {recentDecisions.map((d, idx) => (
                  <tr key={d.id || idx} style={{ borderBottom: '1px solid #f1f5f9' }}>
                    <td style={{ padding: '7px 8px', fontFamily: 'monospace', fontSize: '11px' }}>{d.id || '—'}</td>
                    <td style={{ padding: '7px 8px' }}>{d.timestamp}</td>
                    <td style={{ padding: '7px 8px' }}>{d.decisionType || 'REBALANCING'}</td>
                    <td style={{ padding: '7px 8px', color: '#475569' }}>{d.solverUsed || d.mode}</td>
                    <td style={{ padding: '7px 8px' }}>
                      <span className="pill safe" style={{ fontSize: '10px' }}>{d.status || 'COMPLETED'}</span>
                    </td>
                    <td style={{ padding: '7px 8px', textAlign: 'right', fontWeight: 700 }}>
                      {d.objectiveValue != null
                        ? Number(d.objectiveValue).toLocaleString('en-IN', { maximumFractionDigits: 2 })
                        : formatMoney(d.totalTransferCost || 0)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          renderEmpty('No persisted optimization runs or decisions recorded yet.')
        )}
      </DataPanel>
    </div>
  );
}
