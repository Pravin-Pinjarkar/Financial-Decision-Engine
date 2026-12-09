import React, { useMemo, useState } from 'react';
import { Plus, Play, RotateCw, RotateCcw } from 'lucide-react';
import { solveHighs } from '../services/optimizationService';
import { HIGHS_TEST_CASES, inferVariableCategory } from '../data/bankingTestCases';
import ObjectiveFunctionEditor from './optimization/ObjectiveFunctionEditor';
import VariableDataGrid from './optimization/VariableDataGrid';
import ConstraintDataGrid from './optimization/ConstraintDataGrid';
import OptimizationResultSummary from './optimization/OptimizationResultSummary';
import OptimizationAnalytics from './optimization/OptimizationAnalytics';

const DEFAULT_HIGHS_STATE = {
  modelName: 'Large-Scale Treasury Portfolio (5V × 3C)',
  objective: 'MAX',
  variables: ['Cash', 'TBill', 'Repo', 'CommercialPaper', 'GovtBond'],
  categories: ['Cash & Reserves', 'Government Securities', 'Money Market', 'Corporate Credit', 'Government Securities'],
  coefficients: [6.0, 6.85, 6.50, 7.20, 7.50],
  lowerBounds: [200, 0, 0, 0, 0],
  upperBounds: [700, 600, 500, 400, 300],
  constraints: [
    { name: 'Total_Capital_Cap', description: 'Aggregate treasury capital limit', coefficients: [1, 1, 1, 1, 1], operator: '<=', rhs: 1800 },
    { name: 'Market_Securities_Cap', description: 'TBill + CP + GovtBond ceiling', coefficients: [0, 1, 0, 1, 1], operator: '<=', rhs: 1000 },
    { name: 'Min_Liquid_Buffer', description: 'Cash + Repo liquidity floor', coefficients: [1, 0, 1, 0, 0], operator: '>=', rhs: 400 },
  ],
};

