import React from 'react';
import { NavLink, Route, Routes, Navigate } from 'react-router-dom';
import { useAuth } from '@/context/AuthContext';
import './liquidity.css';
import { TreasuryProvider } from './context/TreasuryContext';
import ControlCenterPage from './pages/ControlCenterPage';
import MonitorPage from './pages/MonitorPage';
import OptimizationPage from './pages/OptimizationPage';
import FundingPage from './pages/FundingPage';
import DecisionHistoryPage from './pages/DecisionHistoryPage';
import RiskPolicyPage from './pages/RiskPolicyPage';

const NAV_ITEMS = [
  { path: 'control', label: 'Overview' },
  { path: 'monitor', label: 'Liquidity Monitor' },
  { path: 'optimization', label: 'Optimization Center' },
  { path: 'funding', label: 'Funding & Investments' },
  { path: 'history', label: 'Decision History' },
  { path: 'risk', label: 'Risk & Policy' },
];

function ManagerRestricted({ isManager, children }) {
  if (isManager) {
    return (
      <div className="bg-white border border-red-200 rounded-xl p-8 text-center max-w-lg mx-auto mt-6">
        <h2 className="text-lg font-bold text-red-700">403 — Access Restricted</h2>
        <p className="text-sm text-slate-600 mt-2">
          Manager role has read-only access to the Liquidity Optimization Overview only. Operational and solver controls are restricted.
        </p>
      </div>
    );
  }
  return children;
}

export default function LiquidityModule() {
  const { session } = useAuth();
  const isManager = session?.role === 'MANAGER';
  const visibleItems = isManager ? NAV_ITEMS.filter((i) => i.path === 'control') : NAV_ITEMS;

  return (
    <TreasuryProvider>
      <div className="liquidex-scope space-y-4">
        <div className="bg-white border border-slate-200 rounded-xl p-2 flex flex-wrap gap-1.5">
          {visibleItems.map((item) => (
            <NavLink
              key={item.path}
              to={`/intelligence/liquidity/${item.path}`}
              className={({ isActive }) =>
                `px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
                  isActive
                    ? 'bg-[#0F172A] text-white shadow-xs'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </div>

        <div className="liquidex-content">
          <Routes>
            <Route index element={<Navigate to="control" replace />} />
            <Route path="control" element={<ControlCenterPage />} />
            <Route path="monitor" element={<ManagerRestricted isManager={isManager}><MonitorPage /></ManagerRestricted>} />
            <Route path="optimization" element={<ManagerRestricted isManager={isManager}><OptimizationPage /></ManagerRestricted>} />
            <Route path="funding" element={<ManagerRestricted isManager={isManager}><FundingPage /></ManagerRestricted>} />
            <Route path="history" element={<ManagerRestricted isManager={isManager}><DecisionHistoryPage /></ManagerRestricted>} />
            <Route path="risk" element={<ManagerRestricted isManager={isManager}><RiskPolicyPage /></ManagerRestricted>} />
            <Route path="*" element={<Navigate to="control" replace />} />
          </Routes>
        </div>
      </div>
    </TreasuryProvider>
  );
}

