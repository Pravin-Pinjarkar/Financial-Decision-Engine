import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeftRight,
  ArrowRight,
  Cpu,
  CreditCard,
  Globe2,
  Landmark,
  Layers,
  Lock,
  Menu,
  ShieldCheck,
  TrendingUp,
  UserCheck,
  Wallet,
  X,
} from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { usePageMeta } from '@/lib/usePageMeta';

const MODULES = [
  {
    id: 'liquidity',
    title: 'Liquidity Optimization',
    description:
      'Optimize institutional liquidity through intelligent allocation, cash-flow analysis, and constraint-based financial decisions.',
    icon: Wallet,
    metric: 'Constraint-Based Allocation',
  },
  {
    id: 'intent',
    title: 'Intent Security',
    description:
      'Analyze transaction intent, behavioral baselines, and anomaly deviations to detect risky financial activity.',
    icon: ShieldCheck,
    metric: 'Behavioral Risk Scoring',
  },
  {
    id: 'digital-twin',
    title: 'Financial Digital Twin',
    description:
      'Simulate financial profiles, repayment capacity, stress indicators, and goal-oriented what-if scenarios.',
    icon: Cpu,
    metric: 'Dynamic Profile Simulation',
  },
  {
    id: 'cross-border',
    title: 'Cross-Border Payments',
    description:
      'Evaluate international payment corridors, FX spreads, transfer fees, and transaction risk thresholds.',
    icon: Globe2,
    metric: 'FX Corridor Intelligence',
  },
];

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'Ingest Financial Data',
    desc: 'Capture multi-bank liquidity, customer profiles, and payment instructions.',
  },
  {
    step: '02',
    title: 'Evaluate Intent & Risk',
    desc: 'Score behavioral baselines, KYC status, and corridor compliance rules.',
  },
  {
    step: '03',
    title: 'Optimize Allocation',
    desc: 'Solve branch liquidity and payment routing constraints in real time.',
  },
  {
    step: '04',
    title: 'Governance Review',
    desc: 'Route explainable recommendations for role-based officer approval.',
  },
  {
    step: '05',
    title: 'Monitor & Simulate',
    desc: 'Track live WebSocket alerts and run Digital Twin what-if scenarios.',
  },
];

const GOVERNANCE_ITEMS = [
  {
    title: 'Role-Based Access Control',
    desc: 'Strict permission boundaries across Fraud Analyst, Treasury Officer, Financial Analyst, Payment/FX Officer, Manager, Auditor, Customer, and Admin roles.',
    icon: UserCheck,
  },
  {
    title: 'Multi-Tenant Bank Isolation',
    desc: 'Institution-scoped security context ensures banks and customers can only access authorized records.',
    icon: Lock,
  },
  {
    title: 'Compliance Decision Support',
    desc: 'Explainable recommendations with human-in-the-loop approval, modification, and rejection workflows.',
    icon: ShieldCheck,
  },
];

