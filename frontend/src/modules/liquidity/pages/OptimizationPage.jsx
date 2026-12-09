import React, { useEffect, useState } from 'react';
import TopHeader from '../components/TopHeader';
import OptimizationViewSwitcher from '../components/optimization/OptimizationViewSwitcher';
import ObjectiveFunctionEditor from '../components/optimization/ObjectiveFunctionEditor';
import VariableDataGrid from '../components/optimization/VariableDataGrid';
import ConstraintDataGrid from '../components/optimization/ConstraintDataGrid';
import OptimizationResultSummary from '../components/optimization/OptimizationResultSummary';
import OptimizationAnalytics from '../components/optimization/OptimizationAnalytics';
import XaiExplanationPanel from '../components/simplex/XaiExplanationPanel';
import VisualizationSection from '../components/simplex/VisualizationSection';
import HighsOptimizationSection from '../components/HighsOptimizationSection';
import {
  solveSimplex,
  getDefaultLpModel,
  getDemoModels,
} from '../services/simplexService';
import { fetchOptimizationExplanation } from '../services/xaiService';
import { SIMPLEX_TEST_CASES, inferVariableCategory } from '../data/bankingTestCases';
import { Play, RotateCw, RotateCcw, Plus, BarChart2, Cpu } from 'lucide-react';

const FALLBACK_LP_MODEL = {
  name: 'Treasury Liquid Cash vs T-Bills',
  objectiveType: 'MAXIMIZE',
  variables: [
    { name: 'Cash', objectiveCoefficient: 4.5, category: 'Cash & Reserves', description: 'Liquid Cash', minValue: 0, maxValue: 600, unit: '₹ Cr' },
    { name: 'TBill', objectiveCoefficient: 6.8, category: 'Government Securities', description: 'Treasury Bills', minValue: 0, maxValue: 500, unit: '₹ Cr' },
  ],
  constraints: [
    { name: 'Capital_Cap', description: 'Total capital deployment cap', coefficients: [1, 1], operator: '<=', rhs: 900 },
    { name: 'Min_Cash', description: 'Minimum cash reserve', coefficients: [1, 0], operator: '>=', rhs: 200 },
  ],
};

