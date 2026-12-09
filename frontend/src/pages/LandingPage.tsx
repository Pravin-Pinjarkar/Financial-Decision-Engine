import React, { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  ArrowLeftRight,
  ArrowRight,
  CheckCircle2,
  Cpu,
  CreditCard,
  Database,
  Globe2,
  GraduationCap,
  Layers,
  Lock,
  Menu,
  Server,
  ShieldCheck,
  TrendingUp,
  UserCheck,
  Users,
  Wallet,
  X,
} from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { usePageMeta } from '@/lib/usePageMeta';

export type LandingSectionKey =
  | 'home'
  | 'overview'
  | 'modules'
  | 'architecture'
  | 'technology'
  | 'team';

const ROUTE_SEO: Record<
  LandingSectionKey,
  { title: string; description: string; canonicalPath: string }
> = {
  home: {
    title: 'FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Explore FINVIEW, an academic fintech project integrating liquidity optimization, intent security, financial digital twins and cross-border payment intelligence.',
    canonicalPath: '/',
  },
  overview: {
    title: 'Project Overview | FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Problem statement, motivation, unified architecture, and academic significance of FINVIEW, developed as a 2026 fintech engineering prototype.',
    canonicalPath: '/overview',
  },
  modules: {
    title: 'Core Modules | FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Explore FINVIEW modules: Intent Security, HiGHS Liquidity Optimization, Financial Digital Twin simulation, and Cross-Border Payment intelligence.',
    canonicalPath: '/modules',
  },
  architecture: {
    title: 'System Architecture | FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Unified institutional pipeline connecting React, Spring Boot, MongoDB Atlas, WebSocket/STOMP, and the Python FastAPI HiGHS optimization service.',
    canonicalPath: '/architecture',
  },
  technology: {
    title: 'Technology Stack | FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Actual technologies powering FINVIEW: React 19, Vite, TypeScript, Tailwind CSS, Java 17, Spring Boot, Spring Security, JWT, MongoDB Atlas, Python, FastAPI, and HiGHS.',
    canonicalPath: '/technology',
  },
  team: {
    title: 'Project Team & Attribution | FINVIEW – Financial Decision Intelligence Platform',
    description:
      'Academic attribution for FINVIEW (2026) guided by Prof. Smita Mande with developers Sayali Wag, Pravin Pinjarkar, Arnav Sowale, and Sakshi Tupe.',
    canonicalPath: '/team',
  },
};

const MODULES = [
  {
    id: 'intent',
    title: 'Intent Security',
    description:
      'Evaluates transaction behavioral baselines, contextual signals, and anomaly deviations to identify potentially suspicious financial activity before settlement.',
    icon: ShieldCheck,
    metric: 'Behavioral Anomaly Detection',
  },
  {
    id: 'liquidity',
    title: 'Liquidity Optimization',
    description:
      'Models institutional liquidity allocation, branch constraints, and resource distribution using linear programming powered by the HiGHS optimization solver.',
    icon: Wallet,
    metric: 'HiGHS Linear Programming',
  },
  {
    id: 'digital-twin',
    title: 'Financial Digital Twin',
    description:
      'Provides structured financial profile modeling, cash-flow stress analysis, scenario simulation, and repayment decision-support workflows.',
    icon: Cpu,
    metric: 'Scenario Modelling & Simulation',
  },
  {
    id: 'cross-border',
    title: 'Cross-Border Payments',
    description:
      'Analyzes correspondent payment corridors, FX rate spreads, transfer fees, KYC/compliance rules, and transaction risk thresholds.',
    icon: Globe2,
    metric: 'Corridor & FX Risk Intelligence',
  },
];

const OVERVIEW_PILLARS = [
  {
    title: 'Problem Addressed',
    desc: 'Institutional treasury, fraud monitoring, customer risk profiling, and cross-border routing often operate in isolated tools without shared context.',
  },
  {
    title: 'Motivation & Objectives',
    desc: 'Unify optimization, behavioral risk analysis, and financial simulation under one role-isolated platform with explainable decision support.',
  },
  {
    title: 'Unified Architecture',
    desc: 'A single Spring Boot gateway coordinates React modules, MongoDB Atlas persistence, real-time STOMP alerts, and the Python HiGHS solver.',
  },
  {
    title: 'Academic Significance',
    desc: 'Developed in 2026 as an academic technical prototype demonstrating end-to-end full-stack fintech engineering and applied operations research.',
  },
];

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'Ingest Financial Data',
    desc: 'Capture multi-bank liquidity, customer financial profiles, and cross-border transfer instructions.',
  },
  {
    step: '02',
    title: 'Evaluate Risk & Intent',
    desc: 'Score behavioral intent, historical baselines, KYC status, and corridor compliance rules.',
  },
  {
    step: '03',
    title: 'Solve Constraints',
    desc: 'Execute HiGHS linear programming models and deterministic corridor routing calculations.',
  },
  {
    step: '04',
    title: 'Review & Approve',
    desc: 'Present explainable recommendations with role-based officer review and audit logging.',
  },
  {
    step: '05',
    title: 'Monitor & Simulate',
    desc: 'Track real-time WebSocket alerts and test what-if scenarios via the Financial Digital Twin.',
  },
];

