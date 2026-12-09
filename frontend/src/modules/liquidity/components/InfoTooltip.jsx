import React, { useState } from 'react';
import { Info } from 'lucide-react';

export default function InfoTooltip({ title, text }) {
  const [open, setOpen] = useState(false);

  return (
    <span
      style={{ position: 'relative', display: 'inline-flex', alignItems: 'center', marginLeft: '5px' }}
      onMouseEnter={() => setOpen(true)}
      onMouseLeave={() => setOpen(false)}
    >
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setOpen((v) => !v);
        }}
        aria-label={title ? `Info: ${title}` : 'Metric information'}
        style={{
          background: 'transparent',
          border: 'none',
          padding: 0,
          margin: 0,
          display: 'inline-flex',
          alignItems: 'center',
          color: '#64748b',
          cursor: 'pointer',
        }}
      >
        <Info size={13} />
      </button>

      {open && (
        <div
          role="tooltip"
          style={{
            position: 'absolute',
            bottom: 'calc(100% + 6px)',
            left: '50%',
            transform: 'translateX(-50%)',
            width: '240px',
            background: '#0f172a',
            color: '#f8fafc',
            border: '1px solid #334155',
            borderRadius: '6px',
            padding: '8px 10px',
            fontSize: '11px',
            lineHeight: 1.45,
            zIndex: 60,
            boxShadow: '0 10px 15px -3px rgba(0, 0, 0, 0.25)',
            textAlign: 'left',
            fontWeight: 400,
            pointerEvents: 'none',
          }}
        >
          {title && <div style={{ fontWeight: 700, color: '#fbbf24', marginBottom: '3px' }}>{title}</div>}
          <div>{text}</div>
        </div>
      )}
    </span>
  );
}