export default function HighsOptimizationSection({ workspaceView = 'grid' }) {
  const [modelName, setModelName] = useState(DEFAULT_HIGHS_STATE.modelName);
  const [objective, setObjective] = useState(DEFAULT_HIGHS_STATE.objective);
  const [variables, setVariables] = useState(DEFAULT_HIGHS_STATE.variables);
  const [categories, setCategories] = useState(DEFAULT_HIGHS_STATE.categories);
  const [coefficients, setCoefficients] = useState(DEFAULT_HIGHS_STATE.coefficients);
  const [lowerBounds, setLowerBounds] = useState(DEFAULT_HIGHS_STATE.lowerBounds);
  const [upperBounds, setUpperBounds] = useState(DEFAULT_HIGHS_STATE.upperBounds);
  const [constraints, setConstraints] = useState(DEFAULT_HIGHS_STATE.constraints);

  const [loading, setLoading] = useState(false);
  const [highsResult, setHighsResult] = useState(null);
  const [errorMessage, setErrorMessage] = useState('');
  const [selectedTestCaseId, setSelectedTestCaseId] = useState('');

  const clearStaleResult = () => {
    setErrorMessage('');
    setHighsResult(null);
  };

  const handleSelectTestCase = (testCaseId) => {
    setSelectedTestCaseId(testCaseId);
    const tc = HIGHS_TEST_CASES.find((t) => t.id === testCaseId);
    if (!tc) return;
    clearStaleResult();
    setModelName(tc.name);
    setObjective(tc.objective);
    setVariables([...tc.variables]);
    setCategories(tc.variables.map((v) => inferVariableCategory(v)));
    setCoefficients([...tc.coefficients]);
    setLowerBounds([...tc.lower_bounds]);
    setUpperBounds([...tc.upper_bounds]);
    setConstraints(
      tc.constraints.map((c, idx) => ({
        name: c.name || `Constraint_${idx + 1}`,
        description: c.description || '',
        coefficients: [...c.coefficients],
        operator: c.operator,
        rhs: c.rhs,
      }))
    );
  };

  const handleReset = () => {
    setSelectedTestCaseId('');
    clearStaleResult();
    setModelName(DEFAULT_HIGHS_STATE.modelName);
    setObjective(DEFAULT_HIGHS_STATE.objective);
    setVariables([...DEFAULT_HIGHS_STATE.variables]);
    setCategories([...DEFAULT_HIGHS_STATE.categories]);
    setCoefficients([...DEFAULT_HIGHS_STATE.coefficients]);
    setLowerBounds([...DEFAULT_HIGHS_STATE.lowerBounds]);
    setUpperBounds([...DEFAULT_HIGHS_STATE.upperBounds]);
    setConstraints(DEFAULT_HIGHS_STATE.constraints.map((c) => ({ ...c, coefficients: [...c.coefficients] })));
  };

  // Variable CRUD (immutable)
  const handleUpdateVariable = (idx, field, value) => {
    clearStaleResult();
    if (field === 'name') {
      setVariables((prev) => prev.map((v, i) => (i === idx ? value : v)));
    } else if (field === 'category') {
      setCategories((prev) => prev.map((c, i) => (i === idx ? value : c)));
    } else if (field === 'objectiveCoefficient') {
      setCoefficients((prev) => prev.map((c, i) => (i === idx ? (value === '' ? '' : Number(value)) : c)));
    } else if (field === 'minValue') {
      setLowerBounds((prev) => prev.map((b, i) => (i === idx ? (value === '' ? '' : Number(value)) : b)));
    } else if (field === 'maxValue') {
      setUpperBounds((prev) => prev.map((b, i) => (i === idx ? (value === '' ? null : Number(value)) : b)));
    }
  };

  const handleAddVariable = () => {
    clearStaleResult();
    const nextName = `Asset_${variables.length + 1}`;
    setVariables((prev) => [...prev, nextName]);
    setCategories((prev) => [...prev, 'Treasury Instrument']);
    setCoefficients((prev) => [...prev, 5.0]);
    setLowerBounds((prev) => [...prev, 0]);
    setUpperBounds((prev) => [...prev, 500]);
    setConstraints((prev) => prev.map((c) => ({ ...c, coefficients: [...c.coefficients, 1.0] })));
  };

  const handleDeleteVariable = (idx) => {
    if (variables.length <= 1) {
      setErrorMessage('HiGHS Model requires at least 1 decision variable.');
      return;
    }
    clearStaleResult();
    setVariables((prev) => prev.filter((_, i) => i !== idx));
    setCategories((prev) => prev.filter((_, i) => i !== idx));
    setCoefficients((prev) => prev.filter((_, i) => i !== idx));
    setLowerBounds((prev) => prev.filter((_, i) => i !== idx));
    setUpperBounds((prev) => prev.filter((_, i) => i !== idx));
    setConstraints((prev) =>
      prev.map((c) => ({ ...c, coefficients: c.coefficients.filter((_, i) => i !== idx) }))
    );
  };

  // Constraint CRUD (immutable)
  const handleUpdateConstraint = (cIdx, field, value) => {
    clearStaleResult();
    setConstraints((prev) =>
      prev.map((c, i) =>
        i === cIdx
          ? { ...c, [field]: field === 'rhs' ? (value === '' ? '' : Number(value)) : value }
          : c
      )
    );
  };

  const handleUpdateCoefficient = (cIdx, vIdx, value) => {
    clearStaleResult();
    setConstraints((prev) =>
      prev.map((c, i) => {
        if (i !== cIdx) return c;
        const coefs = [...c.coefficients];
        coefs[vIdx] = value === '' ? '' : Number(value);
        return { ...c, coefficients: coefs };
      })
    );
  };

  const handleAddConstraint = () => {
    clearStaleResult();
    setConstraints((prev) => [
      ...prev,
      {
        name: `Constraint_${prev.length + 1}`,
        description: 'Custom constraint',
        coefficients: variables.map(() => 1.0),
        operator: '<=',
        rhs: 1000,
      },
    ]);
  };

  const handleDuplicateConstraint = (cIdx) => {
    clearStaleResult();
    setConstraints((prev) => {
      const src = prev[cIdx];
      if (!src) return prev;
      const copy = { ...src, name: `${src.name || `Constraint_${cIdx + 1}`}_Copy`, coefficients: [...src.coefficients] };
      const next = [...prev];
      next.splice(cIdx + 1, 0, copy);
      return next;
    });
  };

  const handleMoveConstraint = (cIdx, delta) => {
    clearStaleResult();
    setConstraints((prev) => {
      const next = [...prev];
      const target = cIdx + delta;
      if (target < 0 || target >= next.length) return prev;
      const [item] = next.splice(cIdx, 1);
      next.splice(target, 0, item);
      return next;
    });
  };

  const handleDeleteConstraint = (cIdx) => {
    if (constraints.length <= 1) {
      setErrorMessage('HiGHS Model requires at least 1 constraint.');
      return;
    }
    clearStaleResult();
    setConstraints((prev) => prev.filter((_, i) => i !== cIdx));
  };

  const handleSolveHighs = async () => {
    if (variables.some((v) => !v || !v.trim())) {
      setErrorMessage('Every decision variable must have a non-empty name.');
      return;
    }
    if (coefficients.some((c) => c === '' || c === null || !Number.isFinite(Number(c)))) {
      setErrorMessage('All objective coefficients must be valid finite numbers.');
      return;
    }
    if (lowerBounds.some((b) => b === '' || b === null || !Number.isFinite(Number(b)))) {
      setErrorMessage('All lower bounds must be valid finite numbers.');
      return;
    }
    if (upperBounds.some((b) => b !== null && b !== undefined && b !== '' && !Number.isFinite(Number(b)))) {
      setErrorMessage('All upper bounds must be valid finite numbers or left blank.');
      return;
    }
    for (let i = 0; i < constraints.length; i++) {
      const c = constraints[i];
      if (c.rhs === '' || c.rhs === null || !Number.isFinite(Number(c.rhs))) {
        setErrorMessage(`Constraint ${c.name || i + 1} has an invalid RHS value.`);
        return;
      }
      if (c.coefficients.some((val) => val === '' || val === null || !Number.isFinite(Number(val)))) {
        setErrorMessage(`Constraint ${c.name || i + 1} contains an invalid coefficient.`);
        return;
      }
    }

    try {
      setLoading(true);
      setErrorMessage('');
      setHighsResult(null);

      const payload = {
        objective,
        variables,
        coefficients: coefficients.map(Number),
        lower_bounds: lowerBounds.map(Number),
        upper_bounds: upperBounds.map((u) => (u === '' || u === null || u === undefined ? 1e9 : Number(u))),
        constraints: constraints.map((c) => ({
          coefficients: c.coefficients.map(Number),
          operator: c.operator,
          rhs: Number(c.rhs),
        })),
      };

      const data = await solveHighs(payload);
      setHighsResult(data);
      const st = String(data?.status || '').toUpperCase();
      if (st && !['OPTIMAL', 'FEASIBLE', 'APPROXIMATE'].includes(st)) {
        setErrorMessage(data?.detail || `HiGHS solver returned status: ${st}`);
      }
    } catch (err) {
      console.error('HiGHS Error:', err);
      setHighsResult(null);
      setErrorMessage(
        err.response?.data?.detail ||
          err.response?.data?.error ||
          err.message ||
          'Failed to connect to optimization backend.'
      );
    } finally {
      setLoading(false);
    }
  };

  // Unified model shape for shared DataGrid, ResultSummary, and Analytics components
  const unifiedModel = useMemo(
    () => ({
      name: modelName,
      objectiveType: objective === 'MIN' ? 'MINIMIZE' : 'MAXIMIZE',
      variables: variables.map((name, i) => ({
        name,
        category: categories[i] || inferVariableCategory(name),
        objectiveCoefficient: coefficients[i],
        minValue: lowerBounds[i],
        maxValue: upperBounds[i],
        unit: '₹ Cr',
      })),
      constraints,
    }),
    [modelName, objective, variables, categories, coefficients, lowerBounds, upperBounds, constraints]
  );

  return (
    <div style={{ display: 'grid', gap: '16px' }}>
      {/* Model Toolbar */}
      <div
        style={{
          background: '#0f172a',
          color: '#ffffff',
          borderRadius: '8px',
          padding: '12px 16px',
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '12px',
        }}
      >
        <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '12px' }}>
          <div>
            <div style={{ fontSize: '10px', textTransform: 'uppercase', color: '#94a3b8', fontWeight: 700 }}>
              Large-Scale LP Model
            </div>
            <input
              type="text"
              value={modelName}
              onChange={(e) => {
                clearStaleResult();
                setModelName(e.target.value);
              }}
              style={{
                background: '#1e293b',
                color: '#ffffff',
                border: '1px solid #334155',
                borderRadius: '5px',
                padding: '4px 8px',
                fontSize: '13px',
                fontWeight: 700,
                width: '260px',
              }}
            />
          </div>

          <div>
            <div style={{ fontSize: '10px', textTransform: 'uppercase', color: '#94a3b8', fontWeight: 700 }}>
              Load Banking Test Case
            </div>
            <select
              value={selectedTestCaseId}
              onChange={(e) => handleSelectTestCase(e.target.value)}
              style={{
                background: '#1e293b',
                color: '#ffffff',
                border: '1px solid #334155',
                borderRadius: '5px',
                padding: '4px 8px',
                fontSize: '12px',
                maxWidth: '300px',
              }}
            >
              <option value="">— Select Large-Scale Test Case —</option>
              {HIGHS_TEST_CASES.map((tc) => (
                <option key={tc.id} value={tc.id}>
                  {tc.name}
                </option>
              ))}
            </select>
          </div>

          <div style={{ display: 'flex', gap: '14px', fontSize: '12px', color: '#cbd5e1' }}>
            <span><b>{variables.length}</b> Vars</span>
            <span><b>{constraints.length}</b> Constraints</span>
            <span><b>{objective === 'MIN' ? 'MINIMIZE' : 'MAXIMIZE'}</b></span>
          </div>
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
          <button type="button" className="secondary" onClick={handleAddConstraint} style={{ padding: '7px 11px', fontSize: '12px' }}>
            <Plus size={13} /> Add Constraint
          </button>
          <button type="button" className="secondary" onClick={handleReset} style={{ padding: '7px 11px', fontSize: '12px' }}>
            <RotateCcw size={13} /> Reset
          </button>
          <button
            type="button"
            onClick={handleSolveHighs}
            disabled={loading}
            style={{
              padding: '8px 16px',
              fontSize: '12px',
              fontWeight: 700,
              background: '#b45309',
              color: '#ffffff',
              border: 'none',
            }}
          >
            {loading ? <RotateCw size={13} className="animate-spin" /> : <Play size={13} />}
            <span>{loading ? 'Optimizing...' : 'Optimize'}</span>
          </button>
        </div>
      </div>

      {errorMessage && (
        <div style={{ padding: '10px 14px', background: '#fef2f2', border: '1px solid #fca5a5', color: '#991b1b', borderRadius: '6px', fontSize: '13px' }}>
          {errorMessage}
        </div>
      )}

      {workspaceView === 'grid' ? (
        <div style={{ display: 'grid', gap: '16px' }}>
          <ObjectiveFunctionEditor
            objectiveType={objective === 'MIN' ? 'MINIMIZE' : 'MAXIMIZE'}
            onChangeObjectiveType={(val) => {
              clearStaleResult();
              setObjective(val === 'MINIMIZE' ? 'MIN' : 'MAX');
            }}
            variables={unifiedModel.variables}
          />

          <VariableDataGrid
            variables={unifiedModel.variables}
            onUpdateVariable={handleUpdateVariable}
            onAddVariable={handleAddVariable}
            onDeleteVariable={handleDeleteVariable}
          />

          <ConstraintDataGrid
            constraints={constraints}
            variables={unifiedModel.variables}
            onUpdateConstraint={handleUpdateConstraint}
            onUpdateCoefficient={handleUpdateCoefficient}
            onAddConstraint={handleAddConstraint}
            onDuplicateConstraint={handleDuplicateConstraint}
            onMoveConstraint={handleMoveConstraint}
            onDeleteConstraint={handleDeleteConstraint}
          />

          {highsResult ? (
            <OptimizationResultSummary result={highsResult} model={unifiedModel} solverEngine="highs" />
          ) : (
            <div style={{ padding: '20px', background: '#ffffff', border: '1px dashed #cbd5e1', borderRadius: '8px', textAlign: 'center', color: '#64748b', fontSize: '13px' }}>
              No HiGHS optimization result yet. Select a 25-variable / 35-constraint test case or edit the Data Grid above, then click <b>Optimize</b>.
            </div>
          )}
        </div>
      ) : (
        <OptimizationAnalytics model={unifiedModel} result={highsResult} />
      )}
    </div>
  );
}