const TECH_STACK = [
  {
    category: 'Frontend',
    icon: Layers,
    items: ['React 19', 'Vite 6', 'TypeScript & JavaScript', 'Tailwind CSS v4'],
  },
  {
    category: 'Backend & Security',
    icon: Server,
    items: ['Java 17', 'Spring Boot 3.5.5', 'Spring Security', 'Stateless JWT Auth'],
  },
  {
    category: 'Database & Real-Time',
    icon: Database,
    items: ['MongoDB Atlas', 'REST APIs', 'WebSocket / STOMP', 'SockJS Client'],
  },
  {
    category: 'Optimization Engine',
    icon: Cpu,
    items: ['Python 3.12', 'FastAPI', 'HiGHS (highspy)', 'Linear Programming'],
  },
];

const TEAM_MEMBERS = [
  { name: 'Sayali Wag', initials: 'SW' },
  { name: 'Pravin Pinjarkar', initials: 'PP' },
  { name: 'Arnav Sowale', initials: 'AS' },
  { name: 'Sakshi Tupe', initials: 'ST' },
];

const GOVERNANCE_ITEMS = [
  {
    title: 'Role-Based Access Control',
    desc: 'Strict permission separation across Fraud Analyst, Treasury Officer, Financial Analyst, Payment/FX Officer, Manager, Auditor, Customer, and Admin roles.',
    icon: UserCheck,
  },
  {
    title: 'Tenant & Bank Isolation',
    desc: 'Bank-scoped context enforcement ensures institutions and customers can only access authorized records.',
    icon: Lock,
  },
  {
    title: 'Explainable Decision Support',
    desc: 'Recommendations include rule-level explanations, historical baselines, and human-in-the-loop review workflows.',
    icon: TrendingUp,
  },
];

