import React, { useMemo, useState } from 'react';
import { CheckCircle2, AlertTriangle, ArrowUpDown } from 'lucide-react';
import { inferVariableCategory } from '../../data/bankingTestCases';
import InfoTooltip from '../InfoTooltip';

const TOLERANCE = 1e-5;

export default function OptimizationResultSummary({
  result,
  model,
  solverEngine, // 'simplex' | 'highs'
}) {
  const [allocSortKey, setAllocSortKey] = useState('optimalValue');
  const [allocSortDir, setAllocSortDir] = useState('desc');

  if (!result) return null;

  const status = String(result.status || 'UNKNOWN').toUpperCase();
  const isOptimalLike = ['OPTIMAL', 'FEASIBLE', 'APPROXIMATE'].includes(status);

  const variables = model?.variables || [];
  const constraints = model?.constraints || [];

  // Normalize allocations map across Simplex (variableAllocations) and HiGHS (variables / allocations)
  const allocMap = result.variableAllocations || result.variables || result.allocations || {};

  const allocationRows = useMemo(() => {
    const raw = variables.map((v, idx) => {
      const val = Number(allocMap[v.name] ?? 0);
      const coef = Number(v.objectiveCoefficient ?? 0);
      const contrib = val * coef;
      return {
        name: v.name || `X${idx + 1}`,
        category: v.category || inferVariableCategory(v.name),
        optimalValue: val,
        objectiveContribution: contrib,
        minValue: Number(v.minValue ?? 0),
        maxValue: v.maxValue !== null && v.maxValue !== undefined && v.maxValue !== '' ? Number(v.maxValue) : null,
      };
    });
    const totalAlloc = raw.reduce((s, r) => s + Math.max(0, r.optimalValue), 0);
    return raw.map((r) => ({
      ...r,
      pctOfTotal: totalAlloc > 0 ? (Math.max(0, r.optimalValue) / totalAlloc) * 100 : 0,
    }));
  }, [variables, allocMap]);

  const sortedAllocRows = useMemo(() => {
    const copy = [...allocationRows];
    copy.sort((a, b) => {
      const av = a[allocSortKey];
      const bv = b[allocSortKey];
      if (typeof av === 'string') {
        return allocSortDir === 'asc' ? av.localeCompare(bv) : bv.localeCompare(av);
      }
      return allocSortDir === 'asc' ? Number(av) - Number(bv) : Number(bv) - Number(av);
    });
    return copy;
  }, [allocationRows, allocSortKey, allocSortDir]);

  const totalAllocated = allocationRows.reduce((s, r) => s + r.optimalValue, 0);

  // Constraint analysis computed directly from actual solution values & model constraints
  const constraintRows = useMemo(() => {
    return constraints.map((c, idx) => {
      const coefs = c.coefficients || [];
      let lhs = 0;
      for (let j = 0; j < variables.length; j++) {
        const val = Number(allocMap[variables[j].name] ?? 0);
        lhs += Number(coefs[j] ?? 0) * val;
      }
      const op = String(c.operator || '<=').trim();
      const rhs = Number(c.rhs ?? 0);
      let slackOrSurplus = 0;
      let feasible = true;

      if (op === '<=') {
        slackOrSurplus = rhs - lhs;
        feasible = lhs <= rhs + TOLERANCE;
      } else if (op === '>=') {
        slackOrSurplus = lhs - rhs;
        feasible = lhs + TOLERANCE >= rhs;
      } else {
        slackOrSurplus = lhs - rhs;
        feasible = Math.abs(slackOrSurplus) <= TOLERANCE;
      }

      const binding = Math.abs(slackOrSurplus) <= TOLERANCE;

      return {
        id: c.name || `Constraint_${idx + 1}`,
        lhs,
        operator: op,
        rhs,
        slackOrSurplus,
        binding,
        feasible,
      };
    });
  }, [constraints, variables, allocMap]);

  const toggleSort = (key) => {
    if (allocSortKey === key) {
      setAllocSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setAllocSortKey(key);
      setAllocSortDir('desc');
    }
  };

  const solverUsed =
    result.solver_used ||
    result.solverUsed ||
    result.solverLabel ||
    (solverEngine === 'highs' ? 'HiGHS / ojAlgo LP' : 'ojAlgo LP Engine');

  const execTime = result.solve_time_ms ?? result.executionTimeMs ?? null;
  const iterCount =
    typeof result.totalIterations === 'number' && result.totalIterations > 0
      ? result.totalIterations
      : null;

  const statusBadgeStyle = isOptimalLike
    ? { background: '#ecfdf5', color: '#065f46', border: '1px solid #a7f3d0' }
    : { background: '#fef2f2', color: '#991b1b', border: '1px solid #fca5a5' };

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      {/* Compact KPI Summary Strip */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
          gap: '12px',
        }}
      >
        <div className="card">
          <div className="card-label">Solver Status</div>
          <div style={{ marginTop: '6px' }}>
            <span style={{ ...statusBadgeStyle, padding: '3px 10px', borderRadius: '999px', fontSize: '12px', fontWeight: 700 }}>
              {status}
            </span>
          </div>
        </div>
        <div className="card">
          <div className="card-label">Objective Value (Z)</div>
          <div className="card-value" style={{ fontSize: '20px', color: isOptimalLike ? '#0f172a' : '#64748b' }}>
            {isOptimalLike && Number.isFinite(Number(result.objectiveValue ?? result.objective_value))
              ? Number(result.objectiveValue ?? result.objective_value).toLocaleString('en-IN', { maximumFractionDigits: 4 })
              : '—'}
          </div>
        </div>
        <div className="card">
          <div className="card-label">Total Allocated</div>
          <div className="card-value" style={{ fontSize: '20px', color: '#b45309' }}>
            {isOptimalLike
              ? totalAllocated.toLocaleString('en-IN', { maximumFractionDigits: 2 })
              : '—'}
          </div>
        </div>
        <div className="card">
          <div className="card-label">Variables / Constraints</div>
          <div className="card-value" style={{ fontSize: '20px' }}>
            {variables.length} / {constraints.length}
          </div>
        </div>
        {execTime !== null && (
          <div className="card">
            <div className="card-label">Execution Time</div>
            <div className="card-value" style={{ fontSize: '20px' }}>
              {execTime} ms
            </div>
          </div>
        )}
      </div>

      {/* Allocation & Constraint Tables (Only on Valid Solutions) */}
      {isOptimalLike ? (
        <div style={{ display: 'grid', gap: '16px' }}>
          {/* Allocation Results */}
          <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', overflow: 'hidden' }}>
            <div style={{ padding: '10px 14px', background: '#f8fafc', borderBottom: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <b style={{ fontSize: '13px', color: '#0f172a' }}>Allocation Results ({sortedAllocRows.length} Variables)</b>
              <span style={{ fontSize: '11px', color: '#64748b' }}>Click column headers to sort</span>
            </div>
            <div style={{ maxHeight: '320px', overflow: 'auto', width: '100%' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', minWidth: '680px', fontSize: '12px' }}>
                <thead>
                  <tr style={{ background: '#f1f5f9', borderBottom: '1px solid #cbd5e1' }}>
                    <th onClick={() => toggleSort('name')} style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', cursor: 'pointer' }}>
                      Variable <ArrowUpDown size={11} style={{ display: 'inline' }} />
                    </th>
                    <th onClick={() => toggleSort('category')} style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', cursor: 'pointer' }}>
                      Category <ArrowUpDown size={11} style={{ display: 'inline' }} />
                    </th>
                    <th onClick={() => toggleSort('optimalValue')} style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', cursor: 'pointer' }}>
                      Optimal Value <ArrowUpDown size={11} style={{ display: 'inline' }} />
                    </th>
                    <th onClick={() => toggleSort('objectiveContribution')} style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', cursor: 'pointer' }}>
                      Obj Contribution <ArrowUpDown size={11} style={{ display: 'inline' }} />
                    </th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center' }}>
                      Bounds [Min, Max]
                    </th>
                    <th onClick={() => toggleSort('pctOfTotal')} style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', cursor: 'pointer' }}>
                      % of Total <ArrowUpDown size={11} style={{ display: 'inline' }} />
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {sortedAllocRows.map((r, i) => (
                    <tr key={i} style={{ borderBottom: '1px solid #f1f5f9' }}>
                      <td style={{ padding: '7px 10px', fontWeight: 700, color: '#0f172a' }}>{r.name}</td>
                      <td style={{ padding: '7px 10px', color: '#475569' }}>{r.category}</td>
                      <td style={{ padding: '7px 10px', textAlign: 'right', fontWeight: 700, color: '#b45309' }}>
                        {r.optimalValue.toLocaleString('en-IN', { maximumFractionDigits: 4 })}
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'right', color: '#0f172a' }}>
                        {r.objectiveContribution.toLocaleString('en-IN', { maximumFractionDigits: 4 })}
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'center', color: '#64748b' }}>
                        [{r.minValue}, {r.maxValue !== null ? r.maxValue : '∞'}]
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'right', fontWeight: 600 }}>
                        {r.pctOfTotal.toFixed(1)}%
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Constraint Analysis */}
          <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', overflow: 'hidden' }}>
            <div style={{ padding: '10px 14px', background: '#f8fafc', borderBottom: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <b style={{ fontSize: '13px', color: '#0f172a' }}>Constraint Analysis ({constraintRows.length} Constraints)</b>
              <span style={{ fontSize: '11px', color: '#64748b' }}>Tolerance: {TOLERANCE}</span>
            </div>
            <div style={{ maxHeight: '340px', overflow: 'auto', width: '100%' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', minWidth: '720px', fontSize: '12px' }}>
                <thead>
                  <tr style={{ background: '#f1f5f9', borderBottom: '1px solid #cbd5e1' }}>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left' }}>Constraint ID</th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right' }}>Calculated LHS</th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center' }}>Op</th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right' }}>RHS</th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right' }}>Slack / Surplus / Residual</th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center' }}>
                      <span style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}>
                        Binding Status
                        <InfoTooltip
                          title="Binding Constraint"
                          text="A constraint is binding when |Slack or Surplus| ≤ 1e-5 at the optimal solution (LHS equals RHS)."
                        />
                      </span>
                    </th>
                    <th style={{ position: 'sticky', top: 0, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center' }}>Feasibility</th>
                  </tr>
                </thead>
                <tbody>
                  {constraintRows.map((c, i) => (
                    <tr key={i} style={{ borderBottom: '1px solid #f1f5f9' }}>
                      <td style={{ padding: '7px 10px', fontWeight: 600, color: '#0f172a' }}>{c.id}</td>
                      <td style={{ padding: '7px 10px', textAlign: 'right' }}>
                        {c.lhs.toLocaleString('en-IN', { maximumFractionDigits: 4 })}
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'center', fontWeight: 700 }}>{c.operator}</td>
                      <td style={{ padding: '7px 10px', textAlign: 'right' }}>
                        {c.rhs.toLocaleString('en-IN', { maximumFractionDigits: 4 })}
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'right', fontWeight: 600, color: c.binding ? '#b45309' : '#334155' }}>
                        {c.operator === '='
                          ? `Residual: ${c.slackOrSurplus.toExponential(2)}`
                          : `${c.operator === '>=' ? 'Surplus' : 'Slack'}: ${c.slackOrSurplus.toLocaleString('en-IN', { maximumFractionDigits: 4 })}`}
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'center' }}>
                        <span className={`pill ${c.binding ? 'warn' : 'info'}`} style={{ fontSize: '10px' }}>
                          {c.binding ? 'BINDING' : 'NON-BINDING'}
                        </span>
                      </td>
                      <td style={{ padding: '7px 10px', textAlign: 'center' }}>
                        {c.feasible ? (
                          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '3px', color: '#047857', fontWeight: 700, fontSize: '11px' }}>
                            <CheckCircle2 size={12} /> Feasible
                          </span>
                        ) : (
                          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '3px', color: '#b91c1c', fontWeight: 700, fontSize: '11px' }}>
                            <AlertTriangle size={12} /> Violated
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        <div style={{ padding: '14px 16px', background: '#fef2f2', border: '1px solid #fca5a5', borderRadius: '8px', color: '#991b1b', fontSize: '13px' }}>
          <b>No valid allocation results available ({status}).</b>{' '}
          {result.detail || (result.explanations && result.explanations.join(' ')) || 'Adjust bounds or constraints and re-run optimization.'}
        </div>
      )}

      {/* Solver Details (Only factual metadata) */}
      <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', padding: '12px 16px', display: 'flex', flexWrap: 'wrap', gap: '20px', fontSize: '12px', color: '#475569' }}>
        <div><b>Solver Used:</b> {solverUsed}</div>
        <div><b>Reported Status:</b> {status}</div>
        {execTime !== null && <div><b>Execution Time:</b> {execTime} ms</div>}
        {iterCount !== null && <div><b>Iterations:</b> {iterCount}</div>}
        {(result.detail || (result.explanations && result.explanations.length > 0)) && (
          <div><b>Solver Note:</b> {result.detail || result.explanations[0]}</div>
        )}
      </div>
    </div>
  );
}
