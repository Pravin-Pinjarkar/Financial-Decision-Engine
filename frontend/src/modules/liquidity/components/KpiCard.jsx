import React from 'react';
import InfoTooltip from './InfoTooltip';

export default function KpiCard({ label, value, id, infoTitle, infoText }) {
  return (
    <div className="card">
      <div className="card-label" style={{ display: 'flex', alignItems: 'center' }}>
        <span>{label}</span>
        {infoText && <InfoTooltip title={infoTitle || label} text={infoText} />}
      </div>
      <div className="card-value" id={id}>{value}</div>
    </div>
  );
}