export default function LandingPage() {
  const { session } = useAuth();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [policyModal, setPolicyModal] = useState<'privacy' | 'terms' | 'security' | null>(null);

  usePageMeta({
    title: 'FINVIEW – Financial Decision Intelligence Platform',
    description:
      'FINVIEW is an institutional financial decision intelligence platform integrating linear liquidity optimization, intent-based payment security, customer financial digital twins with loan restructuring, and cross-border payment routing.',
    canonicalPath: '/',
    noindex: false,
  });

  useEffect(() => {
    const nodes = document.querySelectorAll('.finview-reveal');
    if (!nodes.length) return;
    if (typeof IntersectionObserver === 'undefined') {
      nodes.forEach((n) => n.classList.add('is-visible'));
      return;
    }
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12 },
    );
    nodes.forEach((node) => observer.observe(node));
    return () => observer.disconnect();
  }, []);

  const scrollToSection = (id: string) => {
    setMobileMenuOpen(false);
    const el = document.getElementById(id);
    if (el) {
      el.scrollIntoView({ behavior: 'smooth' });
    }
  };

  return (
    <div id="home" className="min-h-screen bg-[#101827] text-[#F5F5F3] overflow-x-hidden">
      {/* ════════════ STICKY TRANSLUCENT HEADER ════════════ */}
      <header className="sticky top-0 z-50 border-b border-slate-800/80 bg-[#101827]/85 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between gap-4">
          <Link to="/" className="flex items-center gap-3 shrink-0">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-[#D69A65] to-[#B87333] flex items-center justify-center shadow-md ring-1 ring-amber-200/20">
              <Landmark className="w-5 h-5 text-white" />
            </div>
            <div>
              <div className="text-base font-bold tracking-tight text-white leading-none">FINVIEW</div>
              <div className="text-[11px] text-[#A7B0BE] mt-0.5">Financial Decision Engine</div>
            </div>
          </Link>

          {/* Desktop Navigation */}
          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-[#A7B0BE]">
            <button type="button" onClick={() => scrollToSection('home')} className="finview-nav-link hover:text-white transition cursor-pointer">
              Home
            </button>
            <button type="button" onClick={() => scrollToSection('features')} className="finview-nav-link hover:text-white transition cursor-pointer">
              Features
            </button>
            <button type="button" onClick={() => scrollToSection('solutions')} className="finview-nav-link hover:text-white transition cursor-pointer">
              Solutions
            </button>
            <button type="button" onClick={() => scrollToSection('about')} className="finview-nav-link hover:text-white transition cursor-pointer">
              About
            </button>
          </nav>

          {/* Desktop Auth CTAs */}
          <div className="hidden md:flex items-center gap-3">
            {session ? (
              <Link
                to="/dashboard"
                className="finview-copper-btn px-4 py-2 rounded-lg bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-md hover:brightness-110 transition"
              >
                Open Dashboard
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  className="px-4 py-2 rounded-lg bg-[#172033] hover:bg-[#273449] text-white text-sm font-semibold border border-slate-700 transition"
                >
                  Login
                </Link>
                <Link
                  to="/register"
                  className="finview-copper-btn px-4 py-2 rounded-lg bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-md hover:brightness-110 transition"
                >
                  Sign Up
                </Link>
              </>
            )}
          </div>

          {/* Mobile Menu Toggle */}
          <button
            type="button"
            onClick={() => setMobileMenuOpen((prev) => !prev)}
            className="md:hidden p-2 rounded-lg border border-slate-700 text-slate-200 hover:bg-[#172033]"
            aria-label="Toggle navigation menu"
          >
            {mobileMenuOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <div className="md:hidden border-t border-slate-800 bg-[#101827] px-4 py-4 space-y-3 text-sm">
            <button type="button" onClick={() => scrollToSection('home')} className="block w-full text-left py-1.5 text-[#A7B0BE] hover:text-white">
              Home
            </button>
            <button type="button" onClick={() => scrollToSection('features')} className="block w-full text-left py-1.5 text-[#A7B0BE] hover:text-white">
              Features
            </button>
            <button type="button" onClick={() => scrollToSection('solutions')} className="block w-full text-left py-1.5 text-[#A7B0BE] hover:text-white">
              Solutions
            </button>
            <button type="button" onClick={() => scrollToSection('about')} className="block w-full text-left py-1.5 text-[#A7B0BE] hover:text-white">
              About
            </button>
            <div className="pt-2 flex flex-col gap-2">
              <Link
                to="/login"
                className="w-full text-center py-2.5 rounded-lg bg-[#172033] border border-slate-700 text-white font-semibold"
              >
                Login
              </Link>
              <Link
                to="/register"
                className="w-full text-center py-2.5 rounded-lg bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white font-semibold"
              >
                Sign Up
              </Link>
            </div>
          </div>
        )}
      </header>

      {/* ════════════ CINEMATIC HERO SECTION ════════════ */}
      <section
        className="relative overflow-hidden border-b border-slate-800/80"
        style={{
          backgroundImage:
            'radial-gradient(circle at 75% 25%, rgba(184, 115, 51, 0.24), transparent 50%), radial-gradient(circle at 18% 80%, rgba(214, 154, 101, 0.12), transparent 45%), linear-gradient(155deg, #101827 0%, #172033 55%, #273449 100%)',
        }}
      >
        <div className="finview-hero-ambient pointer-events-none absolute inset-0" aria-hidden="true" />
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-16 lg:py-24 grid grid-cols-1 lg:grid-cols-12 gap-12 items-center relative z-10">
          <div className="lg:col-span-6 space-y-6 relative z-10">
            <h1 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white leading-[1.12]">
              Intelligent Financial Decisions.{' '}
              <span className="bg-gradient-to-r from-[#D69A65] to-[#B87333] bg-clip-text text-transparent">
                Optimized Banking.
              </span>
            </h1>

            <p className="text-base sm:text-lg text-[#A7B0BE] leading-relaxed max-w-xl">
              Real-time FX route optimization, historical transaction risk intelligence, liquidity optimization, and financial digital twins in one unified banking platform.
            </p>

            <div className="flex flex-col sm:flex-row gap-3.5 pt-2">
              <Link
                to="/register"
                className="finview-copper-btn inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-xl bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-lg hover:brightness-110 transition"
              >
                <span>Get Started</span>
                <ArrowRight className="w-4 h-4" />
              </Link>
              <button
                type="button"
                onClick={() => scrollToSection('features')}
                className="inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-xl bg-[#172033]/90 hover:bg-[#273449] border border-slate-700 text-white text-sm font-semibold transition cursor-pointer"
              >
                <span>Explore Platform</span>
              </button>
            </div>
          </div>

          {/* 3D Hero Banking Visual */}
          <div className="lg:col-span-6 flex items-center justify-center relative pointer-events-none select-none min-h-[380px]">
            <div className="finview-3d-stage" style={{ width: '360px', height: '360px' }} aria-hidden="true">
              <div className="finview-glass-lattice" />
              <div className="finview-login-globe" style={{ width: '250px', height: '250px' }}>
                <div className="finview-login-ring-1" />
                <div className="finview-login-ring-2" />
                <div className="finview-login-ring-3" />
                <div className="finview-login-core">
                  <Landmark className="w-10 h-10 text-[#FDE68A]" />
                </div>
              </div>

              <div className="finview-3d-coin absolute -top-2 right-12">₹</div>
              <div className="finview-currency-orb finview-currency-orb-inr">₹</div>
              <div className="finview-currency-orb finview-currency-orb-usd">$</div>
              <div className="finview-currency-orb finview-currency-float-eur top-1/2 -left-4">€</div>
              <div className="finview-currency-orb finview-currency-float-gbp top-20 -right-3">£</div>

              <div className="finview-shield-badge">
                <ShieldCheck className="w-5 h-5" />
              </div>

              <div className="finview-floating-card absolute -bottom-3 -left-5 rounded-xl px-3.5 py-2.5 w-48 text-left">
                <div className="flex items-center justify-between text-[10px] text-[#D69A65] font-semibold mb-1.5">
                  <span className="inline-flex items-center gap-1">
                    <CreditCard className="w-3 h-3" />
                    FINVIEW TREASURY
                  </span>
                  <ArrowLeftRight className="w-3 h-3 text-emerald-400" />
                </div>
                <div className="flex items-end gap-1.5 h-8 pt-1">
                  <span className="finview-chart-bar w-2.5 h-4 rounded-sm bg-[#B87333]/80" />
                  <span className="finview-chart-bar finview-chart-bar-2 w-2.5 h-6 rounded-sm bg-[#D69A65]" />
                  <span className="finview-chart-bar finview-chart-bar-3 w-2.5 h-5 rounded-sm bg-[#B87333]/85" />
                  <span className="finview-chart-bar finview-chart-bar-4 w-2.5 h-7 rounded-sm bg-[#FDE68A]" />
                  <span className="finview-chart-bar finview-chart-bar-5 w-2.5 h-6 rounded-sm bg-emerald-400/90" />
                  <span className="ml-auto text-[10px] font-mono font-bold text-emerald-400">+99.4%</span>
                </div>
              </div>

              <span className="finview-data-particle finview-particle-1" />
              <span className="finview-data-particle finview-particle-2" />
            </div>
          </div>
        </div>
      </section>

      {/* ════════════ PLATFORM OVERVIEW (4 MODULES) ════════════ */}
      <section id="features" className="py-16 lg:py-24 bg-[#101827] border-b border-slate-800/80">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-12">
            <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
              Platform Architecture
            </span>
            <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
              One Platform. Four Intelligent Financial Modules.
            </h2>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
            {MODULES.map((mod, idx) => {
              const Icon = mod.icon;
              return (
                <div
                  key={mod.id}
                  style={{ transitionDelay: `${idx * 75}ms` }}
                  className="finview-reveal finview-tilt-card group rounded-2xl border border-slate-800 bg-[#172033]/85 p-6 flex flex-col justify-between"
                >
                  <div>
                    <div className="w-11 h-11 rounded-xl bg-gradient-to-br from-[#B87333]/25 to-[#D69A65]/10 border border-[#D69A65]/30 flex items-center justify-center mb-5 group-hover:scale-105 transition">
                      <Icon className="w-5 h-5 text-[#D69A65]" />
                    </div>
                    <h3 className="text-lg font-bold text-white mb-2.5">{mod.title}</h3>
                    <p className="text-sm text-[#A7B0BE] leading-relaxed">{mod.description}</p>
                  </div>
                  <div className="mt-6 pt-4 border-t border-slate-800 text-[11px] font-semibold uppercase tracking-wider text-[#D69A65]">
                    {mod.metric}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* ════════════ HOW FINVIEW WORKS (5-STEP TIMELINE) ════════════ */}
      <section id="solutions" className="py-16 lg:py-24 bg-[#172033]/60 border-b border-slate-800/80">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-12">
            <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
              Decision Pipeline
            </span>
            <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
              How FinView Works
            </h2>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-5 gap-4">
            {WORKFLOW_STEPS.map((item, idx) => (
              <div
                key={item.step}
                style={{ transitionDelay: `${idx * 70}ms` }}
                className="finview-reveal finview-tilt-card rounded-2xl border border-slate-800 bg-[#101827] p-5 relative"
              >
                <div className="text-xs font-mono font-bold text-[#D69A65] mb-2">STEP {item.step}</div>
                <h3 className="text-sm font-bold text-white mb-1.5">{item.title}</h3>
                <p className="text-xs text-[#A7B0BE] leading-relaxed">{item.desc}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ════════════ SECURITY & GOVERNANCE ════════════ */}
      <section id="about" className="py-16 lg:py-24 bg-[#101827] border-b border-slate-800/80">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-12">
            <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
              Governance &amp; Controls
            </span>
            <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
              Built for Intelligent Financial Governance.
            </h2>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {GOVERNANCE_ITEMS.map((item, idx) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.title}
                  style={{ transitionDelay: `${idx * 70}ms` }}
                  className="finview-reveal finview-tilt-card rounded-2xl border border-slate-800 bg-[#172033]/75 p-6"
                >
                  <div className="flex items-center gap-3 mb-3">
                    <div className="w-9 h-9 rounded-lg bg-[#B87333]/20 border border-[#D69A65]/30 flex items-center justify-center">
                      <Icon className="w-4 h-4 text-[#D69A65]" />
                    </div>
                    <h3 className="text-base font-bold text-white">{item.title}</h3>
                  </div>
                  <p className="text-sm text-[#A7B0BE] leading-relaxed">{item.desc}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* ════════════ FINAL CTA SECTION ════════════ */}
      <section
        className="py-16 lg:py-20 border-b border-slate-800/80"
        style={{
          backgroundImage:
            'radial-gradient(circle at 50% 50%, rgba(184, 115, 51, 0.2), transparent 65%), linear-gradient(180deg, #172033 0%, #101827 100%)',
        }}
      >
        <div className="max-w-3xl mx-auto px-4 sm:px-6 text-center space-y-5">
          <h2 className="text-2xl sm:text-4xl font-bold text-white">
            Make Every Financial Decision Smarter.
          </h2>
          <p className="text-sm sm:text-base text-[#A7B0BE]">
            Experience intelligent liquidity management, risk intelligence, and cross-border payment optimization.
          </p>
          <div className="flex flex-col sm:flex-row items-center justify-center gap-3.5 pt-2">
            <Link
              to="/register"
              className="w-full sm:w-auto px-7 py-3 rounded-xl bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-lg hover:brightness-110 transition"
            >
              Sign Up
            </Link>
            <Link
              to="/login"
              className="w-full sm:w-auto px-7 py-3 rounded-xl bg-[#172033] hover:bg-[#273449] border border-slate-700 text-white text-sm font-semibold transition"
            >
              Login
            </Link>
          </div>
        </div>
      </section>

      {/* ════════════ FOOTER ════════════ */}
      <footer className="bg-[#0B111D] text-[#A7B0BE] pt-14 pb-10">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-8 pb-10 border-b border-slate-800/90">
            <div>
              <div className="flex items-center gap-2.5 mb-3">
                <div className="w-8 h-8 rounded-lg bg-gradient-to-br from-[#D69A65] to-[#B87333] flex items-center justify-center">
                  <Landmark className="w-4 h-4 text-white" />
                </div>
                <span className="text-base font-bold text-white tracking-tight">FINVIEW</span>
              </div>
              <p className="text-xs font-semibold text-[#D69A65] mb-2">Financial Decision Engine</p>
              <p className="text-xs leading-relaxed text-[#A7B0BE]">
                Unified institutional platform for liquidity optimization, intent security, digital twin simulation, and cross-border payment routing.
              </p>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Platform</h4>
              <ul className="space-y-2 text-xs">
                <li><button type="button" onClick={() => scrollToSection('features')} className="hover:text-[#D69A65] transition cursor-pointer">Liquidity Optimization</button></li>
                <li><button type="button" onClick={() => scrollToSection('features')} className="hover:text-[#D69A65] transition cursor-pointer">Intent Security</button></li>
                <li><button type="button" onClick={() => scrollToSection('features')} className="hover:text-[#D69A65] transition cursor-pointer">Financial Digital Twin</button></li>
                <li><button type="button" onClick={() => scrollToSection('features')} className="hover:text-[#D69A65] transition cursor-pointer">Cross-Border Payments</button></li>
              </ul>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Company</h4>
              <ul className="space-y-2 text-xs">
                <li><button type="button" onClick={() => scrollToSection('about')} className="hover:text-[#D69A65] transition cursor-pointer">About FinView</button></li>
                <li><button type="button" onClick={() => scrollToSection('features')} className="hover:text-[#D69A65] transition cursor-pointer">Platform Overview</button></li>
                <li><button type="button" onClick={() => scrollToSection('solutions')} className="hover:text-[#D69A65] transition cursor-pointer">How It Works</button></li>
              </ul>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Account</h4>
              <ul className="space-y-2 text-xs">
                <li><Link to="/login" className="hover:text-[#D69A65] transition">Sign In</Link></li>
                <li><Link to="/register" className="hover:text-[#D69A65] transition">Create Account</Link></li>
              </ul>
            </div>
          </div>

          <div className="pt-6 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-slate-400">
            <div className="flex flex-col sm:flex-row sm:items-center gap-1 sm:gap-3 text-center sm:text-left">
              <span>© 2026 FinView. All rights reserved.</span>
              <span className="hidden sm:inline text-slate-600">·</span>
              <span>
                Developed by <span className="text-[#D69A65] font-medium">FINVIEW Security Team</span> (<strong className="font-bold text-slate-200">Pravin Pinjarkar · Sakshi Tupe · Arnav Sowale · Sayali Wagh</strong>)
              </span>
            </div>
            <div className="flex items-center gap-5">
              <button type="button" onClick={() => setPolicyModal('privacy')} className="hover:text-[#D69A65] transition cursor-pointer">
                Privacy Policy
              </button>
              <button type="button" onClick={() => setPolicyModal('terms')} className="hover:text-[#D69A65] transition cursor-pointer">
                Terms of Use
              </button>
              <button type="button" onClick={() => setPolicyModal('security')} className="hover:text-[#D69A65] transition cursor-pointer">
                Security Information
              </button>
            </div>
          </div>
        </div>
      </footer>

      {policyModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl border border-slate-700 bg-[#172033] text-white p-6 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-[#D69A65] uppercase tracking-wider">
                {policyModal === 'privacy'
                  ? 'Privacy Policy'
                  : policyModal === 'terms'
                    ? 'Terms of Use'
                    : 'Security Information'}
              </h3>
              <button type="button" onClick={() => setPolicyModal(null)} className="text-slate-400 hover:text-white cursor-pointer">
                <X className="w-5 h-5" />
              </button>
            </div>
            <p className="text-xs text-[#A7B0BE] leading-relaxed">
              {policyModal === 'privacy' &&
                'FinView masks sensitive account numbers, routing numbers, and tax identifiers in payment records and isolates tenant data per institution.'}
              {policyModal === 'terms' &&
                'FinView is an institutional financial decision engine and sandbox demonstration platform. Simulated payments do not transfer real funds.'}
              {policyModal === 'security' &&
                'Access is protected by role-based authorization, two-factor verification (Email OTP / Face ID), and automatic 15-minute inactivity session locking.'}
            </p>
            <button
              type="button"
              onClick={() => setPolicyModal(null)}
              className="w-full py-2 rounded-lg bg-[#B87333] hover:bg-[#D69A65] text-white text-xs font-semibold cursor-pointer"
            >
              Close
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
