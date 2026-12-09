import React, { useMemo } from 'react';
import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  BarElement,
  ArcElement,
  Title,
  Tooltip,
  Legend,
} from 'chart.js';
import { Bar, Doughnut } from 'react-chartjs-2';
import { AlertTriangle, BarChart3 } from 'lucide-react';
import { inferVariableCategory } from '../../data/bankingTestCases';

ChartJS.register(CategoryScale, LinearScale, BarElement, ArcElement, Title, Tooltip, Legend);

const SLATE_COPPER_PALETTE = [
  '#0f172a',
  '#b45309',
  '#334155',
  '#d97706',
  '#475569',
  '#f59e0b',
  '#64748b',
];

export default function OptimizationAnalytics({ model, result }) {
  const variables = model?.variables || [];
  const constraints = model?.constraints || [];

  const preSolve = useMemo(() => {
    const opCounts = { '<=': 0, '>=': 0, '=': 0 };
    constraints.forEach((c) => {
      const op = String(c.operator || '<=').trim();
      if (opCounts[op] !== undefined) opCounts[op] += 1;
    });

    const catMap = {};
    let boundedUpper = 0;
    let coeffSum = 0;
    variables.forEach((v) => {
      const cat = v.category || inferVariableCategory(v.name);
      catMap[cat] = (catMap[cat] || 0) + 1;
      if (v.maxValue !== null && v.maxValue !== undefined && v.maxValue !== '') {
        boundedUpper += 1;
      }
      coeffSum += Number(v.objectiveCoefficient || 0);
    });

    return {
      varCount: variables.length,
      conCount: constraints.length,
      opCounts,
      categories: Object.entries(catMap),
      upperBoundCoveragePct: variables.length > 0 ? (boundedUpper / variables.length) * 100 : 0,
      avgObjectiveCoeff: variables.length > 0 ? coeffSum / variables.length : 0,
      densityCount: variables.length * constraints.length,
    };
  }, [variables, constraints]);

  const status = result ? String(result.status || '').toUpperCase() : null;
  const isValidSolution = status && ['OPTIMAL', 'FEASIBLE', 'APPROXIMATE'].includes(status);

  const postSolve = useMemo(() => {
    if (!isValidSolution) return null;
    const allocMap = result.variableAllocations || result.variables || result.allocations || {};

    const byCategory = {};
    const byVariable = [];
    let totalAllocation = 0;

    variables.forEach((v, idx) => {
      const val = Number(allocMap[v.name] ?? 0);
      const cat = v.category || inferVariableCategory(v.name);
      byCategory[cat] = (byCategory[cat] || 0) + val;
      totalAllocation += val;
      byVariable.push({ name: v.name || `X${idx + 1}`, value: val });
    });

    byVariable.sort((a, b) => b.value - a.value);

    let bindingCount = 0;
    let nonBindingCount = 0;
    const constraintUtils = constraints.map((c, idx) => {
      const coefs = c.coefficients || [];
      let lhs = 0;
      for (let j = 0; j < variables.length; j++) {
        lhs += Number(coefs[j] ?? 0) * Number(allocMap[variables[j].name] ?? 0);
      }
      const rhs = Number(c.rhs ?? 0);
      const op = String(c.operator || '<=').trim();
      const diff = op === '<=' ? rhs - lhs : lhs - rhs;
      const isBinding = Math.abs(diff) <= 1e-5;
      if (isBinding) bindingCount += 1;
      else nonBindingCount += 1;

      const utilPct = Math.abs(rhs) > 1e-9 ? Math.min(150, Math.max(0, (lhs / rhs) * 100)) : isBinding ? 100 : 0;
      return {
        name: c.name || `C${idx + 1}`,
        utilPct,
      };
    });

    return {
      totalAllocation,
      objectiveValue: Number(result.objectiveValue ?? result.objective_value ?? 0),
      categoryEntries: Object.entries(byCategory),
      topVariables: byVariable.slice(0, 12),
      constraintUtils: constraintUtils.slice(0, 15),
      bindingCount,
      nonBindingCount,
    };
  }, [isValidSolution, result, variables, constraints]);

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      {/* Pre-solve Model Analytics (always derived from current editable state) */}
      <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', padding: '16px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px', flexWrap: 'wrap', gap: '8px' }}>
          <div>
            <h2 style={{ margin: 0, fontSize: '15px', color: '#0f172a' }}>Pre-Solve Model Analytics</h2>
            <span className="muted">Live structural diagnostics computed from your current Data Grid state</span>
          </div>
          <span className="pill info" style={{ fontSize: '11px' }}>
            {model?.objectiveType || 'MAXIMIZE'} · {preSolve.densityCount} Matrix Cells
          </span>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '10px', marginBottom: '12px' }}>
          <div className="card">
            <div className="card-label">Decision Variables</div>
            <div className="card-value" style={{ fontSize: '18px' }}>{preSolve.varCount}</div>
          </div>
          <div className="card">
            <div className="card-label">Constraints</div>
            <div className="card-value" style={{ fontSize: '18px' }}>{preSolve.conCount}</div>
          </div>
          <div className="card">
            <div className="card-label">Operator Split (&le; / &ge; / =)</div>
            <div className="card-value" style={{ fontSize: '16px' }}>
              {preSolve.opCounts['<=']} / {preSolve.opCounts['>=']} / {preSolve.opCounts['=']}
            </div>
          </div>
          <div className="card">
            <div className="card-label">Upper Bound Coverage</div>
            <div className="card-value" style={{ fontSize: '18px', color: '#b45309' }}>
              {preSolve.upperBoundCoveragePct.toFixed(0)}%
            </div>
          </div>
          <div className="card">
            <div className="card-label">Avg Obj Coefficient</div>
            <div className="card-value" style={{ fontSize: '18px' }}>
              {preSolve.avgObjectiveCoeff.toFixed(2)}
            </div>
          </div>
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
          {preSolve.categories.map(([cat, count]) => (
            <span
              key={cat}
              style={{
                background: '#f8fafc',
                border: '1px solid #cbd5e1',
                borderRadius: '999px',
                padding: '3px 10px',
                fontSize: '11px',
                fontWeight: 600,
                color: '#334155',
              }}
            >
              {cat}: {count}
            </span>
          ))}
        </div>
      </div>

      {/* Post-Solve Analytics */}
      {postSolve ? (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '16px' }}>
          {/* 1. Allocation by Asset Category */}
          <div className="panel">
            <h3 style={{ marginTop: 0 }}>Allocation by Asset Category</h3>
            <div style={{ height: '240px' }}>
              <Bar
                data={{
                  labels: postSolve.categoryEntries.map(([cat]) => cat),
                  datasets: [
                    {
                      label: 'Allocated Amount',
                      data: postSolve.categoryEntries.map(([, val]) => val),
                      backgroundColor: '#0f172a',
                      borderRadius: 4,
                    },
                  ],
                }}
                options={{
                  indexAxis: 'y',
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { display: false } },
                }}
              />
            </div>
          </div>

          {/* 2. Allocation Composition Donut */}
          <div className="panel">
            <h3 style={{ marginTop: 0 }}>Allocation Composition</h3>
            <div style={{ height: '240px' }}>
              <Doughnut
                data={{
                  labels: postSolve.categoryEntries.map(([cat]) => cat),
                  datasets: [
                    {
                      data: postSolve.categoryEntries.map(([, val]) => Math.max(0, val)),
                      backgroundColor: SLATE_COPPER_PALETTE,
                    },
                  ],
                }}
                options={{
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { position: 'right' } },
                }}
              />
            </div>
          </div>

          {/* 3. Constraint Utilization */}
          <div className="panel">
            <h3 style={{ marginTop: 0 }}>Constraint Utilization % (Top {postSolve.constraintUtils.length})</h3>
            <div style={{ height: '260px' }}>
              <Bar
                data={{
                  labels: postSolve.constraintUtils.map((c) => c.name),
                  datasets: [
                    {
                      label: 'Utilization %',
                      data: postSolve.constraintUtils.map((c) => Number(c.utilPct.toFixed(1))),
                      backgroundColor: '#b45309',
                      borderRadius: 4,
                    },
                  ],
                }}
                options={{
                  indexAxis: 'y',
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { display: false } },
                  scales: { x: { beginAtZero: true, max: 120 } },
                }}
              />
            </div>
          </div>

          {/* 4. Binding vs Non-Binding */}
          <div className="panel">
            <h3 style={{ marginTop: 0 }}>Binding vs Non-Binding Constraints</h3>
            <div style={{ height: '260px' }}>
              <Doughnut
                data={{
                  labels: ['Binding', 'Non-Binding'],
                  datasets: [
                    {
                      data: [postSolve.bindingCount, postSolve.nonBindingCount],
                      backgroundColor: ['#b45309', '#0f172a'],
                    },
                  ],
                }}
                options={{
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { position: 'bottom' } },
                }}
              />
            </div>
          </div>

          {/* 5. Variable Allocation Comparison */}
          <div className="panel" style={{ gridColumn: '1 / -1' }}>
            <h3 style={{ marginTop: 0 }}>Top Variable Allocations</h3>
            <div style={{ height: '250px' }}>
              <Bar
                data={{
                  labels: postSolve.topVariables.map((v) => v.name),
                  datasets: [
                    {
                      label: 'Optimal Value',
                      data: postSolve.topVariables.map((v) => v.value),
                      backgroundColor: '#334155',
                      borderRadius: 4,
                    },
                  ],
                }}
                options={{
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { display: false } },
                }}
              />
            </div>
          </div>
        </div>
      ) : (
        <div
          style={{
            padding: '24px',
            background: '#ffffff',
            border: '1px dashed #cbd5e1',
            borderRadius: '8px',
            display: 'flex',
            alignItems: 'center',
            gap: '12px',
            color: '#475569',
            fontSize: '13px',
          }}
        >
          {status ? <AlertTriangle size={20} color="#b45309" /> : <BarChart3 size={20} color="#64748b" />}
          <div>
            <b style={{ color: '#0f172a', display: 'block' }}>
              {status
                ? `Solution Analytics Unavailable (Solver Status: ${status})`
                : 'Run Optimization to Populate Solution Analytics'}
            </b>
            <span>
              {status
                ? 'Allocation and constraint utilization charts are only rendered for valid OPTIMAL or FEASIBLE solver responses.'
                : 'Switch to Data Grid or click Optimize to execute the solver on your current model.'}
            </span>
          </div>
        </div>
      )}
    </div>
  );
}
