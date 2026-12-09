import React, { useMemo, useState } from 'react';
import TopHeader from '../components/TopHeader';
import KpiCard from '../components/KpiCard';
import DataPanel from '../components/DataPanel';
import DataTable from '../components/common/DataTable';
import BranchModal from '../components/common/BranchModal';
import InfoTooltip from '../components/InfoTooltip';
import { useTreasury } from '../context/TreasuryContext';
import { formatMoney } from '../utils/formatters';
import { computeDatabaseLiquidityMetrics } from '../utils/liquidityMetrics';
import { Plus, Edit2, Trash2, AlertTriangle, CheckCircle2, RefreshCw } from 'lucide-react';

export default function MonitorPage() {
  const { summary, branches, constraints, errors, loading, addBranch, editBranch, removeBranch, refreshAll } = useTreasury();
  const [showModal, setShowModal] = useState(false);
  const [selectedBranch, setSelectedBranch] = useState(null);

  const metrics = useMemo(
    () => computeDatabaseLiquidityMetrics({ summary, branches, constraints }),
    [summary, branches, constraints]
  );

  const handleAdd = () => {
    setSelectedBranch(null);
    setShowModal(true);
  };

  const handleEdit = (branch) => {
    setSelectedBranch(branch);
    setShowModal(true);
  };

  const handleDelete = async (id, name) => {
    if (!window.confirm(`Delete branch "${name}"?`)) return;
    try {
      await removeBranch(id);
    } catch (err) {
      alert(err.response?.data?.error || 'Failed to delete branch');
    }
  };

  const handleSave = async (formData) => {
    try {
      if (formData.id) {
        await editBranch(formData.id, formData);
      } else {
        await addBranch(formData);
      }
      setShowModal(false);
    } catch (err) {
      alert(err.response?.data?.error || 'Failed to save branch');
    }
  };

  const columns = [
    {
      key: 'name',
      title: 'Branch / Reserve',
      sortable: true,
      render: (row) => <b>{row.name}</b>,
    },
    {
      key: 'cash',
      title: 'Available Amount',
      sortable: true,
      align: 'right',
      render: (row) => formatMoney(row.cash),
    },
    {
      key: 'minimum',
      title: 'Required Amount',
      sortable: true,
      align: 'right',
      render: (row) => formatMoney(row.minimum),
    },
    {
      key: 'contributionPct',
      title: 'Contribution',
      sortable: true,
      align: 'right',
      render: (row) => `${row.contributionPct.toFixed(1)}%`,
    },
    {
      key: 'status',
      title: 'Threshold Status',
      sortable: true,
      align: 'center',
      render: (row) => {
        const cls = row.status === 'Healthy' ? 'safe' : row.status === 'Watch' ? 'warn' : 'deficit';
        return <span className={`pill ${cls}`}>{row.status.toUpperCase()}</span>;
      },
    },
    {
      key: 'actions',
      title: 'Actions',
      sortable: false,
      align: 'center',
      render: (row) => (
        <div style={{ display: 'flex', gap: '6px', justifyContent: 'center' }}>
          <button type="button" className="secondary" onClick={() => handleEdit(row)} style={{ padding: '4px 8px' }}>
            <Edit2 size={12} />
          </button>
          <button type="button" className="danger" onClick={() => handleDelete(row.id || row._id, row.name)} style={{ padding: '4px 8px' }}>
            <Trash2 size={12} />
          </button>
        </div>
      ),
    },
  ];

  const apiError = errors?.branches || errors?.summary;

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      <TopHeader title="Liquidity Monitor" onRefresh={refreshAll} />

      {apiError && (
        <div style={{ padding: '10px 14px', background: '#fef2f2', border: '1px solid #fca5a5', borderRadius: '8px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '12px', color: '#991b1b' }}>
          <span>API request failed: {apiError}</span>
          <button type="button" className="secondary" onClick={refreshAll} style={{ padding: '4px 10px', fontSize: '11px' }}>
            <RefreshCw size={12} /> Retry
          </button>
        </div>
      )}

      {/* Key Metrics */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(190px, 1fr))', gap: '12px' }}>
        <KpiCard
          label="Available Liquidity"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.availableLiquidity) : 'No records'}
          infoTitle="Available Liquidity"
          infoText="Sum of persisted BranchDocument.cash balances across MongoDB branches collection."
        />
        <KpiCard
          label="Required Liquidity"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.requiredLiquidity) : 'No records'}
          infoTitle="Required Liquidity"
          infoText="Sum of persisted BranchDocument.minimum liquidity thresholds across MongoDB branches collection."
        />
        <KpiCard
          label="Liquidity Buffer"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? formatMoney(metrics.liquidityBuffer) : 'No records'}
          infoTitle="Liquidity Buffer"
          infoText="Available Liquidity minus Required Liquidity in ₹ Crores."
        />
        <KpiCard
          label="Utilization %"
          value={loading && !metrics.hasRecords ? 'Loading...' : metrics.hasRecords ? `${metrics.utilizationPct.toFixed(1)}%` : 'No records'}
          infoTitle="Utilization %"
          infoText="(Required Liquidity / Available Liquidity) × 100."
        />
      </div>

      {/* Monitoring Threshold Status & Alerts */}
      <DataPanel
        title={
          <span style={{ display: 'inline-flex', alignItems: 'center' }}>
            Threshold Status & Alerts
            <InfoTooltip
              title="Threshold Rules"
              text="Critical when branch cash < minimum; Watch when cash < 1.15 × minimum; Healthy otherwise."
            />
          </span>
        }
      >
        {!metrics.hasRecords ? (
          <div style={{ fontSize: '12px', color: '#64748b' }}>No liquidity records available to evaluate thresholds.</div>
        ) : metrics.alerts.length === 0 ? (
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: '#065f46', fontSize: '12px', fontWeight: 600 }}>
            <CheckCircle2 size={14} /> All {metrics.branchBreakdown.length} persisted branches satisfy configured minimum thresholds.
          </div>
        ) : (
          <div style={{ display: 'grid', gap: '8px' }}>
            {metrics.alerts.map((al, i) => (
              <div
                key={i}
                style={{
                  padding: '8px 10px',
                  borderRadius: '6px',
                  fontSize: '12px',
                  background: al.severity === 'Critical' ? '#fef2f2' : '#fffbeb',
                  border: `1px solid ${al.severity === 'Critical' ? '#fca5a5' : '#fcd34d'}`,
                  color: al.severity === 'Critical' ? '#991b1b' : '#92400e',
                  display: 'flex',
                  alignItems: 'center',
                  gap: '8px',
                }}
              >
                <AlertTriangle size={14} />
                <span>
                  <b>[{al.severity}] {al.title}:</b> {al.detail}
                </span>
              </div>
            ))}
          </div>
        )}
      </DataPanel>

      <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
        <button type="button" onClick={handleAdd} style={{ padding: '7px 12px', fontSize: '12px' }}>
          <Plus size={14} /> Add Branch Reserve
        </button>
      </div>

      {showModal && (
        <BranchModal branch={selectedBranch} onSave={handleSave} onCancel={() => setShowModal(false)} />
      )}

      <DataTable
        columns={columns}
        data={metrics.branchBreakdown}
        defaultPageSize={10}
        searchPlaceholder="Search branch..."
        emptyMessage={apiError ? 'Unable to load branch records.' : 'No liquidity records available.'}
      />
    </div>
  );
}