export default function OptimizationPage() {
  const [activeTab, setActiveTab] = useState('simplex'); // 'simplex' | 'highs'
  const [workspaceView, setWorkspaceView] = useState('grid'); // 'grid' | 'analytics'
  const [demoModels, setDemoModels] = useState([]);
  const [selectedDemoId, setSelectedDemoId] = useState('');
  const [lpModel, setLpModel] = useState(FALLBACK_LP_MODEL);
  const [simplexSolution, setSimplexSolution] = useState(null);
  const [xaiData, setXaiData] = useState(null);
  const [simplexLoading, setSimplexLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');

  const updateModel = (updater) => {
    setErrorMessage('');
    setSimplexSolution(null);
    setXaiData(null);
    setLpModel((prev) => (typeof updater === 'function' ? updater(prev) : updater));
  };

  const loadDemoModels = async () => {
    try {
      setSimplexLoading(true);
      setErrorMessage('');
      const models = await getDemoModels();
      const combinedModels = [...SIMPLEX_TEST_CASES, ...(models || [])];
      setDemoModels(combinedModels);

      const defaultDemo = combinedModels[0];
      if (defaultDemo) {
        const cloned = JSON.parse(JSON.stringify(defaultDemo));
        setSelectedDemoId(defaultDemo.id || defaultDemo.name || '');
        setLpModel(cloned);
        const sol = await solveSimplex(cloned);
        setSimplexSolution(sol);
        if (sol?.status === 'OPTIMAL' || sol?.status === 'FEASIBLE') {
          const xai = await fetchOptimizationExplanation(sol, cloned);
          setXaiData(xai);
        }
      } else {
        const defModel = await getDefaultLpModel();
        const active = defModel || FALLBACK_LP_MODEL;
        setLpModel(active);
      }
    } catch (err) {
      console.error('Failed to load demo models:', err);
      setLpModel((prev) => prev || FALLBACK_LP_MODEL);
      setErrorMessage('Could not load demo models from backend. Using default LP model.');
    } finally {
      setSimplexLoading(false);
    }
  };

  useEffect(() => {
    loadDemoModels();
  }, []);

  // Populate form only — never auto-solve on test-case selection
  const handleSelectDemoModel = (id) => {
    setSelectedDemoId(id);
    const found = demoModels.find((m, idx) => (m.id || m.name || String(idx)) === id);
    if (!found) return;
    const cloned = JSON.parse(JSON.stringify(found));
    updateModel(cloned);
  };

  // Variable CRUD (immutable)
  const handleUpdateVariable = (vIndex, field, value) => {
    updateModel((prev) => ({
      ...prev,
      variables: (prev.variables || []).map((v, idx) => {
        if (idx !== vIndex) return v;
        if (field === 'objectiveCoefficient' || field === 'minValue') {
          return { ...v, [field]: value === '' ? '' : Number(value) };
        }
        if (field === 'maxValue') {
          return { ...v, maxValue: value === '' ? null : Number(value) };
        }
        return { ...v, [field]: value };
      }),
    }));
  };

  const handleAddVariable = () => {
    updateModel((prev) => {
      const vars = prev.variables || [];
      if (vars.length >= 3) return prev;
      const newVar = {
        name: `Asset_${vars.length + 1}`,
        category: 'Treasury Instrument',
        objectiveCoefficient: 5.0,
        minValue: 0,
        maxValue: 500,
        unit: '₹ Cr',
      };
      return {
        ...prev,
        variables: [...vars, newVar],
        constraints: (prev.constraints || []).map((c) => ({
          ...c,
          coefficients: [...(c.coefficients || []), 1.0],
        })),
      };
    });
  };

  const handleDeleteVariable = (vIndex) => {
    updateModel((prev) => {
      const vars = prev.variables || [];
      if (vars.length <= 1) return prev;
      return {
        ...prev,
        variables: vars.filter((_, i) => i !== vIndex),
        constraints: (prev.constraints || []).map((c) => ({
          ...c,
          coefficients: (c.coefficients || []).filter((_, i) => i !== vIndex),
        })),
      };
    });
  };

  // Constraint CRUD (immutable)
  const handleUpdateConstraint = (cIndex, field, value) => {
    updateModel((prev) => ({
      ...prev,
      constraints: (prev.constraints || []).map((c, idx) =>
        idx === cIndex
          ? { ...c, [field]: field === 'rhs' ? (value === '' ? '' : Number(value)) : value }
          : c
      ),
    }));
  };

  const handleUpdateCoefficient = (cIndex, vIndex, value) => {
    updateModel((prev) => ({
      ...prev,
      constraints: (prev.constraints || []).map((c, idx) => {
        if (idx !== cIndex) return c;
        const coefs = [...(c.coefficients || [])];
        coefs[vIndex] = value === '' ? '' : Number(value);
        return { ...c, coefficients: coefs };
      }),
    }));
  };

  const handleAddConstraint = () => {
    updateModel((prev) => {
      const cons = prev.constraints || [];
      const vars = prev.variables || [];
      return {
        ...prev,
        constraints: [
          ...cons,
          {
            name: `Constraint_${cons.length + 1}`,
            description: 'Custom treasury constraint',
            coefficients: vars.map(() => 1.0),
            operator: '<=',
            rhs: 500,
          },
        ],
      };
    });
  };

  const handleDuplicateConstraint = (cIndex) => {
    updateModel((prev) => {
      const cons = prev.constraints || [];
      const src = cons[cIndex];
      if (!src) return prev;
      const copy = {
        ...src,
        name: `${src.name || `Constraint_${cIndex + 1}`}_Copy`,
        coefficients: [...(src.coefficients || [])],
      };
      const next = [...cons];
      next.splice(cIndex + 1, 0, copy);
      return { ...prev, constraints: next };
    });
  };

  const handleMoveConstraint = (cIndex, delta) => {
    updateModel((prev) => {
      const cons = [...(prev.constraints || [])];
      const target = cIndex + delta;
      if (target < 0 || target >= cons.length) return prev;
      const [item] = cons.splice(cIndex, 1);
      cons.splice(target, 0, item);
      return { ...prev, constraints: cons };
    });
  };

  const handleDeleteConstraint = (cIndex) => {
    updateModel((prev) => {
      const cons = prev.constraints || [];
      if (cons.length <= 1) return prev;
      return { ...prev, constraints: cons.filter((_, i) => i !== cIndex) };
    });
  };

  const handleResetModel = () => {
    setSelectedDemoId('');
    updateModel(JSON.parse(JSON.stringify(FALLBACK_LP_MODEL)));
  };

  const handleSolveSimplex = async (modelToSolve = lpModel) => {
    if (!modelToSolve) return;
    if (modelToSolve.variables && modelToSolve.variables.length > 3) {
      setErrorMessage('Simplex Visualization supports a maximum of 3 decision variables. Switch to HiGHS for larger models.');
      return;
    }

    for (const v of modelToSolve.variables || []) {
      if (v.objectiveCoefficient === '' || v.objectiveCoefficient === null || v.objectiveCoefficient === undefined || !Number.isFinite(Number(v.objectiveCoefficient))) {
        setErrorMessage(`Invalid objective coefficient for variable ${v.name || ''}.`);
        return;
      }
      if (v.minValue === '' || v.minValue === null || v.minValue === undefined || !Number.isFinite(Number(v.minValue))) {
        setErrorMessage(`Invalid lower bound for variable ${v.name || ''}.`);
        return;
      }
      if (v.maxValue !== null && v.maxValue !== undefined && v.maxValue !== '' && !Number.isFinite(Number(v.maxValue))) {
        setErrorMessage(`Invalid upper bound for variable ${v.name || ''}.`);
        return;
      }
    }
    for (const c of modelToSolve.constraints || []) {
      if (c.rhs === '' || c.rhs === null || c.rhs === undefined || !Number.isFinite(Number(c.rhs))) {
        setErrorMessage(`Invalid RHS value for constraint ${c.name || ''}.`);
        return;
      }
      for (const coef of c.coefficients || []) {
        if (coef === '' || coef === null || coef === undefined || !Number.isFinite(Number(coef))) {
          setErrorMessage(`Invalid coefficient in constraint ${c.name || ''}.`);
          return;
        }
      }
    }

    try {
      setSimplexLoading(true);
      setErrorMessage('');
      setSimplexSolution(null);
      setXaiData(null);
      const sol = await solveSimplex(modelToSolve);
      setSimplexSolution(sol);
      if (sol && !['OPTIMAL', 'FEASIBLE', 'APPROXIMATE'].includes(sol.status)) {
        const reason = sol.explanations?.length ? sol.explanations.join(' ') : `Solver returned status: ${sol.status}`;
        setErrorMessage(`${sol.status}: ${reason}`);
      }
      if (sol?.status === 'OPTIMAL' || sol?.status === 'FEASIBLE') {
        const xai = await fetchOptimizationExplanation(sol, modelToSolve);
        setXaiData(xai);
      }
    } catch (err) {
      console.error('Simplex solve failed:', err);
      setSimplexSolution(null);
      setXaiData(null);
      setErrorMessage(err.response?.data?.error || 'Simplex solver failed to execute.');
    } finally {
      setSimplexLoading(false);
    }
  };

  const normalizedVariables = (lpModel?.variables || []).map((v) => ({
    ...v,
    category: v.category || inferVariableCategory(v.name),
  }));
  const normalizedModel = { ...lpModel, variables: normalizedVariables };

  return (
    <div style={{ display: 'grid', gap: '16px', maxWidth: '100%', overflowX: 'hidden' }}>
      <TopHeader
        title="Optimization Center"
        subtitle="Enterprise Linear Programming Data Grid, Solver Engine & Analytics"
        onRefresh={loadDemoModels}
      />

      {/* Top Bar: Solver Selector + View Switcher */}
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '12px',
          background: '#ffffff',
          border: '1px solid #d8e0ea',
          padding: '8px 12px',
          borderRadius: '8px',
        }}
      >
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={() => setActiveTab('simplex')}
            style={{
              padding: '8px 14px',
              fontSize: '12px',
              fontWeight: 700,
              borderRadius: '6px',
              border: 'none',
              background: activeTab === 'simplex' ? '#0f172a' : '#f1f5f9',
              color: activeTab === 'simplex' ? '#ffffff' : '#475569',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '7px',
              cursor: 'pointer',
            }}
          >
            <BarChart2 size={15} color={activeTab === 'simplex' ? '#d97706' : '#64748b'} />
            <span>Simplex Engine (Visual 2D/3D · Max 3 Vars)</span>
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('highs')}
            style={{
              padding: '8px 14px',
              fontSize: '12px',
              fontWeight: 700,
              borderRadius: '6px',
              border: 'none',
              background: activeTab === 'highs' ? '#b45309' : '#f1f5f9',
              color: activeTab === 'highs' ? '#ffffff' : '#475569',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '7px',
              cursor: 'pointer',
            }}
          >
            <Cpu size={15} color={activeTab === 'highs' ? '#ffffff' : '#64748b'} />
            <span>HiGHS / Large-Scale LP (25+ Vars · 35+ Constraints)</span>
          </button>
        </div>

        <OptimizationViewSwitcher view={workspaceView} onChange={setWorkspaceView} />
      </div>

      {activeTab === 'simplex' ? (
        <>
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
                  Active Model
                </div>
                <input
                  type="text"
                  value={lpModel?.name || 'Treasury Simplex Model'}
                  onChange={(e) => updateModel((p) => ({ ...p, name: e.target.value }))}
                  style={{
                    background: '#1e293b',
                    color: '#ffffff',
                    border: '1px solid #334155',
                    borderRadius: '5px',
                    padding: '4px 8px',
                    fontSize: '13px',
                    fontWeight: 700,
                    width: '230px',
                  }}
                />
              </div>

              <div>
                <div style={{ fontSize: '10px', textTransform: 'uppercase', color: '#94a3b8', fontWeight: 700 }}>
                  Load Test Case
                </div>
                <select
                  value={selectedDemoId}
                  onChange={(e) => handleSelectDemoModel(e.target.value)}
                  style={{
                    background: '#1e293b',
                    color: '#ffffff',
                    border: '1px solid #334155',
                    borderRadius: '5px',
                    padding: '4px 8px',
                    fontSize: '12px',
                    maxWidth: '280px',
                  }}
                >
                  <option value="">— Select Banking Test Case —</option>
                  {demoModels.map((m, idx) => {
                    const id = m.id || m.name || String(idx);
                    return (
                      <option key={id} value={id}>
                        {m.name || `Model ${idx + 1}`}
                      </option>
                    );
                  })}
                </select>
              </div>

              <div style={{ display: 'flex', gap: '14px', fontSize: '12px', color: '#cbd5e1' }}>
                <span><b>{normalizedVariables.length}</b> Vars</span>
                <span><b>{(lpModel?.constraints || []).length}</b> Constraints</span>
                <span><b>{lpModel?.objectiveType || 'MAXIMIZE'}</b></span>
              </div>
            </div>

            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
              <button type="button" className="secondary" onClick={handleAddConstraint} style={{ padding: '7px 11px', fontSize: '12px' }}>
                <Plus size={13} /> Add Constraint
              </button>
              <button type="button" className="secondary" onClick={handleResetModel} style={{ padding: '7px 11px', fontSize: '12px' }}>
                <RotateCcw size={13} /> Reset
              </button>
              <button
                type="button"
                onClick={() => handleSolveSimplex(lpModel)}
                disabled={simplexLoading}
                style={{
                  padding: '8px 16px',
                  fontSize: '12px',
                  fontWeight: 700,
                  background: '#b45309',
                  color: '#ffffff',
                  border: 'none',
                }}
              >
                {simplexLoading ? <RotateCw size={13} className="animate-spin" /> : <Play size={13} />}
                <span>{simplexLoading ? 'Optimizing...' : 'Optimize'}</span>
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
                objectiveType={lpModel?.objectiveType || 'MAXIMIZE'}
                onChangeObjectiveType={(val) => updateModel((p) => ({ ...p, objectiveType: val }))}
                variables={normalizedVariables}
              />

              <VariableDataGrid
                variables={normalizedVariables}
                onUpdateVariable={handleUpdateVariable}
                onAddVariable={handleAddVariable}
                onDeleteVariable={handleDeleteVariable}
                maxVariables={3}
              />

              <ConstraintDataGrid
                constraints={lpModel?.constraints || []}
                variables={normalizedVariables}
                onUpdateConstraint={handleUpdateConstraint}
                onUpdateCoefficient={handleUpdateCoefficient}
                onAddConstraint={handleAddConstraint}
                onDuplicateConstraint={handleDuplicateConstraint}
                onMoveConstraint={handleMoveConstraint}
                onDeleteConstraint={handleDeleteConstraint}
              />

              {simplexSolution ? (
                <OptimizationResultSummary result={simplexSolution} model={normalizedModel} solverEngine="simplex" />
              ) : (
                <div style={{ padding: '20px', background: '#ffffff', border: '1px dashed #cbd5e1', borderRadius: '8px', textAlign: 'center', color: '#64748b', fontSize: '13px' }}>
                  No optimization result yet. Edit variables or constraints in the Data Grid above, then click <b>Optimize</b>.
                </div>
              )}

              <XaiExplanationPanel solution={simplexSolution} model={lpModel} xaiData={xaiData} />
              <VisualizationSection solution={simplexSolution} model={lpModel} />
            </div>
          ) : (
            <OptimizationAnalytics model={normalizedModel} result={simplexSolution} />
          )}
        </>
      ) : (
        <HighsOptimizationSection workspaceView={workspaceView} />
      )}
    </div>
  );
}
