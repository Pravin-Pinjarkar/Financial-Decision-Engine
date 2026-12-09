import React from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from '@/context/AuthContext';
import { BankingProvider } from './features/banking/store';
import { CustomerPage } from './features/banking/customer-pages';
import { ManagerPage } from './features/banking/manager-pages';
import { CustomerOnboarding } from './features/banking/onboarding';
import { AppShell as DigitalTwinAppShell } from './components/banking/shell';

function ManagerRestricted({ isManager, children }: { isManager: boolean; children: React.ReactNode }) {
  if (isManager) {
    return (
      <div className="bg-white border border-red-200 rounded-xl p-8 text-center max-w-lg mx-auto mt-6">
        <h2 className="text-lg font-bold text-red-700">403 — Access Restricted</h2>
        <p className="text-sm text-slate-600 mt-2">
          Manager role has read-only access to the Financial Digital Twin Overview only. Operational case, negotiation, and simulation workflows are restricted.
        </p>
      </div>
    );
  }
  return <>{children}</>;
}

export default function DigitalTwinModule() {
  const { session } = useAuth();
  const isCustomer = session?.role === 'CUSTOMER';
  const isManager = session?.role === 'MANAGER';
  const defaultRoute = isCustomer ? 'customer/dashboard' : 'credit-manager/dashboard';

  return (
    <BankingProvider key={`${session?.userId || 'anon'}:${session?.bankId || 'none'}`}>
      <Routes>
        <Route index element={<Navigate to={defaultRoute} replace />} />

        {/* Customer Workspace */}
        <Route path="customer/dashboard" element={<ManagerRestricted isManager={isManager}><CustomerPage page="dashboard" /></ManagerRestricted>} />
        <Route
          path="customer/onboarding"
          element={
            <ManagerRestricted isManager={isManager}>
              <DigitalTwinAppShell role="customer">
                <CustomerOnboarding />
              </DigitalTwinAppShell>
            </ManagerRestricted>
          }
        />
        <Route path="customer/profile" element={<ManagerRestricted isManager={isManager}><CustomerPage page="profile" /></ManagerRestricted>} />
        <Route path="customer/digital-twin" element={<ManagerRestricted isManager={isManager}><CustomerPage page="digital-twin" /></ManagerRestricted>} />
        <Route path="customer/simulator" element={<ManagerRestricted isManager={isManager}><CustomerPage page="simulator" /></ManagerRestricted>} />
        <Route path="customer/repayment-request" element={<ManagerRestricted isManager={isManager}><CustomerPage page="repayment-request" /></ManagerRestricted>} />
        <Route path="customer/requests" element={<ManagerRestricted isManager={isManager}><CustomerPage page="requests" /></ManagerRestricted>} />
        <Route path="customer/requests/:id" element={<ManagerRestricted isManager={isManager}><CustomerPage page="request-detail" /></ManagerRestricted>} />
        <Route path="customer/requests/:id/proposal" element={<ManagerRestricted isManager={isManager}><CustomerPage page="proposal" /></ManagerRestricted>} />
        <Route path="customer/requests/:id/conversation" element={<ManagerRestricted isManager={isManager}><CustomerPage page="conversation" /></ManagerRestricted>} />
        <Route path="customer/history" element={<ManagerRestricted isManager={isManager}><CustomerPage page="history" /></ManagerRestricted>} />

        {/* Credit Manager / Analyst Workspace */}
        <Route path="credit-manager/dashboard" element={<ManagerPage page="dashboard" />} />
        <Route path="credit-manager/requests" element={<ManagerRestricted isManager={isManager}><ManagerPage page="requests" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id" element={<ManagerRestricted isManager={isManager}><ManagerPage page="case" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/digital-twin" element={<ManagerRestricted isManager={isManager}><ManagerPage page="digital-twin" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/simulation" element={<ManagerRestricted isManager={isManager}><ManagerPage page="simulation" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/scenarios" element={<ManagerRestricted isManager={isManager}><ManagerPage page="scenarios" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/repayment-plans" element={<ManagerRestricted isManager={isManager}><ManagerPage page="plans" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/repayment-history" element={<ManagerRestricted isManager={isManager}><ManagerPage page="repayment-history" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/review" element={<ManagerRestricted isManager={isManager}><ManagerPage page="review" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/conversation" element={<ManagerRestricted isManager={isManager}><ManagerPage page="conversation" /></ManagerRestricted>} />
        <Route path="credit-manager/requests/:id/history" element={<ManagerRestricted isManager={isManager}><ManagerPage page="history" /></ManagerRestricted>} />
        <Route path="credit-manager/history" element={<ManagerRestricted isManager={isManager}><ManagerPage page="history" /></ManagerRestricted>} />

        <Route path="*" element={<Navigate to={defaultRoute} replace />} />
      </Routes>
    </BankingProvider>
  );
}

