import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  ArrowLeftRight,
  Building2,
  CheckCircle2,
  Cpu,
  Lightbulb,
  ShieldAlert,
  Users,
  Wallet,
} from 'lucide-react';
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';
import { useAuth } from '@/context/AuthContext';
import { finviewApi } from '@/services/finviewApi';

function fmtCurrency(n?: number) {
  if (n === undefined || n === null || Number.isNaN(n)) return '0';
  return new Intl.NumberFormat('en-US', { maximumFractionDigits: 0 }).format(n);
}

export default function DashboardPage() {
  const { session } = useAuth();
  const [data, setData] = useState<any>(null);
  const [adminData, setAdminData] = useState<any>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!session) return;
    setError(null);
    if (session.role === 'ADMIN') {
      finviewApi
        .getAdminDashboard()
        .then(setAdminData)
        .catch((err) => setError(err?.message || 'Failed to load admin overview'));
    } else {
      finviewApi
        .getDashboard()
        .then(setData)
        .catch((err) => setError(err?.message || 'Failed to load bank dashboard'));
    }
  }, [session]);

  if (!session) return null;

  if (session.role === 'ADMIN') {
    const banks = adminData?.banks || [];
    const roleCounts = adminData?.roleDistribution || {};
    return (
      <div className="space-y-6">
        <div className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-[#2563EB]">
              Platform Governance Scope
            </span>
            <h1 className="text-2xl font-bold text-[#0F172A] mt-1">
              FinView System Administration Overview
            </h1>
            <p className="text-sm text-slate-600 mt-1">
              Aggregated, non-confidential platform telemetry across registered banking tenants.
              Confidential financial ledgers remain strictly isolated per bank.
            </p>
          </div>
          <Link
            to="/system/admin"
            className="inline-flex items-center justify-center px-4 py-2 rounded-lg bg-[#16325C] text-white text-xs font-semibold hover:bg-[#0F2444] transition shrink-0"
          >
            Manage Users & Banks
          </Link>
        </div>

        {error && (
          <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
            {error}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <StatCard
            title="Registered Banks"
            value={adminData?.totalBanks ?? '—'}
            subtitle="Active institutional tenants"
            icon={<Building2 className="w-5 h-5 text-[#2563EB]" />}
          />
          <StatCard
            title="Total Operator Accounts"
            value={adminData?.totalUsers ?? '—'}
            subtitle="Bound via JWT bank lock"
            icon={<Users className="w-5 h-5 text-emerald-600" />}
          />
          <StatCard
            title="Platform Audit Events"
            value={adminData?.totalPlatformAuditEvents ?? '—'}
            subtitle="Authentication & governance trail"
            icon={<Activity className="w-5 h-5 text-amber-600" />}
          />
          <StatCard
            title="Confidential Ledger Access"
            value="BLOCKED (403)"
            subtitle="Enforced for Admin role"
            icon={<ShieldAlert className="w-5 h-5 text-slate-700" />}
          />
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="bg-white border border-slate-200 rounded-xl p-5">
            <h2 className="text-sm font-bold text-[#0F172A] mb-3">
              Institution Directory & User Counts
            </h2>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-slate-200 text-slate-500 uppercase">
                    <th className="py-2 pr-3">Bank Code</th>
                    <th className="py-2 pr-3">Institution Name</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 text-right">Users</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {banks.map((b: any) => (
                    <tr key={b.bankId}>
                      <td className="py-2.5 pr-3 font-mono font-semibold text-slate-900">
                        {b.bankCode || b.bankId}
                      </td>
                      <td className="py-2.5 pr-3 text-slate-700">{b.bankName}</td>
                      <td className="py-2.5 pr-3">
                        <span className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 font-medium">
                          {b.status || 'ACTIVE'}
                        </span>
                      </td>
                      <td className="py-2.5 text-right font-semibold text-slate-900">
                        {b.userCount}
                      </td>
                    </tr>
                  ))}
                  {banks.length === 0 && (
                    <tr>
                      <td colSpan={4} className="py-4 text-center text-slate-400">
                        Loading institutional summary...
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-5">
            <h2 className="text-sm font-bold text-[#0F172A] mb-3">Role Distribution</h2>
            <div className="space-y-2.5">
              {Object.entries(roleCounts).map(([roleKey, count]) => (
                <div
                  key={roleKey}
                  className="flex items-center justify-between px-3 py-2 rounded-lg bg-slate-50 border border-slate-100 text-xs"
                >
                  <span className="font-semibold text-slate-800">{roleKey}</span>
                  <span className="font-mono font-bold text-[#16325C]">{String(count)}</span>
                </div>
              ))}
              {Object.keys(roleCounts).length === 0 && (
                <div className="text-xs text-slate-400 py-4 text-center">No role counts loaded.</div>
              )}
            </div>
          </div>
        </div>
      </div>
    );
  }

  const liq = data?.liquidity || {};
  const intent = data?.intentSecurity || {};
  const twin = data?.digitalTwin || {};
  const cb = data?.crossBorder || {};
  const plat = data?.platform || {};
  const isManager = session.role === 'MANAGER';

  const moduleActivityChart = [
    { name: 'Intent Security', total: intent.totalAssessments ?? 0, flagged: intent.highRiskCount ?? 0 },
    { name: 'Liquidity', total: liq.branchCount ?? 0, flagged: liq.breaches ?? 0 },
    { name: 'Digital Twin', total: twin.totalNegotiations ?? 0, flagged: twin.openNegotiations ?? 0 },
    { name: 'Cross-Border', total: cb.transactionCount ?? 0, flagged: cb.pendingRiskReviews ?? 0 },
  ];

  return (
    <div className="space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col md:flex-row md:items-center md:justify-between gap-4 shadow-xs">
        <div>
          <div className="flex items-center gap-2 text-xs font-semibold text-[#B45309] uppercase tracking-wider">
            <Building2 className="w-3.5 h-3.5" />
            <span>
              {session.bankName} ({session.bankId})
            </span>
          </div>
          <h1 className="text-2xl font-bold text-[#0F172A] mt-1">
            {isManager ? 'FinView Executive Monitoring Overview' : 'FinView Executive Intelligence Overview'}
          </h1>
          <p className="text-sm text-slate-600 mt-1">
            {isManager
              ? `Read-only executive overview across all four decision engines for ${session.bankName}.`
              : <>Live institutional KPIs aggregated strictly for <strong>{session.bankName}</strong> across all four decision engines.</>}
          </p>
        </div>
        {isManager && (
          <span className="inline-flex items-center px-3 py-1.5 rounded-lg bg-amber-50 border border-amber-200 text-xs font-semibold text-[#9A4D1A] shrink-0">
            Executive Read-Only Mode
          </span>
        )}
      </div>

      {error && (
        <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {error}
        </div>
      )}

      {/* Four Intelligence Engine Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <ModuleSummaryCard
          title="Intent Security"
          to="/intelligence/intent"
          allowed={['FRAUD_ANALYST', 'MANAGER', 'AUDITOR'].includes(session.role)}
          isManager={isManager}
          icon={<ShieldAlert className="w-5 h-5 text-[#B45309]" />}
          metrics={[
            { label: 'Assessments', value: `${intent.totalAssessments ?? 0}` },
            {
              label: 'High-Risk Flagged',
              value: `${intent.highRiskCount ?? 0}`,
              danger: (intent.highRiskCount ?? 0) > 0,
            },
            { label: 'Pending Reviews', value: `${intent.pendingVerificationCount ?? 0}` },
          ]}
        />

        <ModuleSummaryCard
          title="Liquidity Optimization"
          to="/intelligence/liquidity"
          allowed={['TREASURY_OFFICER', 'MANAGER', 'AUDITOR'].includes(session.role)}
          isManager={isManager}
          icon={<Wallet className="w-5 h-5 text-[#0F172A]" />}
          metrics={[
            { label: 'Total Cash', value: `$${fmtCurrency(liq.totalCash)}` },
            { label: 'Min Reserve Req', value: `$${fmtCurrency(liq.totalMinimumLiquidity)}` },
            { label: 'Branches Tracked', value: `${liq.branchCount ?? 0}` },
            { label: 'Reserve Breaches', value: `${liq.breaches ?? 0}`, danger: (liq.breaches ?? 0) > 0 },
          ]}
        />

        <ModuleSummaryCard
          title="Financial Digital Twin"
          to="/intelligence/digital-twin"
          allowed={['FINANCIAL_ANALYST', 'MANAGER', 'AUDITOR', 'CUSTOMER'].includes(session.role)}
          isManager={isManager}
          icon={<Cpu className="w-5 h-5 text-emerald-700" />}
          metrics={[
            { label: 'Customers Modeled', value: `${twin.customerCount ?? 0}` },
            { label: 'Negotiations Total', value: `${twin.totalNegotiations ?? 0}` },
            { label: 'Open Negotiations', value: `${twin.openNegotiations ?? 0}` },
          ]}
        />

        <ModuleSummaryCard
          title="Cross-Border Payments"
          to="/intelligence/cross-border"
          allowed={['PAYMENT_FX_OFFICER', 'MANAGER', 'AUDITOR'].includes(session.role)}
          isManager={isManager}
          icon={<ArrowLeftRight className="w-5 h-5 text-[#B45309]" />}
          metrics={[
            { label: 'FX Transactions', value: `${cb.transactionCount ?? 0}` },
            { label: 'Volume (INR)', value: fmtCurrency(cb.totalPrincipalInr) },
            {
              label: 'Pending Risk Reviews',
              value: `${cb.pendingRiskReviews ?? 0}`,
              danger: (cb.pendingRiskReviews ?? 0) > 0,
            },
          ]}
        />
      </div>

      {/* Executive Analytical Chart for Manager */}
      {isManager && (
        <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-sm font-bold text-[#0F172A]">
                Cross-Module Activity & Risk Exceptions
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                High-level operational volume vs. flagged items across all four intelligence engines
              </p>
            </div>
          </div>
          <div className="h-64 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={moduleActivityChart} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                <XAxis dataKey="name" tick={{ fontSize: 12, fill: '#475569' }} />
                <YAxis tick={{ fontSize: 12, fill: '#475569' }} allowDecimals={false} />
                <Tooltip
                  contentStyle={{
                    borderRadius: '8px',
                    border: '1px solid #E2E8F0',
                    fontSize: '12px',
                  }}
                />
                <Bar dataKey="total" name="Total Tracked" fill="#0F172A" radius={[4, 4, 0, 0]} />
                <Bar dataKey="flagged" name="Flagged / Open" fill="#B45309" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

    </div>
  );
}

function StatCard({
  title,
  value,
  subtitle,
  icon,
}: {
  title: string;
  value: string | number;
  subtitle: string;
  icon: React.ReactNode;
}) {
  return (
    <div className="bg-white border border-slate-200 rounded-xl p-5">
      <div className="flex items-center justify-between mb-2">
        <span className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
          {title}
        </span>
        {icon}
      </div>
      <div className="text-2xl font-bold text-[#0F172A]">{value}</div>
      <div className="text-xs text-slate-500 mt-1">{subtitle}</div>
    </div>
  );
}

function ModuleSummaryCard({
  title,
  to,
  allowed,
  isManager,
  icon,
  metrics,
}: {
  title: string;
  to: string;
  allowed: boolean;
  isManager?: boolean;
  icon: React.ReactNode;
  metrics: { label: string; value: string; danger?: boolean }[];
}) {
  return (
    <div className="bg-white border border-slate-200 hover:border-[#B45309]/40 hover:shadow-sm rounded-xl p-5 flex flex-col justify-between transition-all">
      <div>
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2">
            {icon}
            <h3 className="text-sm font-bold text-[#0F172A]">{title}</h3>
          </div>
          {allowed && (
            <Link to={to} className="text-xs font-semibold text-[#B45309] hover:text-[#9A4D1A] hover:underline">
              {isManager ? 'Overview →' : 'Open →'}
            </Link>
          )}
        </div>
        <div className="space-y-2">
          {metrics.map((m) => (
            <div key={m.label} className="flex items-center justify-between text-xs">
              <span className="text-slate-500">{m.label}</span>
              <span
                className={`font-mono font-semibold ${
                  m.danger ? 'text-red-600' : 'text-slate-900'
                }`}
              >
                {m.value}
              </span>
            </div>
          ))}
        </div>
      </div>
      {!allowed && (
        <div className="mt-4 pt-3 border-t border-slate-100 text-[11px] text-slate-400">
          Direct module workspace restricted for your role
        </div>
      )}
    </div>
  );
}