export default function LandingPage({
  initialSection = 'home',
}: {
  initialSection?: LandingSectionKey;
}) {
  const { session } = useAuth();
  const location = useLocation();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [policyModal, setPolicyModal] = useState<'privacy' | 'terms' | 'security' | null>(null);

  const seo = ROUTE_SEO[initialSection] || ROUTE_SEO.home;
  const canonicalUrl = `https://fview.website${seo.canonicalPath}`;

  usePageMeta({
    title: seo.title,
    description: seo.description,
    canonicalPath: seo.canonicalPath,
    noindex: false,
    jsonLd: {
      '@context': 'https://schema.org',
      '@graph': [
        {
          '@type': 'WebSite',
          name: 'FINVIEW',
          alternateName: 'FINVIEW – Financial Decision Intelligence Platform',
          url: 'https://fview.website/',
        },
        {
          '@type': 'WebPage',
          name: seo.title,
          url: canonicalUrl,
          inLanguage: 'en',
          description: seo.description,
        },
        {
          '@type': 'SoftwareApplication',
          name: 'FINVIEW – Financial Decision Intelligence Platform',
          applicationCategory: 'FinanceApplication',
          operatingSystem: 'Web',
          url: 'https://fview.website/',
          description:
            'Academic fintech prototype integrating liquidity optimization, intent security, financial digital twins, and cross-border payment intelligence.',
        },
      ],
    },
  });

  useEffect(() => {
    setMobileMenuOpen(false);
    if (initialSection && initialSection !== 'home') {
      const el = document.getElementById(initialSection);
      if (el) {
        window.setTimeout(() => el.scrollIntoView({ behavior: 'smooth' }), 60);
      }
    } else if (location.hash) {
      const id = location.hash.replace('#', '');
      const el = document.getElementById(id);
      if (el) {
        window.setTimeout(() => el.scrollIntoView({ behavior: 'smooth' }), 60);
      }
    } else {
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [initialSection, location.pathname, location.hash]);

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
      {/* ════════════ STICKY PROFESSIONAL HEADER ════════════ */}
      <header className="sticky top-0 z-50 border-b border-slate-800/80 bg-[#101827]/90 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between gap-4">
          <Link to="/" className="flex items-center gap-3 shrink-0">
            <img
              src="/finview-logo.jpg"
              alt="FINVIEW Logo"
              width={36}
              height={36}
              className="w-9 h-9 rounded-xl object-cover shadow-md ring-1 ring-amber-200/25"
            />
            <div>
              <div className="flex items-center gap-2">
                <span className="text-base font-bold tracking-tight text-white leading-none">
                  FINVIEW
                </span>
                <span className="hidden sm:inline-flex items-center px-2 py-0.5 rounded text-[10px] font-semibold uppercase tracking-wider bg-[#B87333]/20 text-[#D69A65] border border-[#D69A65]/30">
                  Academic Project
                </span>
              </div>
              <div className="text-[11px] text-[#A7B0BE] mt-0.5">
                Financial Decision Intelligence Platform
              </div>
            </div>
          </Link>

          {/* Desktop Navigation */}
          <nav
            aria-label="Primary navigation"
            className="hidden lg:flex items-center gap-5 text-sm font-medium text-[#A7B0BE]"
          >
            <Link to="/overview" className="finview-nav-link hover:text-white transition">
              Overview
            </Link>
            <Link to="/modules" className="finview-nav-link hover:text-white transition">
              Modules
            </Link>
            <Link to="/architecture" className="finview-nav-link hover:text-white transition">
              Architecture
            </Link>
            <Link to="/technology" className="finview-nav-link hover:text-white transition">
              Technology
            </Link>
            <Link to="/team" className="finview-nav-link hover:text-white transition">
              Project Team
            </Link>
            <button
              type="button"
              onClick={() => scrollToSection('about')}
              className="finview-nav-link hover:text-white transition cursor-pointer"
            >
              About
            </button>
          </nav>

          {/* Desktop Auth CTAs */}
          <div className="hidden lg:flex items-center gap-3">
            {session ? (
              <Link
                to="/dashboard"
                className="finview-copper-btn px-4 py-2 rounded-lg bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-md hover:brightness-110 transition"
              >
                Open Platform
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
                  Open Platform
                </Link>
              </>
            )}
          </div>

          {/* Mobile Menu Toggle */}
          <button
            type="button"
            onClick={() => setMobileMenuOpen((prev) => !prev)}
            className="lg:hidden p-2 rounded-lg border border-slate-700 text-slate-200 hover:bg-[#172033]"
            aria-label="Toggle navigation menu"
            aria-expanded={mobileMenuOpen}
          >
            {mobileMenuOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <nav
            aria-label="Mobile navigation"
            className="lg:hidden border-t border-slate-800 bg-[#101827] px-4 py-4 space-y-2.5 text-sm"
          >
            <Link to="/overview" className="block py-1.5 text-[#A7B0BE] hover:text-white">
              Overview
            </Link>
            <Link to="/modules" className="block py-1.5 text-[#A7B0BE] hover:text-white">
              Modules
            </Link>
            <Link to="/architecture" className="block py-1.5 text-[#A7B0BE] hover:text-white">
              Architecture
            </Link>
            <Link to="/technology" className="block py-1.5 text-[#A7B0BE] hover:text-white">
              Technology
            </Link>
            <Link to="/team" className="block py-1.5 text-[#A7B0BE] hover:text-white">
              Project Team
            </Link>
            <button
              type="button"
              onClick={() => scrollToSection('about')}
              className="block w-full text-left py-1.5 text-[#A7B0BE] hover:text-white"
            >
              About
            </button>
            <div className="pt-2 flex flex-col gap-2">
              {session ? (
                <Link
                  to="/dashboard"
                  className="w-full text-center py-2.5 rounded-lg bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white font-semibold"
                >
                  Open Platform
                </Link>
              ) : (
                <>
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
                    Open Platform
                  </Link>
                </>
              )}
            </div>
          </nav>
        )}
      </header>

      <main>
        {/* ════════════ HERO SECTION ════════════ */}
        <section
          className="relative overflow-hidden border-b border-slate-800/80"
          style={{
            backgroundImage:
              'radial-gradient(circle at 75% 25%, rgba(184, 115, 51, 0.22), transparent 50%), radial-gradient(circle at 18% 80%, rgba(214, 154, 101, 0.10), transparent 45%), linear-gradient(155deg, #101827 0%, #172033 55%, #273449 100%)',
          }}
        >
          <div className="finview-hero-ambient pointer-events-none absolute inset-0" aria-hidden="true" />
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-16 lg:py-24 grid grid-cols-1 lg:grid-cols-12 gap-12 items-center relative z-10">
            <div className="lg:col-span-6 space-y-6 relative z-10">
              <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#172033]/90 border border-[#D69A65]/30 text-xs font-medium text-[#D69A65]">
                <GraduationCap className="w-3.5 h-3.5" />
                <span>Academic Fintech Research Prototype · 2026</span>
              </div>

              <h1 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white leading-[1.12]">
                Intelligent Financial Decisions.{' '}
                <span className="bg-gradient-to-r from-[#D69A65] to-[#B87333] bg-clip-text text-transparent">
                  One Unified Platform.
                </span>
              </h1>

              <p className="text-base sm:text-lg text-[#A7B0BE] leading-relaxed max-w-xl">
                FINVIEW is an academic financial decision intelligence platform that integrates liquidity optimization, intent-based security, financial digital twins and cross-border payment intelligence into a unified institutional environment.
              </p>

              <div className="flex flex-col sm:flex-row gap-3.5 pt-2">
                <Link
                  to="/modules"
                  className="finview-copper-btn inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-xl bg-gradient-to-r from-[#B87333] to-[#D69A65] text-white text-sm font-semibold shadow-lg hover:brightness-110 transition"
                >
                  <span>Explore Platform</span>
                  <ArrowRight className="w-4 h-4" />
                </Link>
                <Link
                  to={session ? '/dashboard' : '/login'}
                  className="inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-xl bg-[#172033]/90 hover:bg-[#273449] border border-slate-700 text-white text-sm font-semibold transition"
                >
                  <span>{session ? 'Open Dashboard' : 'Login to Workspace'}</span>
                </Link>
              </div>
            </div>

            {/* 3D Hero Banking Visual */}
            <div className="lg:col-span-6 flex items-center justify-center relative pointer-events-none select-none min-h-[360px]">
              <div className="finview-3d-stage" style={{ width: '350px', height: '350px' }} aria-hidden="true">
                <div className="finview-glass-lattice" />
                <div className="finview-login-globe" style={{ width: '240px', height: '240px' }}>
                  <div className="finview-login-ring-1" />
                  <div className="finview-login-ring-2" />
                  <div className="finview-login-ring-3" />
                  <div className="finview-login-core">
                    <img
                      src="/finview-logo.jpg"
                      alt=""
                      className="w-12 h-12 rounded-xl object-cover shadow"
                    />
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
                      FINVIEW ENGINE
                    </span>
                    <ArrowLeftRight className="w-3 h-3 text-emerald-400" />
                  </div>
                  <div className="flex items-end gap-1.5 h-8 pt-1">
                    <span className="finview-chart-bar w-2.5 h-4 rounded-sm bg-[#B87333]/80" />
                    <span className="finview-chart-bar finview-chart-bar-2 w-2.5 h-6 rounded-sm bg-[#D69A65]" />
                    <span className="finview-chart-bar finview-chart-bar-3 w-2.5 h-5 rounded-sm bg-[#B87333]/85" />
                    <span className="finview-chart-bar finview-chart-bar-4 w-2.5 h-7 rounded-sm bg-[#FDE68A]" />
                    <span className="finview-chart-bar finview-chart-bar-5 w-2.5 h-6 rounded-sm bg-emerald-400/90" />
                  </div>
                </div>

                <span className="finview-data-particle finview-particle-1" />
                <span className="finview-data-particle finview-particle-2" />
              </div>
            </div>
          </div>
        </section>

        {/* ════════════ PROJECT OVERVIEW ════════════ */}
        <section id="overview" className="py-16 lg:py-20 bg-[#172033]/50 border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="max-w-3xl mb-10">
              <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                Project Overview
              </span>
              <h2 className="text-2xl sm:text-3xl font-bold text-white mt-2">
                Why FINVIEW Was Built
              </h2>
              <p className="text-sm sm:text-base text-[#A7B0BE] mt-3 leading-relaxed">
                FINVIEW is an academic prototype designed to unify treasury liquidity optimization, behavioral fraud screening, personal/institutional financial digital twins, and cross-border payment risk evaluation into a single cohesive decision engine.
              </p>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
              {OVERVIEW_PILLARS.map((item, idx) => (
                <div
                  key={item.title}
                  style={{ transitionDelay: `${idx * 65}ms` }}
                  className="finview-reveal rounded-2xl border border-slate-800 bg-[#101827] p-5"
                >
                  <h3 className="text-sm font-bold text-white mb-2">{item.title}</h3>
                  <p className="text-xs text-[#A7B0BE] leading-relaxed">{item.desc}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* ════════════ FOUR CORE MODULES ════════════ */}
        <section id="modules" className="py-16 lg:py-20 bg-[#101827] border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="text-center max-w-2xl mx-auto mb-12">
              <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                Core Modules
              </span>
              <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
                Four Integrated Financial Intelligence Modules
              </h2>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
              {MODULES.map((mod, idx) => {
                const Icon = mod.icon;
                return (
                  <article
                    key={mod.id}
                    style={{ transitionDelay: `${idx * 70}ms` }}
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
                  </article>
                );
              })}
            </div>
          </div>
        </section>

        {/* ════════════ ARCHITECTURE & DECISION PIPELINE ════════════ */}
        <section id="architecture" className="py-16 lg:py-20 bg-[#172033]/60 border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="text-center max-w-2xl mx-auto mb-12">
              <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                Unified Architecture
              </span>
              <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
                End-to-End Decision Pipeline
              </h2>
              <p className="text-sm text-[#A7B0BE] mt-2">
                React + Vite Frontend → Spring Boot Security &amp; Orchestration → MongoDB Atlas &amp; Python FastAPI HiGHS Solver
              </p>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-5 gap-4">
              {WORKFLOW_STEPS.map((item, idx) => (
                <div
                  key={item.step}
                  style={{ transitionDelay: `${idx * 65}ms` }}
                  className="finview-reveal finview-tilt-card rounded-2xl border border-slate-800 bg-[#101827] p-5 relative"
                >
                  <div className="text-xs font-mono font-bold text-[#D69A65] mb-2">
                    STEP {item.step}
                  </div>
                  <h3 className="text-sm font-bold text-white mb-1.5">{item.title}</h3>
                  <p className="text-xs text-[#A7B0BE] leading-relaxed">{item.desc}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* ════════════ TECHNOLOGY STACK ════════════ */}
        <section id="technology" className="py-16 lg:py-20 bg-[#101827] border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="text-center max-w-2xl mx-auto mb-12">
              <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                Technology Stack
              </span>
              <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
                Verified Engineering Foundation
              </h2>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
              {TECH_STACK.map((group, idx) => {
                const Icon = group.icon;
                return (
                  <div
                    key={group.category}
                    style={{ transitionDelay: `${idx * 65}ms` }}
                    className="finview-reveal rounded-2xl border border-slate-800 bg-[#172033]/75 p-6"
                  >
                    <div className="flex items-center gap-3 mb-4">
                      <div className="w-9 h-9 rounded-lg bg-[#B87333]/20 border border-[#D69A65]/30 flex items-center justify-center">
                        <Icon className="w-4 h-4 text-[#D69A65]" />
                      </div>
                      <h3 className="text-base font-bold text-white">{group.category}</h3>
                    </div>
                    <ul className="space-y-2 text-sm text-[#A7B0BE]">
                      {group.items.map((tech) => (
                        <li key={tech} className="flex items-center gap-2">
                          <CheckCircle2 className="w-3.5 h-3.5 text-[#D69A65] shrink-0" />
                          <span>{tech}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                );
              })}
            </div>
          </div>
        </section>

        {/* ════════════ ACADEMIC PROJECT ATTRIBUTION & TEAM ════════════ */}
        <section id="team" className="py-16 lg:py-20 bg-[#172033]/50 border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="rounded-3xl border border-slate-800 bg-[#101827] p-8 lg:p-10">
              <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
                <div className="lg:col-span-5 space-y-4">
                  <div className="inline-flex items-center gap-2 text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                    <Users className="w-4 h-4" />
                    <span>Academic Attribution</span>
                  </div>
                  <h2 className="text-2xl sm:text-3xl font-bold text-white">
                    FINVIEW — Financial Decision Intelligence Platform
                  </h2>
                  <p className="text-sm text-[#A7B0BE] leading-relaxed">
                    Vishwakarma Institute of Technology, Pune, Maharashtra, India.
                  </p>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-2">
                    <div className="rounded-xl border border-slate-800 bg-[#172033]/70 p-4">
                      <div className="text-[11px] uppercase tracking-wider text-slate-400">
                        Project Guide
                      </div>
                      <div className="text-sm font-bold text-white mt-1">Prof. Smita Mande</div>
                    </div>
                    <div className="rounded-xl border border-slate-800 bg-[#172033]/70 p-4">
                      <div className="text-[11px] uppercase tracking-wider text-slate-400">
                        Academic Project Year
                      </div>
                      <div className="text-sm font-bold text-[#D69A65] mt-1">2026</div>
                    </div>
                  </div>
                  <p className="text-xs text-slate-400 leading-relaxed pt-1">
                    Developed as a student academic project and technical prototype; not an officially operated commercial banking service.
                  </p>
                </div>

                <div className="lg:col-span-7">
                  <h3 className="text-sm font-bold uppercase tracking-wider text-[#D69A65] mb-4">
                    Development Team
                  </h3>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    {TEAM_MEMBERS.map((member) => (
                      <div
                        key={member.name}
                        className="rounded-2xl border border-slate-800 bg-[#172033]/75 p-4 flex items-center gap-4"
                      >
                        <div className="w-11 h-11 rounded-xl bg-gradient-to-br from-[#B87333] to-[#9A4D1A] text-white font-bold text-sm flex items-center justify-center shrink-0">
                          {member.initials}
                        </div>
                        <div className="text-sm font-semibold text-white">{member.name}</div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* ════════════ GOVERNANCE & CONTROLS (ABOUT) ════════════ */}
        <section id="about" className="py-16 lg:py-20 bg-[#101827] border-b border-slate-800/80">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
            <div className="text-center max-w-2xl mx-auto mb-12">
              <span className="text-xs font-semibold uppercase tracking-widest text-[#D69A65]">
                Governance &amp; Controls
              </span>
              <h2 className="text-2xl sm:text-4xl font-bold text-white mt-2">
                Built for Role-Isolated Financial Governance
              </h2>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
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
      </main>

      {/* ════════════ FOOTER ════════════ */}
      <footer className="bg-[#0B111D] text-[#A7B0BE] pt-14 pb-10">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-8 pb-10 border-b border-slate-800/90">
            <div>
              <div className="flex items-center gap-2.5 mb-3">
                <img
                  src="/finview-logo.jpg"
                  alt="FINVIEW Logo"
                  width={32}
                  height={32}
                  className="w-8 h-8 rounded-lg object-cover"
                />
                <span className="text-base font-bold text-white tracking-tight">FINVIEW</span>
              </div>
              <p className="text-xs font-semibold text-[#D69A65] mb-2">
                Financial Decision Intelligence Platform
              </p>
              <p className="text-xs leading-relaxed text-[#A7B0BE]">
                Academic fintech project (2026) · Vishwakarma Institute of Technology, Pune, Maharashtra, India.
              </p>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Modules</h4>
              <ul className="space-y-2 text-xs">
                <li><Link to="/modules" className="hover:text-[#D69A65] transition">Intent Security</Link></li>
                <li><Link to="/modules" className="hover:text-[#D69A65] transition">Liquidity Optimization</Link></li>
                <li><Link to="/modules" className="hover:text-[#D69A65] transition">Financial Digital Twin</Link></li>
                <li><Link to="/modules" className="hover:text-[#D69A65] transition">Cross-Border Payments</Link></li>
              </ul>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Project</h4>
              <ul className="space-y-2 text-xs">
                <li><Link to="/overview" className="hover:text-[#D69A65] transition">Overview</Link></li>
                <li><Link to="/architecture" className="hover:text-[#D69A65] transition">Architecture</Link></li>
                <li><Link to="/technology" className="hover:text-[#D69A65] transition">Technology Stack</Link></li>
                <li><Link to="/team" className="hover:text-[#D69A65] transition">Project Team</Link></li>
              </ul>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-white mb-3">Workspace</h4>
              <ul className="space-y-2 text-xs">
                <li><Link to="/login" className="hover:text-[#D69A65] transition">Login</Link></li>
                <li><Link to="/register" className="hover:text-[#D69A65] transition">Create Account</Link></li>
              </ul>
            </div>
          </div>

          <div className="pt-6 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-slate-400">
            <span>© 2026 FINVIEW Academic Project · Prof. Smita Mande &amp; Team</span>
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
                'FINVIEW masks sensitive account numbers, routing numbers, and tax identifiers in payment records and isolates tenant data per institution.'}
              {policyModal === 'terms' &&
                'FINVIEW is an academic financial decision intelligence prototype. Simulated payments do not transfer real funds.'}
              {policyModal === 'security' &&
                'Access is protected by role-based authorization, two-factor verification (Email OTP / Face ID), and stateless JWT authentication.'}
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
