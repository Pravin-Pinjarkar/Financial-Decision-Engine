import React from 'react';
import { Table2, BarChart3 } from 'lucide-react';

export default function OptimizationViewSwitcher({ view, onChange }) {
  const tabs = [
    { id: 'grid', label: 'Data Grid', icon: Table2 },
    { id: 'analytics', label: 'Analytics', icon: BarChart3 },
  ];

  return (
    <div
      style={{
        display: 'inline-flex',
        background: '#f1f5f9',
        border: '1px solid #cbd5e1',
        borderRadius: '8px',
        padding: '3px',
        gap: '4px',
      }}
      role="tablist"
      aria-label="Optimization Workspace View"
    >
      {tabs.map((tab) => {
        const Icon = tab.icon;
        const active = view === tab.id;
        return (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={active}
            onClick={() => onChange(tab.id)}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '7px 14px',
              borderRadius: '6px',
              fontSize: '12px',
              fontWeight: 700,
              border: 'none',
              cursor: 'pointer',
              background: active ? '#0f172a' : 'transparent',
              color: active ? '#ffffff' : '#475569',
              boxShadow: active ? '0 1px 2px rgba(15, 23, 42, 0.15)' : 'none',
            }}
          >
            <Icon size={14} color={active ? '#d97706' : '#64748b'} />
            <span>{tab.label}</span>
          </button>
        );
      })}
    </div>
  );
}
