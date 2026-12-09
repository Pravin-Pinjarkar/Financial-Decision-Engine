import React, { useEffect, useState } from 'react';
import { Landmark, ShieldCheck } from 'lucide-react';

const INIT_MESSAGES = [
  'Initializing secure FinView workspace...',
  'Verifying corridor & compliance state...',
  'Synchronizing institutional risk & FX engines...',
];

export function BankingLoader({
  message,
  fullScreen = false,
  compact = false,
}: {
  message?: string;
  fullScreen?: boolean;
  compact?: boolean;
}) {
  const [msgIdx, setMsgIdx] = useState(0);

  useEffect(() => {
    if (message) return;
    const timer = window.setInterval(() => {
      setMsgIdx((prev) => (prev + 1) % INIT_MESSAGES.length);
    }, 1800);
    return () => window.clearInterval(timer);
  }, [message]);

  const activeMessage = message || INIT_MESSAGES[msgIdx];

  if (compact) {
    return (
      <div className="inline-flex items-center gap-3 py-2">
        <div className="finview-3d-mini-vault" aria-hidden="true">
          <div className="finview-3d-mini-ring" />
          <Landmark className="w-3.5 h-3.5 text-[#B45309] relative z-10" />
        </div>
        <span className="text-xs font-medium text-slate-600">{activeMessage}</span>
      </div>
    );
  }

  return (
    <div
      className={
        fullScreen
          ? 'fixed inset-0 z-[90] flex flex-col items-center justify-center bg-[#0F172A] text-white px-6'
          : 'w-full min-h-[260px] flex flex-col items-center justify-center rounded-2xl bg-[#0F172A] text-white p-8'
      }
      role="status"
      aria-live="polite"
    >
      <div className="finview-3d-scene mb-6" aria-hidden="true">
        <div className="finview-3d-orbit finview-3d-orbit-outer" />
        <div className="finview-3d-orbit finview-3d-orbit-inner" />
        <div className="finview-3d-vault-core">
          <Landmark className="w-7 h-7 text-[#FDE68A]" />
        </div>
      </div>

      <div className="flex items-center gap-2 mb-1.5">
        <span className="text-sm font-bold tracking-[0.2em] uppercase text-white">FINVIEW</span>
        <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-[#B45309]/30 text-[#FDE68A] border border-[#D99B66]/40">
          BANKING
        </span>
      </div>

      <p className="text-xs text-slate-300 text-center max-w-xs">{activeMessage}</p>

      <div className="mt-5 w-48 h-1 rounded-full bg-slate-800 overflow-hidden">
        <div className="h-full w-1/2 rounded-full bg-gradient-to-r from-[#B45309] via-[#D99B66] to-[#B45309] finview-loader-bar" />
      </div>

      <div className="mt-4 flex items-center gap-1.5 text-[11px] text-slate-400">
        <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
        <span>TLS 1.3 Encrypted Institutional Session</span>
      </div>
    </div>
  );
}

export function BankingSkeleton({ rows = 3 }: { rows?: number }) {
  return (
    <div className="space-y-3 animate-pulse">
      {Array.from({ length: rows }).map((_, i) => (
        <div
          key={i}
          className="rounded-xl border border-slate-200 bg-white p-4 flex items-center justify-between gap-4"
        >
          <div className="space-y-2 flex-1">
            <div className="h-3.5 w-1/3 rounded bg-slate-200" />
            <div className="h-3 w-2/3 rounded bg-slate-100" />
          </div>
          <div className="h-7 w-20 rounded-lg bg-slate-100" />
        </div>
      ))}
    </div>
  );
}
