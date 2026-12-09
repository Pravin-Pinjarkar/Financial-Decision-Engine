import React, { useMemo, useState } from 'react';
import { Plus, Trash2, Search } from 'lucide-react';
import { inferVariableCategory } from '../../data/bankingTestCases';

export default function VariableDataGrid({
  variables = [],
  onUpdateVariable,
  onAddVariable,
  onDeleteVariable,
  maxVariables,
}) {
  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('ALL');

  const categories = useMemo(() => {
    const set = new Set(variables.map((v) => v.category || inferVariableCategory(v.name)));
    return ['ALL', ...Array.from(set)];
  }, [variables]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return variables
      .map((v, idx) => ({
        ...v,
        _index: idx,
        _category: v.category || inferVariableCategory(v.name),
      }))
      .filter((v) => {
        const matchesCat = categoryFilter === 'ALL' || v._category === categoryFilter;
        const matchesSearch =
          !q ||
          String(v.name || '').toLowerCase().includes(q) ||
          String(v.description || '').toLowerCase().includes(q) ||
          v._category.toLowerCase().includes(q);
        return matchesCat && matchesSearch;
      });
  }, [variables, search, categoryFilter]);

  const cellInputStyle = {
    width: '100%',
    padding: '4px 6px',
    fontSize: '12px',
    border: '1px solid #cbd5e1',
    borderRadius: '4px',
    background: '#ffffff',
    color: '#0f172a',
  };

  const canAdd = !maxVariables || variables.length < maxVariables;

  return (
    <div style={{ background: '#ffffff', border: '1px solid #d8e0ea', borderRadius: '8px', overflow: 'hidden' }}>
      {/* Header */}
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
            Decision Variables ({filtered.length} / {variables.length})
          </b>
          <div style={{ position: 'relative', display: 'inline-flex', alignItems: 'center' }}>
            <Search size={13} color="#64748b" style={{ position: 'absolute', left: '8px' }} />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter variables..."
              style={{
                padding: '4px 8px 4px 26px',
                fontSize: '12px',
                border: '1px solid #cbd5e1',
                borderRadius: '5px',
                width: '165px',
              }}
            />
          </div>
          <select
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
            aria-label="Filter by variable category"
            style={{
              padding: '4px 8px',
              fontSize: '12px',
              border: '1px solid #cbd5e1',
              borderRadius: '5px',
              width: 'auto',
            }}
          >
            {categories.map((cat) => (
              <option key={cat} value={cat}>
                {cat === 'ALL' ? 'All Categories' : cat}
              </option>
            ))}
          </select>
        </div>

        <button
          type="button"
          className="secondary"
          onClick={onAddVariable}
          disabled={!canAdd}
          style={{ padding: '5px 10px', fontSize: '12px', opacity: canAdd ? 1 : 0.5 }}
        >
          <Plus size={13} />
          <span>Add Variable</span>
        </button>
      </div>

      {/* Bounded scrollable table container */}
      <div style={{ maxHeight: '290px', overflow: 'auto', width: '100%' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', minWidth: '780px', fontSize: '12px' }}>
          <thead>
            <tr style={{ background: '#f1f5f9', borderBottom: '1px solid #cbd5e1' }}>
              <th style={{ position: 'sticky', top: 0, left: 0, zIndex: 3, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', borderRight: '1px solid #e2e8f0', width: '70px' }}>
                Var ID
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', minWidth: '150px' }}>
                Variable Name
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'left', fontSize: '11px', color: '#475569', minWidth: '145px' }}>
                Category
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', fontSize: '11px', color: '#475569', width: '110px' }}>
                Obj Coeff
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', fontSize: '11px', color: '#475569', width: '100px' }}>
                Lower Bound
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'right', fontSize: '11px', color: '#475569', width: '100px' }}>
                Upper Bound
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center', fontSize: '11px', color: '#475569', width: '75px' }}>
                Unit
              </th>
              <th style={{ position: 'sticky', top: 0, zIndex: 2, background: '#f1f5f9', padding: '8px 10px', textAlign: 'center', fontSize: '11px', color: '#475569', width: '70px' }}>
                Actions
              </th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((v) => {
              const i = v._index;
              const isInvalid =
                v.objectiveCoefficient === '' ||
                !Number.isFinite(Number(v.objectiveCoefficient)) ||
                !Number.isFinite(Number(v.minValue));
              return (
                <tr key={i} style={{ borderBottom: '1px solid #f1f5f9', background: isInvalid ? '#fef2f2' : '#ffffff' }}>
                  <td style={{ position: 'sticky', left: 0, zIndex: 1, background: isInvalid ? '#fef2f2' : '#ffffff', padding: '6px 10px', fontWeight: 700, color: '#64748b', borderRight: '1px solid #e2e8f0' }}>
                    X{i + 1}
                  </td>
                  <td style={{ padding: '6px 10px' }}>
                    <input
                      type="text"
                      value={v.name || ''}
                      onChange={(e) => onUpdateVariable(i, 'name', e.target.value)}
                      style={{ ...cellInputStyle, fontWeight: 600 }}
                    />
                  </td>
                  <td style={{ padding: '6px 10px' }}>
                    <input
                      type="text"
                      value={v.category || v._category}
                      onChange={(e) => onUpdateVariable(i, 'category', e.target.value)}
                      style={cellInputStyle}
                    />
                  </td>
                  <td style={{ padding: '6px 10px' }}>
                    <input
                      type="number"
                      step="0.01"
                      value={v.objectiveCoefficient ?? 0}
                      onChange={(e) => onUpdateVariable(i, 'objectiveCoefficient', e.target.value)}
                      style={{ ...cellInputStyle, textAlign: 'right', fontWeight: 700, color: '#b45309' }}
                    />
                  </td>
                  <td style={{ padding: '6px 10px' }}>
                    <input
                      type="number"
                      step="1"
                      value={v.minValue ?? 0}
                      onChange={(e) => onUpdateVariable(i, 'minValue', e.target.value)}
                      style={{ ...cellInputStyle, textAlign: 'right' }}
                    />
                  </td>
                  <td style={{ padding: '6px 10px' }}>
                    <input
                      type="number"
                      step="1"
                      placeholder="∞"
                      value={v.maxValue ?? ''}
                      onChange={(e) => onUpdateVariable(i, 'maxValue', e.target.value)}
                      style={{ ...cellInputStyle, textAlign: 'right' }}
                    />
                  </td>
                  <td style={{ padding: '6px 10px', textAlign: 'center', color: '#64748b' }}>
                    {v.unit || '₹ Cr'}
                  </td>
                  <td style={{ padding: '6px 10px', textAlign: 'center' }}>
                    <button
                      type="button"
                      className="danger"
                      onClick={() => onDeleteVariable(i)}
                      disabled={variables.length <= 1}
                      title="Delete variable"
                      style={{ padding: '4px 7px', opacity: variables.length <= 1 ? 0.4 : 1 }}
                    >
                      <Trash2 size={12} />
                    </button>
                  </td>
                </tr>
              );
            })}
            {filtered.length === 0 && (
              <tr>
                <td colSpan={8} style={{ padding: '18px', textAlign: 'center', color: '#64748b' }}>
                  No decision variables match your filter.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
