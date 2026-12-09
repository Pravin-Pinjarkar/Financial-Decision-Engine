import React, { useEffect, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router-dom';
import { Lock } from 'lucide-react';
import { AuthProvider, useAuth } from '@/context/AuthContext';
import { usePageMeta } from '@/lib/usePageMeta';
import { BankingLoader } from '@/components/BankingLoader';
import type { FinviewRoleKey } from '@/types/finview';
import LandingPage from '@/pages/LandingPage';
import LoginPage from '@/pages/LoginPage';
import ForgotPasswordPage from '@/pages/ForgotPasswordPage';
import FinviewShell from '@/layouts/FinviewShell';
import DashboardPage from '@/pages/DashboardPage';
import RecommendationsPage from '@/pages/RecommendationsPage';
import ApprovalsPage from '@/pages/ApprovalsPage';
import WhatIfPage from '@/pages/WhatIfPage';
import AlertsPage from '@/pages/AlertsPage';
import AuditLogsPage from '@/pages/AuditLogsPage';
import ReportsPage from '@/pages/ReportsPage';
import AdminUsersBanksPage from '@/pages/AdminUsersBanksPage';
import SettingsPage from '@/pages/SettingsPage';
import LiquidityModule from '@/modules/liquidity/LiquidityModule';
import IntentModule from '@/modules/intent/IntentModule';
import DigitalTwinModule from '@/modules/digital-twin/DigitalTwinModule';
import CrossBorderDashboard from '@/modules/cross-border/CrossBorderDashboard';

const OPERATIONAL_BANK_ROLES: FinviewRoleKey[] = [
  'FRAUD_ANALYST',
  'TREASURY_OFFICER',
  'FINANCIAL_ANALYST',
  'PAYMENT_FX_OFFICER',
  'AUDITOR',
];

function RequireAuth({ children }: { children: React.ReactNode }) {
  const { session } = useAuth();
  usePageMeta({
    title: 'FINVIEW – Workspace',
    description: 'Authenticated FINVIEW financial decision intelligence workspace.',
    noindex: true,
  });
  if (!session) {
    return <Navigate to="/login" replace />;
  }
  return <>{children}</>;
}

function RequireRole({
  roles,
  children,
}: {
  roles: FinviewRoleKey[];
  children: React.ReactNode;
}) {
  const { session } = useAuth();
  if (!session) {
    return <Navigate to="/login" replace />;
  }
  if (!roles.includes(session.role)) {
    return (
      <div className="bg-white border border-red-200 rounded-xl p-8 text-center max-w-lg mx-auto mt-10">
        <h2 className="text-lg font-bold text-red-700">403 — Access Restricted</h2>
        <p className="text-sm text-slate-600 mt-2">
          Your active role ({session.roleLabel}) is not permitted to access this module or tenant view.
        </p>
      </div>
    );
  }
  return <>{children}</>;
}

function SessionExpiredOverlay() {
  const { sessionExpired, clearSessionExpired } = useAuth();
  const navigate = useNavigate();

  if (!sessionExpired) return null;

  const handleLoginAgain = () => {
    clearSessionExpired();
    navigate('/login', { replace: true });
  };

  return (
    <div className="fixed inset-0 z-[100] bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="w-full max-w-md rounded-2xl border border-slate-700/70 bg-white shadow-2xl overflow-hidden">
        <div className="bg-gradient-to-r from-[#0F172A] to-[#1E293B] px-6 py-5 flex items-center gap-3.5 border-b border-slate-700/60">
          <div className="w-11 h-11 rounded-xl bg-[#B45309]/20 border border-[#D99B66]/40 flex items-center justify-center shrink-0 animate-pulse">
            <Lock className="w-5 h-5 text-[#D99B66]" />
          </div>
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-widest text-[#D99B66]">
              Security Timeout
            </div>
            <h2 className="text-lg font-bold text-white">Your Session Has Expired</h2>
          </div>
        </div>
        <div className="p-6 space-y-4">
          <p className="text-sm text-slate-600 leading-relaxed">
            For your security, you have been automatically logged out after{' '}
            <strong className="text-slate-900">15 minutes of inactivity</strong>. Please log in again to continue.
          </p>
          <button
            type="button"
            onClick={handleLoginAgain}
            className="w-full py-2.5 px-4 rounded-xl bg-[#B45309] hover:bg-[#9A4D1A] text-white text-sm font-semibold shadow-sm transition cursor-pointer"
          >
            Login Again
          </button>
        </div>
      </div>
    </div>
  );
}

export default function App() {
  const [booting, setBooting] = useState(true);

  useEffect(() => {
    const timer = window.setTimeout(() => setBooting(false), 650);
    return () => window.clearTimeout(timer);
  }, []);

  if (booting) {
    return <BankingLoader fullScreen />;
  }

  return (
    <AuthProvider>
      <BrowserRouter>
        <SessionExpiredOverlay />
        <Routes>
          <Route path="/" element={<LandingPage initialSection="home" />} />
          <Route path="/overview" element={<LandingPage initialSection="overview" />} />
          <Route path="/modules" element={<LandingPage initialSection="modules" />} />
          <Route path="/architecture" element={<LandingPage initialSection="architecture" />} />
          <Route path="/technology" element={<LandingPage initialSection="technology" />} />
          <Route path="/team" element={<LandingPage initialSection="team" />} />
          <Route path="/login" element={<LoginPage initialMode="login" />} />
          <Route path="/register" element={<LoginPage initialMode="register" />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />

          <Route
            path="/"
            element={
              <RequireAuth>
                <FinviewShell />
              </RequireAuth>
            }
          >
            <Route path="dashboard" element={<DashboardPage />} />

            {/* Intelligence Modules */}
            <Route
              path="intelligence/liquidity/*"
              element={
                <RequireRole roles={['TREASURY_OFFICER', 'MANAGER', 'AUDITOR']}>
                  <LiquidityModule />
                </RequireRole>
              }
            />
            <Route
              path="intelligence/intent/*"
              element={
                <RequireRole roles={['FRAUD_ANALYST', 'MANAGER', 'AUDITOR']}>
                  <IntentModule />
                </RequireRole>
              }
            />
            <Route
              path="intelligence/digital-twin/*"
              element={
                <RequireRole roles={['FINANCIAL_ANALYST', 'MANAGER', 'AUDITOR', 'CUSTOMER']}>
                  <DigitalTwinModule />
                </RequireRole>
              }
            />
            <Route
              path="intelligence/cross-border/*"
              element={
                <RequireRole roles={['PAYMENT_FX_OFFICER', 'MANAGER', 'AUDITOR']}>
                  <CrossBorderDashboard />
                </RequireRole>
              }
            />

            {/* Decision Support (Admin only) */}
            <Route
              path="decision/recommendations"
              element={
                <RequireRole roles={['ADMIN']}>
                  <RecommendationsPage />
                </RequireRole>
              }
            />
            <Route
              path="decision/approvals"
              element={
                <RequireRole roles={['ADMIN']}>
                  <ApprovalsPage />
                </RequireRole>
              }
            />
            <Route
              path="decision/what-if"
              element={
                <RequireRole roles={['ADMIN']}>
                  <WhatIfPage />
                </RequireRole>
              }
            />

            {/* Monitoring (Admin only) */}
            <Route
              path="monitoring/alerts"
              element={
                <RequireRole roles={['ADMIN']}>
                  <AlertsPage />
                </RequireRole>
              }
            />
            <Route
              path="monitoring/audit"
              element={
                <RequireRole roles={['ADMIN']}>
                  <AuditLogsPage />
                </RequireRole>
              }
            />
            <Route
              path="monitoring/reports"
              element={
                <RequireRole roles={['ADMIN']}>
                  <ReportsPage />
                </RequireRole>
              }
            />

            {/* System */}
            <Route
              path="system/admin"
              element={
                <RequireRole roles={['ADMIN']}>
                  <AdminUsersBanksPage />
                </RequireRole>
              }
            />
            <Route
              path="system/settings"
              element={
                <RequireRole roles={['ADMIN', ...OPERATIONAL_BANK_ROLES, 'CUSTOMER']}>
                  <SettingsPage />
                </RequireRole>
              }
            />
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

