import React, { useState, useEffect, useCallback } from "react";
import { useAuth } from "@/context/AuthContext";
import "./CrossBorderDashboard.css";
import { cbFetch as fetch } from "./cbFetch";
import { Header } from "./components/Header";
import { DashboardView } from "./components/DashboardView";
import { CrossBorderPaymentView } from "./components/CrossBorderPaymentView";
import { RiskManagementView } from "./components/RiskManagementView";
import { TransactionHistoryView } from "./components/TransactionHistoryView";
import { SettingsView } from "./components/SettingsView";
import RecommendationsPage from "@/pages/RecommendationsPage";

import { apiUrl } from "@/lib/apiConfig";

const API_BASE_URL = apiUrl("/api/cross-border");

export default function CrossBorderDashboard() {
  const { session } = useAuth();
  const isManager = session?.role === "MANAGER";
  const isPaymentOfficer = session?.role === "PAYMENT_FX_OFFICER";

  // Navigation State: "dashboard" | "payments" | "risks" | "history" | "settings"
  const [activeTab, setActiveTab] = useState("dashboard");
  const [mobileOpen, setMobileOpen] = useState(false);

  // Global Backend Data State
  const [transactions, setTransactions] = useState([]);
  const [txLoading, setTxLoading] = useState(false);
  const [risks, setRisks] = useState([]);
  const [riskLoading, setRiskLoading] = useState(false);
  const [riskError, setRiskError] = useState("");
  const [marketData, setMarketData] = useState(null);
  const [backendOnline, setBackendOnline] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [providerStatus, setProviderStatus] = useState(null);
  const [dashboardMetrics, setDashboardMetrics] = useState(null);

  // Fetch real data from backend
  const loadTransactions = useCallback(async (background = false) => {
    try {
      if (!background) setTxLoading(true);
      const res = await fetch(`${API_BASE_URL}/transactions`, {
        headers: background ? { "X-Finview-Background": "true" } : undefined,
      });
      if (res.ok) {
        const data = await res.json();
        setTransactions(Array.isArray(data) ? data : []);
      }
    } catch (err) {
      console.warn("Transactions fetch error:", err);
    } finally {
      if (!background) setTxLoading(false);
    }
  }, []);

  const loadRisks = useCallback(async (background = false) => {
    try {
      if (!background) setRiskLoading(true);
      setRiskError("");
      const reqInit = {
        headers: background ? { "X-Finview-Background": "true" } : undefined,
      };
      const res = await fetch(`${API_BASE_URL}/risk-assessments`, reqInit);
      if (res.ok) {
        const data = await res.json();
        setRisks(Array.isArray(data) ? data : []);
      } else {
        // Fallback to legacy risks
        const fallbackRes = await fetch(`${API_BASE_URL}/risks`, reqInit);
        if (fallbackRes.ok) {
          const fallbackData = await fallbackRes.json();
          setRisks(Array.isArray(fallbackData) ? fallbackData : []);
        } else {
          setRiskError(`Risk API error: ${res.statusText}`);
        }
      }
    } catch (err) {
      setRiskError("Unable to reach Risk Management service at " + API_BASE_URL);
    } finally {
      if (!background) setRiskLoading(false);
    }
  }, []);

  const loadMarket = useCallback(async () => {
    try {
      const res = await fetch(`${API_BASE_URL}/market`);
      if (res.ok) {
        const data = await res.json();
        setMarketData(data);
      }
    } catch (err) {
      console.warn("Market fetch error:", err);
    }
  }, []);

  const loadProviderStatus = useCallback(async (background = false) => {
    try {
      const res = await fetch(`${API_BASE_URL}/provider-status`, {
        headers: background ? { "X-Finview-Background": "true" } : undefined,
      });
      if (res.ok) {
        const data = await res.json();
        setProviderStatus(data);
      }
    } catch (err) {
      console.warn("Provider status fetch error:", err);
    }
  }, []);

  const loadDashboardMetrics = useCallback(async (background = false) => {
    try {
      const res = await fetch(`${API_BASE_URL}/dashboard-metrics`, {
        headers: background ? { "X-Finview-Background": "true" } : undefined,
      });
      if (res.ok) {
        const data = await res.json();
        setDashboardMetrics(data);
      }
    } catch (err) {
      console.warn("Dashboard metrics fetch error:", err);
    }
  }, []);

  const checkHealth = useCallback(async (background = false) => {
    try {
      const res = await fetch(`${API_BASE_URL}/health`, {
        headers: background ? { "X-Finview-Background": "true" } : undefined,
      });
      setBackendOnline(res.ok);
    } catch {
      setBackendOnline(false);
    }
  }, []);

  // Initial load
  useEffect(() => {
    checkHealth(false);
    loadTransactions(false);
    loadRisks(false);
    loadMarket();
    loadProviderStatus(false);
    loadDashboardMetrics(false);

    const onXbUpdated = () => {
      loadRisks(true);
      loadTransactions(true);
      loadDashboardMetrics(true);
    };
    window.addEventListener("finview:xb-updated", onXbUpdated);

    const interval = setInterval(() => {
      checkHealth(true);
      loadProviderStatus(true);
      loadRisks(true);
      loadTransactions(true);
      loadDashboardMetrics(true);
    }, 10000);
    return () => {
      clearInterval(interval);
      window.removeEventListener("finview:xb-updated", onXbUpdated);
    };
  }, [checkHealth, loadTransactions, loadRisks, loadMarket, loadProviderStatus, loadDashboardMetrics]);

  // Manual refresh handler
  const handleRefresh = async () => {
    setRefreshing(true);
    await Promise.all([
      checkHealth(),
      loadTransactions(),
      loadRisks(),
      loadMarket(),
      loadProviderStatus(),
      loadDashboardMetrics(),
    ]);
    setRefreshing(false);
  };

  // Called when a payment is created in CrossBorderPaymentView
  const handleTransactionCreated = (newTx) => {
    setTransactions((prev) => [newTx, ...prev]);
    loadTransactions();
    loadDashboardMetrics();
    loadRisks();
  };

  // Called when clearing ledger in Settings
  const handleClearLedger = () => {
    setTransactions([]);
    loadTransactions();
    loadDashboardMetrics();
    loadRisks();
  };

  return (
    <div className="cb-scope space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-2 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1.5">
          {[
            { id: "dashboard", label: "FX Overview" },
            { id: "payments", label: "Cross-Border Payment & Route Optimizer" },
            { id: "risks", label: "FX Risk Management" },
            { id: "history", label: "Transaction History" },
            ...(isPaymentOfficer ? [{ id: "recommendations", label: "Recommendations Center" }] : []),
          ]
            .filter((tab) => !isManager || tab.id === "dashboard")
            .map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
                  (isManager ? "dashboard" : activeTab) === tab.id
                    ? "bg-[#0F172A] text-white shadow-xs"
                    : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                }`}
              >
                {tab.label}
              </button>
            ))}
        </div>
      </div>

      <div className="main-wrapper" style={{ marginLeft: 0, width: "100%" }}>
        <Header
          activeTab={isManager ? "dashboard" : activeTab}
          onOpenMobile={() => setMobileOpen(true)}
          onNewPayment={isManager ? undefined : () => setActiveTab("payments")}
          backendOnline={backendOnline}
          marketData={marketData}
          onRefresh={handleRefresh}
          refreshing={refreshing}
          providerStatus={providerStatus}
        />

        <main className="main-content">
          {(isManager || activeTab === "dashboard") && (
            <DashboardView
              transactions={transactions}
              risks={risks}
              metrics={dashboardMetrics}
              providerStatus={providerStatus}
              loading={txLoading}
              readOnly={isManager}
              onNavigateTab={isManager ? undefined : setActiveTab}
              onViewTransaction={isManager ? undefined : () => setActiveTab("history")}
              onRefresh={handleRefresh}
            />
          )}

          {!isManager && activeTab === "payments" && (
            <CrossBorderPaymentView
              providerStatus={providerStatus}
              onTransactionCreated={handleTransactionCreated}
              onRiskUpdated={loadRisks}
              onNavigateTab={setActiveTab}
            />
          )}

          {!isManager && activeTab === "risks" && (
            <RiskManagementView
              risks={risks}
              transactions={transactions}
              loading={riskLoading}
              error={riskError}
              onRetry={loadRisks}
            />
          )}

          {!isManager && activeTab === "history" && (
            <TransactionHistoryView
              transactions={transactions}
              loading={txLoading}
              onRefresh={loadTransactions}
              onNavigateTab={setActiveTab}
            />
          )}

          {!isManager && isPaymentOfficer && activeTab === "recommendations" && (
            <RecommendationsPage
              moduleFilter="CROSS_BORDER"
              title="Cross-Border Recommendations Center"
              subtitle="Corridor risk & settlement recommendations — approval restricted to Payment / FX Officer."
            />
          )}
        </main>
      </div>
    </div>
  );
}
