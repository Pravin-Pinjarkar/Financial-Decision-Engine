import React from 'react';
import { AlertCircle, CheckCircle2 } from 'lucide-react';

export default function ObjectiveFunctionEditor({
  objectiveType,
  onChangeObjectiveType,
  variables = [],
}) {
  const invalidVars = variables.filter(
    (v) =>
      v.objectiveCoefficient === '' ||
      v.objectiveCoefficient === null ||
      v.objectiveCoefficient === undefined ||
      !Number.isFinite(Number(v.objectiveCoefficient))
  );

  const previewTerms = variables.slice(0, 6).map((v, i) => {
    const c = Number(v.objectiveCoefficient);
    const coefStr = Number.isFinite(c) ? c.toFixed(2).replace(/\.00$/, '') : '?';
    const sign = i === 0 ? '' : c >= 0 ? ' + ' : ' - ';
    const absStr = i === 0 ? coefStr : Number.isFinite(c) ? Math.abs(c).toFixed(2).replace(/\.00$/, '') : '?';
    return `${sign}${absStr}·${v.name || `X${i + 1}`}`;
  });
  const suffix = variables.length > 6 ? ` + … (+${variables.length - 6} more)` : '';

  return (
    <div
      style={{
        background: '#ffffff',
        border: '1px solid #d8e0ea',
        borderRadius: '8px',
        padding: '12px 16px',
        display: 'flex',
        flexWrap: 'wrap',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: '12px',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap', minWidth: 0 }}>
        <span style={{ fontSize: '11px', fontWeight: 700, textTransform: 'uppercase', color: '#64748b', letterSpacing: '0.04em' }}>
          Objective Function
        </span>
        <select
          value={objectiveType}
          onChange={(e) => onChangeObjectiveType(e.target.value)}
          aria-label="Objective Direction"
          style={{
            padding: '5px 10px',
            fontSize: '12px',
            fontWeight: 700,
            borderRadius: '6px',
            border: '1px solid #cbd5e1',
            background: '#0f172a',
            color: '#ffffff',
            width: 'auto',
          }}
        >
          <option value="MAXIMIZE">MAXIMIZE Z</option>
          <option value="MINIMIZE">MINIMIZE Z</option>
        </select>
        <code
          style={{
            fontSize: '12px',
            background: '#f8fafc',
            border: '1px solid #e2e8f0',
            borderRadius: '6px',
            padding: '5px 10px',
            color: '#0f172a',
            fontFamily: 'ui-monospace, SFMono-Regular, Menlo, monospace',
            maxWidth: '100%',
            overflow: 'hidden',
            textOverflow: 'ellipsis',
            whiteSpace: 'nowrap',
          }}
          title={variables.map((v) => `${v.objectiveCoefficient}*${v.name}`).join(' + ')}
        >
          {objectiveType === 'MINIMIZE' ? 'Min ' : 'Max '}Z = {previewTerms.join('')}{suffix}
        </code>
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12px' }}>
        {invalidVars.length > 0 ? (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', color: '#b91c1c', fontWeight: 600 }}>
            <AlertCircle size={14} />
            {invalidVars.length} variable(s) have invalid objective coefficients
          </span>
        ) : (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', color: '#047857', fontWeight: 600 }}>
            <CheckCircle2 size={14} />
            All {variables.length} objective coefficients valid
          </span>
        )}
      </div>
    </div>
  );
}
