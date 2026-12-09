import React, { useMemo, useState } from 'react';
import {
  Plus,
  Trash2,
  Copy,
  ArrowUp,
  ArrowDown,
  Search,
  ChevronDown,
  ChevronRight,
  AlertCircle,
  CheckCircle2,
} from 'lucide-react';

export default function ConstraintDataGrid({
  constraints = [],
  variables = [],
  onUpdateConstraint,
  onUpdateCoefficient,
  onAddConstraint,
  onDuplicateConstraint,
  onMoveConstraint,
  onDeleteConstraint,
}) {
  const [search, setSearch] = useState('');
  const [pageSize, setPageSize] = useState(15);
  const [page, setPage] = useState(1);
  const [expandedIndex, setExpandedIndex] = useState(null);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return constraints
      .map((c, idx) => ({
        ...c,
        _index: idx,
        _name: c.name || `Constraint_${idx + 1}`,
        _desc: c.description || '',
      }))
      .filter((c) => {
        if (!q) return true;
        return (
          c._name.toLowerCase().includes(q) ||
          c._desc.toLowerCase().includes(q) ||
          `c${c._index + 1}`.includes(q)
        );
      });
  }, [constraints, search]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const startIdx = (safePage - 1) * pageSize;
  const pageRows = filtered.slice(startIdx, startIdx + pageSize);

  const formatCoefSummary = (c) => {
    const coefs = c.coefficients || [];
    const active = [];
    for (let j = 0; j < variables.length; j++) {
      const val = Number(coefs[j] ?? 0);
      if (val !== 0) {
        const vName = variables[j]?.name || `X${j + 1}`;
        active.push(`${val === 1 ? '' : val === -1 ? '-' : `${val}·`}${vName}`);
      }
    }
    if (active.length === 0) return '0 (all zero)';
    const preview = active.slice(0, 4).join(' + ').replace(/\+ -/g, '- ');
    return active.length > 4 ? `${preview} + … (${active.length} active)` : preview;
  };

  const isRowValid = (c) => {
    if (c.rhs === '' || c.rhs === null || c.rhs === undefined || !Number.isFinite(Number(c.rhs))) {
      return false;
    }
    const coefs = c.coefficients || [];
    for (let j = 0; j < variables.length; j++) {
      const val = coefs[j];
      if (val === '' || val === null || val === undefined || !Number.isFinite(Number(val))) {
        return false;
      }
    }
    return true;
  };

  return (
    <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', overflow: 'hidden' }}>
      {/* Grid Toolbar */}
      <div
        style={{
          padding: '10px 14px',
          background: '#f8fafc',
          borderBottom: '1px solid #e2e8f0',
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '10px',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <b style={{ fontSize: '13px', color: '#0f172a' }}>
            Constraint Matrix ({constraints.length} total)
          </b>
          <div style={{ position: 'relative', display: 'inline-flex', alignItems: 'center' }}>
            <Search size={13} color="#64748b" style={{ position: 'absolute', left: '8px' }} />
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(1);
              }}
              placeholder="Search constraint name or ID..."
              style={{
                padding: '4px 8px 4px 26px',
                fontSize: '12px',
                border: '1px solid #cbd5e1',
                borderRadius: '5px',
                width: '210px',
              }}
            />
          </div>
          <label style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', margin: 0, fontSize: '12px', color: '#475569' }}>
            Rows:
            <select
              value={pageSize}
              onChange={(e) => {
                setPageSize(Number(e.target.value));
                setPage(1);
              }}
              style={{ padding: '4px 6px', fontSize: '12px', border: '1px solid #cbd5e1', borderRadius: '5px', width: 'auto' }}
            >
              <option value={10}>10</option>
              <option value={15}>15</option>
              <option value={25}>25</option>
              <option value={50}>50</option>
            </select>
          </label>
        </div>

        <button
          type="button"
          className="secondary"
          onClick={onAddConstraint}
          style={{ padding: '5px 10px', fontSize: '12px' }}
        >
          <Plus size={13} />
          <span>Add Constraint</span>
        </button>
      </div>

      {/* Bounded Scrollable Data Grid Container (no page-level overflow) */}
      <div style={{ maxHeight: '460px', overflow: 'auto', width: '100%' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', minWidth: '880px', fontSize: '12px' }}>
          <thead>
            <tr style={{ background: '#f1f5f9', borderBottom: '1px solid #cbd5e1' }}>
              <th style={{ position: 'sticky', top: 0, left: 0, zIndex: 3, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', borderRight: '1px solid #e2e8f0', minWidth: '170px' }}>
                Constraint
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', minWidth: '170px' }}>
                Description
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', minWidth: '240px' }}>
                Coefficients (Click to Edit)
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center', fontSize: '11px', color: '#475569', width: '85px' }}>
                Operator
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', fontSize: '11px', color: '#475569', width: '105px' }}>
                RHS
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center', fontSize: '11px', color: '#475569', width: '80px' }}>
                Status
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center', fontSize: '11px', color: '#475569', width: '125px' }}>
                Actions
              </th>
            </tr>
          </thead>
          <tbody>
            {pageRows.map((c) => {
              const i = c._index;
              const valid = isRowValid(c);
              const isExpanded = expandedIndex === i;

              return (
                <React.Fragment key={i}>
                  <tr style={{ borderBottom: '1px solid #f1f5f9', background: valid ? '#ffffff' : '#fef2f2' }}>
                    <td
                      style={{
                        position: 'sticky',
                        left: 0,
                        zIndex: 1,
                        background: valid ? '#ffffff' : '#fef2f2',
                        padding: '6px 10px',
                        borderRight: '1px solid #e2e8f0',
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <span style={{ fontSize: '10px', fontWeight: 700, color: '#64748b', minWidth: '26px' }}>
                          C{i + 1}
                        </span>
                        <input
                          type="text"
                          value={c.name || `Constraint_${i + 1}`}
                          onChange={(e) => onUpdateConstraint(i, 'name', e.target.value)}
                          style={{
                            width: '100%',
                            padding: '4px 6px',
                            fontSize: '12px',
                            fontWeight: 600,
                            border: '1px solid #cbd5e1',
                            borderRadius: '4px',
                          }}
                        />
                      </div>
                    </td>
                    <td style={{ padding: '6px 10px' }}>
                      <input
                        type="text"
                        value={c.description || ''}
                        placeholder="Optional description..."
                        onChange={(e) => onUpdateConstraint(i, 'description', e.target.value)}
                        style={{
                          width: '100%',
                          padding: '4px 6px',
                          fontSize: '12px',
                          border: '1px solid #e2e8f0',
                          borderRadius: '4px',
                          color: '#475569',
                        }}
                      />
                    </td>
                    <td style={{ padding: '6px 10px' }}>
                      <button
                        type="button"
                        onClick={() => setExpandedIndex(isExpanded ? null : i)}
                        style={{
                          width: '100%',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          gap: '6px',
                          padding: '4px 8px',
                          fontSize: '11px',
                          fontWeight: 600,
                          background: isExpanded ? '#0f172a' : '#f8fafc',
                          color: isExpanded ? '#ffffff' : '#1e293b',
                          border: '1px solid #cbd5e1',
                          borderRadius: '4px',
                          cursor: 'pointer',
                          textAlign: 'left',
                        }}
                      >
                        <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                          {formatCoefSummary(c)}
                        </span>
                        {isExpanded ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                      </button>
                    </td>
                    <td style={{ padding: '6px 10px', textAlign: 'center' }}>
                      <select
                        value={c.operator || '<='}
                        onChange={(e) => onUpdateConstraint(i, 'operator', e.target.value)}
                        style={{
                          padding: '4px 6px',
                          fontSize: '12px',
                          fontWeight: 700,
                          border: '1px solid #cbd5e1',
                          borderRadius: '4px',
                          textAlign: 'center',
                          width: '66px',
                        }}
                      >
                        <option value="<=">&le;</option>
                        <option value=">=">&ge;</option>
                        <option value="=">=</option>
                      </select>
                    </td>
                    <td style={{ padding: '6px 10px' }}>
                      <input
                        type="number"
                        step="1"
                        value={c.rhs ?? 0}
                        onChange={(e) => onUpdateConstraint(i, 'rhs', e.target.value)}
                        style={{
                          width: '100%',
                          padding: '4px 6px',
                          fontSize: '12px',
                          fontWeight: 700,
                          textAlign: 'right',
                          border: '1px solid #cbd5e1',
                          borderRadius: '4px',
                          color: '#0f172a',
                        }}
                      />
                    </td>
                    <td style={{ padding: '6px 10px', textAlign: 'center' }}>
                      {valid ? (
                        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '3px', color: '#047857', fontSize: '11px', fontWeight: 700 }}>
                          <CheckCircle2 size={12} /> OK
                        </span>
                      ) : (
                        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '3px', color: '#b91c1c', fontSize: '11px', fontWeight: 700 }}>
                          <AlertCircle size={12} /> Invalid
                        </span>
                      )}
                    </td>
                    <td style={{ padding: '6px 10px', textAlign: 'center' }}>
                      <div style={{ display: 'inline-flex', gap: '4px' }}>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => onMoveConstraint(i, -1)}
                          disabled={i === 0}
                          title="Move Up"
                          style={{ padding: '4px 5px', opacity: i === 0 ? 0.35 : 1 }}
                        >
                          <ArrowUp size={11} />
                        </button>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => onMoveConstraint(i, 1)}
                          disabled={i === constraints.length - 1}
                          title="Move Down"
                          style={{ padding: '4px 5px', opacity: i === constraints.length - 1 ? 0.35 : 1 }}
                        >
                          <ArrowDown size={11} />
                        </button>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => onDuplicateConstraint(i)}
                          title="Duplicate Constraint"
                          style={{ padding: '4px 5px' }}
                        >
                          <Copy size={11} />
                        </button>
                        <button
                          type="button"
                          className="danger"
                          onClick={() => onDeleteConstraint(i)}
                          disabled={constraints.length <= 1}
                          title="Delete Constraint"
                          style={{ padding: '4px 5px', opacity: constraints.length <= 1 ? 0.35 : 1 }}
                        >
                          <Trash2 size={11} />
                        </button>
                      </div>
                    </td>
                  </tr>

                  {isExpanded && (
                    <tr style={{ background: '#f8fafc', borderBottom: '1px solid #cbd5e1' }}>
                      <td colSpan={7} style={{ padding: '10px 14px' }}>
                        <div style={{ fontSize: '11px', fontWeight: 700, color: '#334155', marginBottom: '8px' }}>
                          Coefficient Matrix Editor — {c.name || `Constraint_${i + 1}`}
                        </div>
                        <div
                          style={{
                            display: 'grid',
                            gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))',
                            gap: '8px',
                            maxHeight: '210px',
                            overflowY: 'auto',
                          }}
                        >
                          {variables.map((v, vIdx) => (
                            <div
                              key={vIdx}
                              style={{
                                background: '#ffffff',
                                border: '1px solid #e2e8f0',
                                borderRadius: '5px',
                                padding: '6px 8px',
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'space-between',
                                gap: '6px',
                              }}
                            >
                              <span
                                style={{
                                  fontSize: '11px',
                                  fontWeight: 600,
                                  color: '#0f172a',
                                  overflow: 'hidden',
                                  textOverflow: 'ellipsis',
                                  whiteSpace: 'nowrap',
                                }}
                                title={v.name || `X${vIdx + 1}`}
                              >
                                {v.name || `X${vIdx + 1}`}
                              </span>
                              <input
                                type="number"
                                step="0.1"
                                value={c.coefficients?.[vIdx] ?? 0}
                                onChange={(e) => onUpdateCoefficient(i, vIdx, e.target.value)}
                                style={{
                                  width: '68px',
                                  padding: '3px 5px',
                                  fontSize: '12px',
                                  textAlign: 'right',
                                  border: '1px solid #cbd5e1',
                                  borderRadius: '4px',
                                  fontWeight: 600,
                                }}
                              />
                            </div>
                          ))}
                        </div>
                      </td>
                    </tr>
                  )}
                </React.Fragment>
              );
            })}

            {pageRows.length === 0 && (
              <tr>
                <td colSpan={7} style={{ padding: '20px', textAlign: 'center', color: '#64748b' }}>
                  No constraints match "{search}".
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination Footer */}
      <div
        style={{
          padding: '8px 14px',
          background: '#f8fafc',
          borderTop: '1px solid #e2e8f0',
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '8px',
          fontSize: '12px',
          color: '#475569',
        }}
      >
        <span>
          Showing {filtered.length === 0 ? 0 : startIdx + 1}–{Math.min(startIdx + pageSize, filtered.length)} of {filtered.length} constraints
        </span>
        <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
          <button
            type="button"
            className="secondary"
            disabled={safePage <= 1}
            onClick={() => setPage((p) => Math.max(1, p - 1))}
            style={{ padding: '3px 9px', fontSize: '11px', opacity: safePage <= 1 ? 0.45 : 1 }}
          >
            Prev
          </button>
          <span style={{ fontWeight: 600 }}>
            Page {safePage} / {totalPages}
          </span>
          <button
            type="button"
            className="secondary"
            disabled={safePage >= totalPages}
            onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
            style={{ padding: '3px 9px', fontSize: '11px', opacity: safePage >= totalPages ? 0.45 : 1 }}
          >
            Next
          </button>
        </div>
      </div>
    </div>
  );
}
