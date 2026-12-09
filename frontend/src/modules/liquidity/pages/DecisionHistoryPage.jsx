import React, { useMemo, useState } from 'react';
import TopHeader from '../components/TopHeader';
import DataTable from '../components/common/DataTable';
import { useTreasury } from '../context/TreasuryContext';
import { formatMoney } from '../utils/formatters';
import { Eye, X, RefreshCw, AlertTriangle } from 'lucide-react';

export default function DecisionHistoryPage() {
  const { decisionHistory, errors, loading, refreshAll } = useTreasury();
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [selectedRow, setSelectedRow] = useState(null);

  const isApiError = Boolean(errors?.history);

  const records = useMemo(() => {
    if (isApiError || !Array.isArray(decisionHistory)) return [];
    return decisionHistory.map((d, idx) => ({
      ...d,
      id: d.id || `DEC-${idx + 1}`,
      decisionType: d.decisionType || 'SCENARIO_REBALANCING',
      solverUsed: d.solverUsed || d.mode || 'UNKNOWN',
      status: d.status || 'COMPLETED',
    }));
  }, [decisionHistory, isApiError]);

  const filteredRecords = useMemo(() => {
    return records.filter((r) => {
      if (statusFilter !== 'ALL' && String(r.status).toUpperCase() !== statusFilter) return false;
      if (typeFilter !== 'ALL' && r.decisionType !== typeFilter) return false;
      return true;
    });
  }, [records, statusFilter, typeFilter]);

  const columns = [
    { key: 'id', title: 'Decision ID', sortable: true, render: (row) => <span style={{ fontFamily: 'monospace', fontSize: '11px' }}>{row.id}</span> },
    { key: 'timestamp', title: 'Date', sortable: true, render: (row) => <b>{row.timestamp}</b> },
    { key: 'decisionType', title: 'Decision Type', sortable: true, render: (row) => <span className="pill info" style={{ fontSize: '10px' }}>{row.decisionType}</span> },
    { key: 'solverUsed', title: 'Solver', sortable: true, render: (row) => <span className="muted">{row.solverUsed}</span> },
    {
      key: 'status',
      title: 'Status',
      sortable: true,
      align: 'center',
      render: (row) => {
        const st = String(row.status || '').toUpperCase();
        const cls = st === 'OPTIMAL' || st === 'COMPLETED' || st === 'FEASIBLE' ? 'safe' : st === 'INFEASIBLE' || st === 'UNBOUNDED' || st === 'ERROR' ? 'deficit' : 'warn';
        return <span className={`pill ${cls}`} style={{ fontSize: '10px' }}>{st}</span>;
      },
    },
    {
      key: 'objectiveValue',
      title: 'Objective Value',
      sortable: true,
      align: 'right',
      render: (row) => (
        <b>
          {row.objectiveValue != null
            ? Number(row.objectiveValue).toLocaleString('en-IN', { maximumFractionDigits: 2 })
            : formatMoney(row.totalTransferCost || 0)}
        </b>
      ),
    },
    {
      key: 'actions',
      title: 'Action',
      sortable: false,
      align: 'center',
      render: (row) => (
        <button type="button" className="secondary" onClick={() => setSelectedRow(row)} style={{ padding: '4px 8px', fontSize: '11px' }}>
          <Eye size={12} /> View
        </button>
      ),
    },
  ];

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      <TopHeader title="Decision History" onRefresh={refreshAll} />

      {isApiError && (
        <div style={{ padding: '10px 14px', background: '#fef2f2', border: '1px solid #fca5a5', borderRadius: '8px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '12px', color: '#991b1b' }}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <AlertTriangle size={14} /> Failed to load persisted decisions: {errors.history}
          </span>
          <button type="button" className="secondary" onClick={refreshAll} style={{ padding: '4px 10px', fontSize: '11px' }}>
            <RefreshCw size={12} /> Retry
          </button>
        </div>
      )}

      <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', flexWrap: 'wrap' }}>
        <select
          value={typeFilter}
          onChange={(e) => setTypeFilter(e.target.value)}
          style={{ padding: '5px 8px', fontSize: '12px', border: '1px solid #cbd5e1', borderRadius: '5px', width: 'auto' }}
        >
          <option value="ALL">All Types</option>
          <option value="SIMPLEX_LP">SIMPLEX_LP</option>
          <option value="HIGHS_LP">HIGHS_LP</option>
          <option value="SCENARIO_REBALANCING">SCENARIO_REBALANCING</option>
        </select>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          style={{ padding: '5px 8px', fontSize: '12px', border: '1px solid #cbd5e1', borderRadius: '5px', width: 'auto' }}
        >
          <option value="ALL">All Statuses</option>
          <option value="OPTIMAL">OPTIMAL</option>
          <option value="COMPLETED">COMPLETED</option>
          <option value="INFEASIBLE">INFEASIBLE</option>
          <option value="UNBOUNDED">UNBOUNDED</option>
          <option value="ERROR">ERROR</option>
        </select>
      </div>

      <DataTable
        columns={columns}
        data={filteredRecords}
        defaultPageSize={10}
        searchPlaceholder="Search persisted decisions..."
        emptyMessage={
          loading
            ? 'Loading persisted decisions...'
            : isApiError
              ? 'Decision history unavailable due to API error.'
              : 'No persisted optimization or decision records found in the database.'
        }
      />

      {selectedRow && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(15, 23, 42, 0.45)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 50,
            padding: '16px',
          }}
          onClick={() => setSelectedRow(null)}
        >
          <div
            style={{
              background: '#ffffff',
              borderRadius: '10px',
              maxWidth: '520px',
              width: '100%',
              padding: '20px',
              display: 'grid',
              gap: '10px',
            }}
            onClick={(e) => e.stopPropagation()}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: '1px solid #e2e8f0', paddingBottom: '8px' }}>
              <b style={{ fontSize: '14px', color: '#0f172a' }}>Decision Detail — {selectedRow.id}</b>
              <button type="button" className="secondary" onClick={() => setSelectedRow(null)} style={{ padding: '4px 8px' }}>
                <X size={14} />
              </button>
            </div>
            <div style={{ display: 'grid', gap: '6px', fontSize: '12px' }}>
              <div><b>Date:</b> {selectedRow.timestamp}</div>
              <div><b>Type:</b> {selectedRow.decisionType}</div>
              <div><b>Model / Context:</b> {selectedRow.modelName || selectedRow.scenarioDescription || '—'}</div>
              <div><b>Solver:</b> {selectedRow.solverUsed}</div>
              <div><b>Status:</b> {selectedRow.status}</div>
              <div><b>Objective / Cost:</b> {selectedRow.objectiveValue != null ? selectedRow.objectiveValue : formatMoney(selectedRow.totalTransferCost || 0)}</div>
              <div><b>Summary:</b> {selectedRow.summary || selectedRow.scenarioDescription || '—'}</div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
