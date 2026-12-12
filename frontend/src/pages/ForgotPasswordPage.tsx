import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  Home,
  KeyRound,
  Landmark,
  Lock,
  Mail,
  RefreshCw,
  ShieldCheck,
} from 'lucide-react';
import { finviewApi } from '@/services/finviewApi';
import { usePageMeta } from '@/lib/usePageMeta';

type RecoveryStep = 'email' | 'otp' | 'reset' | 'done';

export default function ForgotPasswordPage() {
  const navigate = useNavigate();
  usePageMeta({
    title: 'Password Recovery | FINVIEW',
    description: 'Reset your FINVIEW account password securely via email OTP verification.',
    noindex: true,
  });

  const [step, setStep] = useState<RecoveryStep>('email');
  const [email, setEmail] = useState('');
  const [otpDigits, setOtpDigits] = useState<string[]>(['', '', '', '', '', '']);
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  const [resendCooldown, setResendCooldown] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const otpInputRefs = useRef<Array<HTMLInputElement | null>>([]);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = window.setInterval(() => {
      setResendCooldown((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [resendCooldown]);

  useEffect(() => {
    if (step !== 'done') return;
    const timer = window.setTimeout(() => {
      navigate('/login', { replace: true });
    }, 2500);
    return () => window.clearTimeout(timer);
  }, [step, navigate]);

  const passwordChecks = useMemo(() => {
    return {
      length: newPassword.length >= 8,
      upper: /[A-Z]/.test(newPassword),
      lower: /[a-z]/.test(newPassword),
      digit: /\d/.test(newPassword),
      special: /[^A-Za-z0-9]/.test(newPassword),
    };
  }, [newPassword]);

  const strengthScore = useMemo(() => {
    return Object.values(passwordChecks).filter(Boolean).length;
  }, [passwordChecks]);

  const strengthLabel = useMemo(() => {
    if (!newPassword) return '';
    if (strengthScore <= 2) return 'Weak';
    if (strengthScore <= 4) return 'Moderate';
    return 'Strong';
  }, [newPassword, strengthScore]);

  const handleSendOtp = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    setError(null);
    setInfo(null);
    const trimmed = email.trim();
    if (!trimmed) {
      setError('Please enter your registered email address.');
      return;
    }
    setBusy(true);
    try {
      const res = await finviewApi.forgotPassword(trimmed);
      setInfo(res.message);
      setResendCooldown(res.resendCooldownSeconds || 60);
      setOtpDigits(['', '', '', '', '', '']);
      setStep('otp');
      window.setTimeout(() => otpInputRefs.current[0]?.focus(), 80);
    } catch (err: any) {
      setError(err?.message || 'Unable to send verification code.');
    } finally {
      setBusy(false);
    }
  };

  const handleOtpChange = (index: number, value: string) => {
    const cleaned = value.replace(/\D/g, '');
    if (!cleaned) {
      setOtpDigits((prev) => {
        const next = [...prev];
        next[index] = '';
        return next;
      });
      return;
    }

    if (cleaned.length > 1) {
      const chars = cleaned.slice(0, 6).split('');
      setOtpDigits((prev) => {
        const next = [...prev];
        for (let i = 0; i < 6; i++) {
          next[i] = chars[i] ?? '';
        }
        return next;
      });
      const focusIdx = Math.min(chars.length, 5);
      otpInputRefs.current[focusIdx]?.focus();
      return;
    }

    setOtpDigits((prev) => {
      const next = [...prev];
      next[index] = cleaned;
      return next;
    });
    if (index < 5) {
      otpInputRefs.current[index + 1]?.focus();
    }
  };

  const handleOtpKeyDown = (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Backspace' && !otpDigits[index] && index > 0) {
      otpInputRefs.current[index - 1]?.focus();
    }
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setInfo(null);
    const otp = otpDigits.join('');
    if (otp.length !== 6) {
      setError('Please enter the complete 6-digit verification code.');
      return;
    }
    setBusy(true);
    try {
      const res = await finviewApi.verifyPasswordResetOtp(email.trim(), otp);
      setResetToken(res.resetToken);
      setInfo(res.message);
      setStep('reset');
    } catch (err: any) {
      setError(err?.message || 'Verification code could not be verified.');
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setInfo(null);
    if (strengthScore < 5) {
      setError('Please meet all password strength requirements before continuing.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setError('New password and confirmation password do not match.');
      return;
    }
    setBusy(true);
    try {
      const res = await finviewApi.confirmPasswordReset({
        email: email.trim(),
        resetToken,
        newPassword,
        confirmPassword,
      });
      setInfo(res.message);
      setStep('done');
    } catch (err: any) {
      setError(err?.message || 'Unable to reset password.');
    } finally {
      setBusy(false);
    }
  };

  const stepIndex = step === 'email' ? 1 : step === 'otp' ? 2 : 3;

  return (
    <div className="min-h-[100dvh] bg-[#F7F5F2] text-slate-900 flex flex-col">
      {/* Top Bar */}
      <header className="bg-[#101827] text-white border-b border-white/10">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <Link to="/" className="flex items-center gap-3 group">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-[#C27849] to-[#9A4D1A] flex items-center justify-center shadow ring-1 ring-amber-200/25 group-hover:scale-105 transition-transform">
              <Landmark className="w-4 h-4 text-white" />
            </div>
            <div>
              <span className="text-base font-bold tracking-tight">FINVIEW</span>
              <span className="ml-2 text-[10px] font-semibold px-2 py-0.5 rounded bg-[#B45309]/30 text-[#FDE68A] border border-[#D99B66]/40">
                RECOVERY
              </span>
            </div>
          </Link>

          <nav className="flex items-center gap-2 sm:gap-3">
            <Link
              to="/"
              className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/5 hover:bg-white/10 px-3 py-1.5 text-xs font-medium text-slate-200 hover:text-white transition"
            >
              <Home className="w-3.5 h-3.5 text-[#D69A65]" />
              <span>Home</span>
            </Link>
            <Link
              to="/login"
              className="inline-flex items-center gap-1.5 rounded-lg bg-[#B87333] hover:bg-[#9E5E24] px-3.5 py-1.5 text-xs font-semibold text-white transition"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>Login</span>
            </Link>
          </nav>
        </div>
      </header>

      {/* Main Content */}
      <main className="flex-1 flex items-center justify-center px-4 py-10">
        <div className="w-full max-w-lg bg-white border border-slate-200/90 rounded-2xl shadow-xl shadow-slate-900/5 p-7 sm:p-9">
          <div className="flex items-center gap-3 mb-5">
            <div className="w-11 h-11 rounded-xl bg-[#101827] text-[#D69A65] flex items-center justify-center shadow-sm">
              {step === 'done' ? <CheckCircle2 className="w-5 h-5 text-emerald-400" /> : <KeyRound className="w-5 h-5" />}
            </div>
            <div>
              <h1 className="text-xl font-bold text-[#101827]">
                {step === 'email' && 'Forgot Password?'}
                {step === 'otp' && 'Verify Email OTP'}
                {step === 'reset' && 'Set New Password'}
                {step === 'done' && 'Password Updated'}
              </h1>
              <p className="text-xs text-slate-500">
                {step === 'email' && 'Enter your registered email to receive a 6-digit verification code.'}
                {step === 'otp' && (() => {
                  const trimmed = email.trim();
                  const at = trimmed.indexOf('@');
                  const masked = at > 1 ? `${trimmed[0]}***${trimmed.slice(at)}` : trimmed;
                  return `Enter the 6-digit code sent to ${masked}`;
                })()}
                {step === 'reset' && 'Choose a strong password to secure your FinView account.'}
                {step === 'done' && 'Redirecting you to the Sign In page...'}
              </p>
            </div>
          </div>

          {/* Stepper */}
          <div className="flex items-center gap-2 text-xs mb-6 pb-4 border-b border-slate-100">
            {[
              { num: 1, label: 'Email' },
              { num: 2, label: 'Verify OTP' },
              { num: 3, label: 'New Password' },
            ].map((item, idx) => {
              const active = stepIndex === item.num && step !== 'done';
              const completed = stepIndex > item.num || step === 'done';
              return (
                <React.Fragment key={item.num}>
                  {idx > 0 && <span className="text-slate-300">→</span>}
                  <span
                    className={`inline-flex items-center gap-1.5 font-semibold ${
                      active ? 'text-[#B45309]' : completed ? 'text-emerald-700' : 'text-slate-400'
                    }`}
                  >
                    <span
                      className={`w-5 h-5 rounded-full flex items-center justify-center text-[10px] ${
                        completed
                          ? 'bg-emerald-600 text-white'
                          : active
                            ? 'bg-[#B45309] text-white'
                            : 'bg-slate-200 text-slate-500'
                      }`}
                    >
                      {completed ? '✓' : item.num}
                    </span>
                    {item.label}
                  </span>
                </React.Fragment>
              );
            })}
          </div>

          {info && (
            <div className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-800 font-medium flex items-center gap-2">
              <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
              <span>{info}</span>
            </div>
          )}

          {error && (
            <div className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-700 font-medium flex items-center gap-2">
              <AlertCircle className="w-4 h-4 text-red-500 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {/* STEP 1: EMAIL */}
          {step === 'email' && (
            <form onSubmit={handleSendOtp} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  Registered Email Address
                </label>
                <div className="relative">
                  <Mail className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="name@institution.com"
                    className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white pl-10 pr-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={busy}
                className="w-full rounded-xl bg-gradient-to-r from-[#101827] to-[#1E293B] hover:from-[#1E293B] hover:to-[#0F172A] text-white font-semibold py-2.5 px-4 text-sm flex items-center justify-center gap-2 shadow-md disabled:opacity-60 transition cursor-pointer"
              >
                <span>{busy ? 'Sending Verification Code...' : 'Send OTP'}</span>
                <ArrowRight className="w-4 h-4 text-[#D69A65]" />
              </button>
            </form>
          )}

          {/* STEP 2: OTP VERIFICATION */}
          {step === 'otp' && (
            <form onSubmit={handleVerifyOtp} className="space-y-5">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-2">
                  Enter 6-Digit Verification Code
                </label>
                <div className="grid grid-cols-6 gap-2 sm:gap-3">
                  {otpDigits.map((digit, idx) => (
                    <input
                      key={idx}
                      ref={(el) => {
                        otpInputRefs.current[idx] = el;
                      }}
                      type="text"
                      inputMode="numeric"
                      maxLength={idx === 0 ? 6 : 1}
                      autoComplete={idx === 0 ? 'one-time-code' : 'off'}
                      value={digit}
                      onChange={(e) => handleOtpChange(idx, e.target.value)}
                      onKeyDown={(e) => handleOtpKeyDown(idx, e)}
                      aria-label={`OTP digit ${idx + 1}`}
                      className="h-12 text-center text-lg font-bold rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white text-[#101827] focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/20 transition"
                    />
                  ))}
                </div>
              </div>

              <div className="flex items-center justify-between text-xs">
                <button
                  type="button"
                  onClick={() => {
                    setError(null);
                    setInfo(null);
                    setStep('email');
                  }}
                  className="text-slate-500 hover:text-slate-800 font-medium cursor-pointer"
                >
                  Change email
                </button>
                <button
                  type="button"
                  disabled={busy || resendCooldown > 0}
                  onClick={() => handleSendOtp()}
                  className="inline-flex items-center gap-1.5 font-semibold text-[#B45309] hover:text-[#92400E] disabled:text-slate-400 cursor-pointer"
                >
                  <RefreshCw className="w-3.5 h-3.5" />
                  <span>{resendCooldown > 0 ? `Resend OTP in ${resendCooldown}s` : 'Resend OTP'}</span>
                </button>
              </div>

              <button
                type="submit"
                disabled={busy}
                className="w-full rounded-xl bg-gradient-to-r from-[#B87333] to-[#9A4D1A] hover:from-[#9E5E24] hover:to-[#7C3A12] text-white font-semibold py-2.5 px-4 text-sm flex items-center justify-center gap-2 shadow-md disabled:opacity-60 transition cursor-pointer"
              >
                <ShieldCheck className="w-4 h-4" />
                <span>{busy ? 'Verifying...' : 'Verify OTP'}</span>
              </button>
            </form>
          )}

          {/* STEP 3: NEW PASSWORD */}
          {step === 'reset' && (
            <form onSubmit={handleConfirmReset} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  New Password
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showNewPassword ? 'text' : 'password'}
                    required
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    placeholder="Enter new strong password"
                    className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white pl-10 pr-10 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword((p) => !p)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 cursor-pointer"
                  >
                    {showNewPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>

                {/* Strength Bar & Checklist */}
                {newPassword && (
                  <div className="mt-2.5 space-y-2">
                    <div className="flex items-center justify-between text-[11px]">
                      <span className="text-slate-500 font-medium">Password Strength</span>
                      <span
                        className={`font-semibold ${
                          strengthScore <= 2
                            ? 'text-red-600'
                            : strengthScore <= 4
                              ? 'text-amber-600'
                              : 'text-emerald-600'
                        }`}
                      >
                        {strengthLabel}
                      </span>
                    </div>
                    <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                      <div
                        className={`h-full transition-all duration-300 ${
                          strengthScore <= 2
                            ? 'bg-red-500'
                            : strengthScore <= 4
                              ? 'bg-amber-500'
                              : 'bg-emerald-500'
                        }`}
                        style={{ width: `${(strengthScore / 5) * 100}%` }}
                      />
                    </div>
                    <div className="grid grid-cols-2 gap-1 text-[11px] text-slate-500">
                      <span className={passwordChecks.length ? 'text-emerald-700 font-medium' : ''}>
                        {passwordChecks.length ? '✓' : '•'} 8+ characters
                      </span>
                      <span className={passwordChecks.upper ? 'text-emerald-700 font-medium' : ''}>
                        {passwordChecks.upper ? '✓' : '•'} Uppercase letter
                      </span>
                      <span className={passwordChecks.lower ? 'text-emerald-700 font-medium' : ''}>
                        {passwordChecks.lower ? '✓' : '•'} Lowercase letter
                      </span>
                      <span className={passwordChecks.digit ? 'text-emerald-700 font-medium' : ''}>
                        {passwordChecks.digit ? '✓' : '•'} Number
                      </span>
                      <span className={passwordChecks.special ? 'text-emerald-700 font-medium' : ''}>
                        {passwordChecks.special ? '✓' : '•'} Special character
                      </span>
                    </div>
                  </div>
                )}
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  Confirm New Password
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showConfirmPassword ? 'text' : 'password'}
                    required
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter new password"
                    className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white pl-10 pr-10 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((p) => !p)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 cursor-pointer"
                  >
                    {showConfirmPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>

              <button
                type="submit"
                disabled={busy}
                className="w-full rounded-xl bg-gradient-to-r from-[#101827] to-[#1E293B] hover:from-[#1E293B] hover:to-[#0F172A] text-white font-semibold py-2.5 px-4 text-sm flex items-center justify-center gap-2 shadow-md disabled:opacity-60 transition cursor-pointer"
              >
                <ShieldCheck className="w-4 h-4 text-[#D69A65]" />
                <span>{busy ? 'Updating Password...' : 'Reset Password'}</span>
              </button>
            </form>
          )}

          {/* STEP 4: DONE */}
          {step === 'done' && (
            <div className="space-y-4 text-center py-2">
              <p className="text-sm text-slate-600">
                Your password has been updated securely. You can now sign in with your new credentials.
              </p>
              <button
                type="button"
                onClick={() => navigate('/login', { replace: true })}
                className="w-full rounded-xl bg-gradient-to-r from-[#B87333] to-[#9A4D1A] text-white font-semibold py-2.5 px-4 text-sm inline-flex items-center justify-center gap-2 shadow-md transition cursor-pointer"
              >
                <span>Go to Login</span>
                <ArrowRight className="w-4 h-4" />
              </button>
            </div>
          )}

          <div className="mt-6 pt-5 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
            <Link to="/login" className="hover:text-[#101827] font-medium transition">
              ← Return to Sign In
            </Link>
            <Link to="/register" className="text-[#B45309] hover:underline font-semibold">
              Create an Account
            </Link>
          </div>
        </div>
      </main>
    </div>
  );
}
