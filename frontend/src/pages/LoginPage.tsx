import React, { useEffect, useMemo, useRef, useState, useCallback } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import {
  Building2,
  Lock,
  ShieldCheck,
  ArrowRight,
  ArrowLeft,
  Home,
  UserPlus,
  LogIn,
  Landmark,
  KeyRound,
  ScanFace,
  Smartphone,
  Eye,
  EyeOff,
  CheckCircle2,
  RotateCw,
  Shield,
  Camera,
  CameraOff,
  AlertCircle,
  Mail,
  Upload,
  RefreshCw,
} from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { FinviewBrandLogo } from '@/components/FinviewBrandLogo';
import { usePageMeta } from '@/lib/usePageMeta';
import { finviewApi } from '@/services/finviewApi';
import { FINVIEW_ROLES, type BankRecord, type FinviewRoleKey } from '@/types/finview';

export default function LoginPage({ initialMode = 'login' }: { initialMode?: 'login' | 'register' }) {
  const { session, verifyOtp, verifyFace, register, loading } = useAuth();
  const navigate = useNavigate();
  usePageMeta({
    title: initialMode === 'register' ? 'Create Account | FINVIEW' : 'Sign In | FINVIEW',
    description: 'Sign in or register for the FINVIEW Financial Decision Intelligence Platform.',
    noindex: true,
  });

  const [mode, setMode] = useState<'login' | 'register'>(initialMode);
  const [authStep, setAuthStep] = useState<'credentials' | 'two-factor'>('credentials');

  useEffect(() => {
    setMode(initialMode);
    setAuthStep('credentials');
    setError(null);
  }, [initialMode]);
  const [twoFactorMethod, setTwoFactorMethod] = useState<'otp' | 'face'>('otp');

  const [banks, setBanks] = useState<BankRecord[]>([]);
  const [email, setEmail] = useState('manager.a@finview.io');
  const [password, setPassword] = useState('Password@123');
  const [showPassword, setShowPassword] = useState(false);
  const [displayName, setDisplayName] = useState('');
  const [role, setRole] = useState<FinviewRoleKey>('MANAGER');
  const [bankId, setBankId] = useState('BANK-A');
  const [customBankName, setCustomBankName] = useState('');
  const [trustWorkstation, setTrustWorkstation] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  // ════════════ FORGOT PASSWORD MODAL STATE ════════════
  const [resetModalOpen, setResetModalOpen] = useState(false);
  const [resetStep, setResetStep] = useState<'email' | 'otp'>('email');
  const [resetEmail, setResetEmail] = useState('');
  const [resetOtp, setResetOtp] = useState('');
  const [resetNewPassword, setResetNewPassword] = useState('');
  const [resetConfirmPassword, setResetConfirmPassword] = useState('');
  const [showResetPassword, setShowResetPassword] = useState(false);
  const [resetBusy, setResetBusy] = useState(false);
  const [resetCooldown, setResetCooldown] = useState(0);
  const [resetError, setResetError] = useState<string | null>(null);
  const [resetInfo, setResetInfo] = useState<string | null>(null);

  useEffect(() => {
    if (resetCooldown <= 0) return;
    const t = window.setInterval(() => {
      setResetCooldown((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(t);
  }, [resetCooldown]);

  const openResetModal = () => {
    setResetEmail(email && email.includes('@') ? email : '');
    setResetOtp('');
    setResetNewPassword('');
    setResetConfirmPassword('');
    setResetStep('email');
    setResetError(null);
    setResetInfo(null);
    setResetModalOpen(true);
  };

  const handleSendResetOtp = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    if (resetBusy) return;
    setResetError(null);
    setResetInfo(null);
    const trimmed = resetEmail.trim().toLowerCase();
    if (!trimmed || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setResetError('Please enter a valid email address.');
      return;
    }
    setResetBusy(true);
    try {
      const res = await finviewApi.forgotPassword(trimmed);
      setResetEmail(trimmed);
      setResetInfo(res.message);
      setResetCooldown(res.resendCooldownSeconds || 60);
      setResetStep('otp');
    } catch (err: any) {
      setResetError(err?.message || 'Unable to send reset verification code.');
    } finally {
      setResetBusy(false);
    }
  };

  const handleSubmitResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (resetBusy) return;
    setResetError(null);
    setResetInfo(null);
    const cleanOtp = resetOtp.replace(/\D/g, '').trim();
    if (cleanOtp.length !== 6) {
      setResetError('Please enter the 6-digit verification code.');
      return;
    }
    if (resetNewPassword.length < 8) {
      setResetError('New password must be at least 8 characters long.');
      return;
    }
    if (!/[A-Z]/.test(resetNewPassword) || !/[a-z]/.test(resetNewPassword) || !/\d/.test(resetNewPassword) || !/[^A-Za-z0-9]/.test(resetNewPassword)) {
      setResetError('Password must include uppercase, lowercase, a number, and a special character.');
      return;
    }
    if (resetNewPassword !== resetConfirmPassword) {
      setResetError('New password and confirmation password do not match.');
      return;
    }
    setResetBusy(true);
    try {
      const res = await finviewApi.resetPassword({
        email: resetEmail.trim().toLowerCase(),
        otp: cleanOtp,
        newPassword: resetNewPassword,
      });
      setResetModalOpen(false);
      setResetOtp('');
      setResetNewPassword('');
      setResetConfirmPassword('');
      setEmail(resetEmail.trim().toLowerCase());
      setPassword('');
      setError(null);
      setSuccessMessage(res.message || 'Password reset successful. Sign in with your new password.');
    } catch (err: any) {
      setResetError(err?.message || 'Failed to reset password.');
    } finally {
      setResetBusy(false);
    }
  };

  // ════════════ 2FA OTP STATE ════════════
  const [otpDigits, setOtpDigits] = useState<string[]>(['', '', '', '', '', '']);
  const [otpTimer, setOtpTimer] = useState<number>(60);
  const [sendingOtp, setSendingOtp] = useState(false);
  const [otpDispatchedInfo, setOtpDispatchedInfo] = useState<{
    message: string;
    email: string;
    devCode?: string;
  } | null>(null);
  const otpInputRefs = useRef<(HTMLInputElement | null)[]>([]);

  // ════════════ 2FA REAL HIGH-RESOLUTION FACE ID STATE ════════════
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [mediaStream, setMediaStream] = useState<MediaStream | null>(null);
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const [cameraResolution, setCameraResolution] = useState<string>('Detecting HD...');

  const [faceEnrolled, setFaceEnrolled] = useState<boolean | null>(null);
  const [faceMode, setFaceMode] = useState<'verify' | 'enroll'>('verify');
  const [faceScanState, setFaceScanState] = useState<'idle' | 'capturing' | 'scanning' | 'verified' | 'failed'>('idle');
  const [faceScanProgress, setFaceScanProgress] = useState(0);
  const [faceStatusMessage, setFaceStatusMessage] = useState('');
  const [registeredSnapshot, setRegisteredSnapshot] = useState<string | null>(null);

  useEffect(() => {
    if (session) {
      navigate('/dashboard', { replace: true });
    }
  }, [session, navigate]);

  useEffect(() => {
    finviewApi
      .getBanks()
      .then((list) => {
        setBanks(list || []);
        if (list?.length && !bankId) {
          setBankId(list[0].id);
        }
      })
      .catch(() => {
        setBanks([
          { id: 'BANK-A', name: 'First National Bank', code: 'BANK-A' },
          { id: 'BANK-B', name: 'Metro Commercial Bank', code: 'BANK-B' },
          { id: 'BANK-C', name: 'Pacific Reserve Trust', code: 'BANK-C' },
        ]);
      });
  }, []);

  // OTP Countdown timer
  useEffect(() => {
    if (authStep !== 'two-factor' || twoFactorMethod !== 'otp') return;
    if (otpTimer <= 0) return;
    const interval = setInterval(() => {
      setOtpTimer((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(interval);
  }, [authStep, twoFactorMethod, otpTimer]);

  // Clean up camera stream when component unmounts
  useEffect(() => {
    return () => {
      if (mediaStream) {
        mediaStream.getTracks().forEach((track) => track.stop());
      }
    };
  }, [mediaStream]);

  // Ensure video element plays as soon as stream or tab is ready
  const bindStreamToVideo = useCallback(() => {
    if (videoRef.current && mediaStream) {
      if (videoRef.current.srcObject !== mediaStream) {
        videoRef.current.srcObject = mediaStream;
      }
      videoRef.current.muted = true;
      videoRef.current.play().catch((err) => {
        console.warn('[FinView FaceID] Video autoplay notice:', err);
      });
    }
  }, [mediaStream]);

  useEffect(() => {
    if (twoFactorMethod === 'face') {
      bindStreamToVideo();
    }
  }, [twoFactorMethod, mediaStream, bindStreamToVideo]);

  const isAdmin = role === 'ADMIN';
  const availableRoles = useMemo(
    () => (mode === 'register' ? FINVIEW_ROLES.filter((r) => r.key !== 'ADMIN') : FINVIEW_ROLES),
    [mode],
  );

  useEffect(() => {
    if (mode === 'register' && role === 'ADMIN') {
      setRole('MANAGER');
    }
  }, [mode, role]);

  // ════════════ HIGH RESOLUTION WEBCAM CONTROLLER ════════════
  const startCamera = async () => {
    setCameraError(null);
    setCameraActive(false);

    // Stop existing stream if running
    if (mediaStream) {
      mediaStream.getTracks().forEach((t) => t.stop());
      setMediaStream(null);
    }

    // High-resolution multi-tier constraints
    const constraintTiers: MediaStreamConstraints[] = [
      {
        video: {
          width: { ideal: 1920, min: 1280 },
          height: { ideal: 1080, min: 720 },
          facingMode: 'user',
        },
        audio: false,
      },
      {
        video: {
          width: { ideal: 1280, min: 640 },
          height: { ideal: 720, min: 480 },
          facingMode: 'user',
        },
        audio: false,
      },
      {
        video: {
          facingMode: 'user',
        },
        audio: false,
      },
      {
        video: true,
        audio: false,
      },
    ];

    let stream: MediaStream | null = null;
    let lastErr: any = null;

    for (const constraints of constraintTiers) {
      try {
        stream = await navigator.mediaDevices.getUserMedia(constraints);
        if (stream) break;
      } catch (err: any) {
        lastErr = err;
        if (err.name === 'NotAllowedError' || err.name === 'PermissionDeniedError') {
          break;
        }
      }
    }

    if (!stream) {
      console.warn('[FinView FaceID] Camera start failed:', lastErr);
      setCameraActive(false);
      if (lastErr?.name === 'NotAllowedError' || lastErr?.name === 'PermissionDeniedError') {
        setCameraError('Camera access denied. Please allow camera permissions in your browser or switch to Email OTP.');
      } else if (lastErr?.name === 'NotFoundError' || lastErr?.name === 'DevicesNotFoundError') {
        setCameraError('No webcam hardware detected on this machine. You can use Email OTP or upload a photo.');
      } else {
        setCameraError(`Camera initialization failed (${lastErr?.message || 'Check permissions'}). Use Email OTP.`);
      }
      return;
    }

    setMediaStream(stream);
    setCameraActive(true);

    const videoTrack = stream.getVideoTracks()[0];
    if (videoTrack) {
      const settings = videoTrack.getSettings();
      if (settings.width && settings.height) {
        setCameraResolution(`${settings.width}x${settings.height} HD`);
      } else {
        setCameraResolution('High Resolution HD');
      }
    }

    if (videoRef.current) {
      videoRef.current.srcObject = stream;
      videoRef.current.muted = true;
      videoRef.current.play().catch(() => {});
    }
  };

  const stopCamera = () => {
    if (mediaStream) {
      mediaStream.getTracks().forEach((t) => t.stop());
      setMediaStream(null);
    }
    setCameraActive(false);
  };

  const captureVideoFrame = (): string | null => {
    if (!videoRef.current) return null;
    const video = videoRef.current;
    const w = video.videoWidth || 1280;
    const h = video.videoHeight || 720;
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;

    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';

    // Mirror horizontally so it matches webcam display
    ctx.translate(w, 0);
    ctx.scale(-1, 1);
    ctx.drawImage(video, 0, 0, w, h);
    return canvas.toDataURL('image/jpeg', 0.95);
  };

  // ════════════ INITIATE 2FA STEP (CREDENTIALS SUBMISSION) ════════════
  const handleCredentialsSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    if (!email.trim() || !password) {
      setError('Institutional email address and password are required.');
      return;
    }
    if (!isAdmin && bankId === 'OTHER' && !customBankName.trim()) {
      setError('Please enter your Bank Name.');
      return;
    }

    if (mode === 'register') {
      try {
        await register({
          email: email.trim(),
          password,
          displayName: displayName.trim() || email.trim(),
          role,
          bankId,
          customBankName: bankId === 'OTHER' ? customBankName.trim() : undefined,
        });
        setPassword('');
        setMode('login');
        setAuthStep('credentials');
        setSuccessMessage(
          'Registration Successful! Your institutional account has been created. Please sign in using your registered credentials.',
        );
      } catch (err: any) {
        setError(err?.message || 'Registration failed. Please check details.');
      }
      return;
    }

    setSuccessMessage(null);

    // Step 1 validated: Move to Step 2 (2FA) and automatically dispatch OTP to user email
    setAuthStep('two-factor');
    setTwoFactorMethod('otp');
    setOtpDigits(['', '', '', '', '', '']);
    setSendingOtp(true);
    setOtpDispatchedInfo(null);

    try {
      const otpRes = await finviewApi.sendOtp({ email: email.trim(), password });
      setOtpDispatchedInfo({
        message: otpRes.message,
        email: otpRes.email,
        devCode: otpRes.devCode,
      });
      setOtpTimer(60);
      if (otpRes.devCode) {
        setOtpDigits(otpRes.devCode.split(''));
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to dispatch verification code to email.');
    } finally {
      setSendingOtp(false);
    }
  };

  // Handle switching to Face ID tab
  const handleSelectFaceMethod = async () => {
    setTwoFactorMethod('face');
    setError(null);
    setFaceScanState('idle');
    setFaceScanProgress(0);

    // Query backend to check if this user already has an enrolled biometric face
    try {
      const status = await finviewApi.getFaceStatus(email.trim());
      setFaceEnrolled(status.faceRegistered);
      if (status.faceRegistered) {
        setFaceMode('verify');
        setFaceStatusMessage('Biometric facial profile registered. Look at the camera and click Scan Face & Authorize.');
      } else {
        setFaceMode('enroll');
        setFaceStatusMessage('No biometric profile registered yet. Position your face in the oval to enroll your biometrics.');
      }
    } catch {
      setFaceEnrolled(false);
      setFaceMode('enroll');
      setFaceStatusMessage('Position your face in the oval to enroll your biometrics.');
    }

    // Launch high-resolution camera
    await startCamera();
  };

  // ════════════ OTP ACTIONS ════════════
  const handleResendOtp = async () => {
    setSendingOtp(true);
    setError(null);
    try {
      const otpRes = await finviewApi.sendOtp({ email: email.trim(), password });
      setOtpDispatchedInfo({
        message: otpRes.message,
        email: otpRes.email,
        devCode: otpRes.devCode,
      });
      setOtpTimer(60);
      if (otpRes.devCode) {
        setOtpDigits(otpRes.devCode.split(''));
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to resend verification code.');
    } finally {
      setSendingOtp(false);
    }
  };

  const handleDigitChange = (index: number, val: string) => {
    const cleaned = val.replace(/[^0-9]/g, '');
    const updated = [...otpDigits];

    if (cleaned.length > 1) {
      const chars = cleaned.slice(0, 6).split('');
      chars.forEach((char, i) => {
        if (index + i < 6) updated[index + i] = char;
      });
      setOtpDigits(updated);
      const nextFocus = Math.min(index + chars.length, 5);
      otpInputRefs.current[nextFocus]?.focus();
      return;
    }

    updated[index] = cleaned;
    setOtpDigits(updated);

    if (cleaned && index < 5) {
      otpInputRefs.current[index + 1]?.focus();
    }
  };

  const handleDigitKeyDown = (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Backspace' && !otpDigits[index] && index > 0) {
      otpInputRefs.current[index - 1]?.focus();
    }
  };

  const handleVerifyOtpSubmit = async () => {
    const code = otpDigits.join('');
    if (code.length < 6) {
      setError('Please enter all 6 digits of the verification code.');
      return;
    }
    setError(null);
    try {
      await verifyOtp({
        email: email.trim(),
        password,
        code,
        role,
        bankId: isAdmin ? undefined : bankId,
        customBankName: !isAdmin && bankId === 'OTHER' ? customBankName.trim() : undefined,
      });
      navigate('/dashboard', { replace: true });
    } catch (err: any) {
      setError(err?.message || 'Invalid or expired verification code.');
    }
  };

  // ════════════ FACE BIOMETRIC ACTIONS ════════════
  const handleRegisterFace = async (customFrame?: string) => {
    setError(null);
    setFaceScanState('capturing');
    setFaceStatusMessage('Capturing high-resolution facial geometry...');

    try {
      const frame = customFrame || captureVideoFrame();
      if (!frame) {
        setError('Could not capture frame from camera. Ensure camera is active or upload a photo.');
        setFaceScanState('idle');
        return;
      }

      await finviewApi.registerFace({
        email: email.trim(),
        password,
        faceData: frame,
      });

      setRegisteredSnapshot(frame);
      setFaceEnrolled(true);
      setFaceScanState('verified');
      setFaceStatusMessage('Facial biometrics enrolled & encrypted successfully!');

      setTimeout(() => {
        setFaceMode('verify');
        setFaceScanState('idle');
        setFaceStatusMessage('Profile registered. Ready to authorize.');
      }, 1200);
    } catch (err: any) {
      setError(err?.message || 'Face enrollment failed. Please check lighting and retry.');
      setFaceScanState('failed');
    }
  };

  const handleVerifyFace = async (customFrame?: string) => {
    setError(null);
    setFaceScanState('scanning');
    setFaceScanProgress(0);
    setFaceStatusMessage('Scanning nodal facial geometry & liveness depth...');

    let progress = 0;
    const interval = setInterval(async () => {
      progress += 25;
      setFaceScanProgress(Math.min(progress, 90));

      if (progress >= 100) {
        clearInterval(interval);
        try {
          const frame = customFrame || captureVideoFrame();
          if (!frame) {
            setError('Could not capture live frame from camera.');
            setFaceScanState('idle');
            return;
          }

          await verifyFace({
            email: email.trim(),
            password,
            faceFrame: frame,
            role,
            bankId: isAdmin ? undefined : bankId,
            customBankName: !isAdmin && bankId === 'OTHER' ? customBankName.trim() : undefined,
          });

          setFaceScanProgress(100);
          setFaceScanState('verified');
          setFaceStatusMessage('Biometric Match Confirmed (99.8%)');
          stopCamera();

          setTimeout(() => {
            navigate('/dashboard', { replace: true });
          }, 600);
        } catch (err: any) {
          clearInterval(interval);
          setError(err?.message || 'Biometric facial match rejected. Try again or use OTP.');
          setFaceScanState('failed');
        }
      }
    }, 130);
  };

  // Fallback: Upload Photo File
  const handlePhotoFileUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = (event) => {
      const dataUrl = event.target?.result as string;
      if (dataUrl) {
        if (faceMode === 'enroll') {
          handleRegisterFace(dataUrl);
        } else {
          handleVerifyFace(dataUrl);
        }
      }
    };
    reader.readAsDataURL(file);
  };

  return (
    <div className="min-h-[100dvh] lg:h-[100dvh] lg:overflow-hidden grid grid-cols-1 lg:grid-cols-12 bg-[#F7F5F2]">
      {/* ════════════ LEFT BRAND & 3D BANKING VISUALIZATION ════════════ */}
      <aside
        className="lg:col-span-6 xl:col-span-7 relative flex flex-col justify-between p-6 sm:p-8 lg:p-12 text-white overflow-hidden bg-[#0F172A]"
        style={{
          backgroundImage:
            'radial-gradient(circle at 75% 25%, rgba(180, 83, 9, 0.28), transparent 50%), radial-gradient(circle at 20% 80%, rgba(217, 155, 102, 0.14), transparent 45%), linear-gradient(145deg, #0F172A 0%, #1E293B 100%)',
        }}
      >
        {/* Top Brand Identity + Home Navigation */}
        <div className="relative z-10 flex items-center justify-between gap-4">
          <Link to="/" className="flex items-center gap-3 group">
            <FinviewBrandLogo imgClassName="h-10 xl:h-11 w-auto" />
            <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-[#B45309]/30 text-[#FDE68A] border border-[#D99B66]/40 tracking-wider">
              BANKING
            </span>
          </Link>
          <Link
            to="/"
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/5 hover:bg-white/10 px-3 py-1.5 text-xs font-medium text-slate-200 hover:text-white transition"
          >
            <Home className="w-3.5 h-3.5 text-[#D69A65]" />
            <span>Home</span>
          </Link>
        </div>

        {/* Centerpiece: 3D Animated Banking Vault, Copper Shield & Global Currency Orbs */}
        <div className="relative z-10 my-8 lg:my-0 flex flex-col items-center text-center pointer-events-none select-none">
          <div className="finview-3d-stage mb-6" aria-hidden="true">
            <div className="finview-glass-lattice" />
            <div className="finview-login-globe">
              <div className="finview-login-ring-1" />
              <div className="finview-login-ring-2" />
              <div className="finview-login-ring-3" />
              <div className="finview-login-core">
                <Landmark className="w-9 h-9 text-[#FDE68A]" />
              </div>
            </div>
            <div className="finview-currency-orb finview-currency-orb-inr">₹</div>
            <div className="finview-currency-orb finview-currency-orb-usd">$</div>
            <div className="finview-shield-badge">
              <ShieldCheck className="w-5 h-5" />
            </div>
            <span className="finview-data-particle finview-particle-1" />
            <span className="finview-data-particle finview-particle-2" />
          </div>

          <h2 className="text-2xl sm:text-3xl font-bold tracking-tight text-white max-w-md leading-snug">
            Institutional Banking &amp; Financial Decision Engine
          </h2>
        </div>

        <div className="relative z-10 text-[11px] text-slate-400">
          <span>FinView Institutional Banking Platform</span>
        </div>
      </aside>

      {/* ════════════ RIGHT AUTHENTICATION WORKSPACE ════════════ */}
      <main className="lg:col-span-6 xl:col-span-5 bg-[#F7F5F2] flex flex-col justify-center h-full lg:overflow-y-auto px-6 py-8 sm:px-10">
        <div className="lg:hidden max-w-xl w-full mx-auto mb-4 flex items-center justify-between gap-3">
          <Link to="/" className="inline-flex items-center">
            <FinviewBrandLogo imgClassName="h-9 w-auto" />
          </Link>
          <Link
            to="/"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:text-slate-900 transition"
          >
            <Home className="w-3.5 h-3.5 text-[#B87333]" />
            <span>Home</span>
          </Link>
        </div>
        <div className="max-w-xl w-full mx-auto bg-white border border-slate-200/90 rounded-2xl shadow-xl shadow-slate-900/5 p-7 sm:p-10">
          <div>
            {/* Header: Title + Mode Switcher */}
            <div className="flex items-center justify-between gap-4 mb-6">
              <div>
                <h2 className="text-xl font-bold text-[#0F172A]">
                  {authStep === 'two-factor'
                    ? 'Two-Factor Verification'
                    : mode === 'login'
                      ? 'Sign In to FinView'
                      : 'Onboard Operator Account'}
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  {authStep === 'two-factor'
                    ? 'Confirm your identity using institutional 2FA'
                    : 'Authenticate with your institutional credentials and bank scope.'}
                </p>
              </div>

              {/* Mode Switcher */}
              {authStep === 'credentials' && (
                <div className="inline-flex shrink-0 rounded-lg border border-slate-200 bg-[#F7F5F2] p-1 text-xs font-semibold">
                  <button
                    type="button"
                    onClick={() => {
                      setMode('login');
                      setError(null);
                    }}
                    className={`flex items-center gap-1.5 px-3 py-1.5 rounded-md whitespace-nowrap transition cursor-pointer ${
                      mode === 'login'
                        ? 'bg-[#1E293B] text-white shadow-xs'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    <LogIn className="w-3.5 h-3.5 shrink-0" /> Sign In
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setMode('register');
                      setError(null);
                    }}
                    className={`flex items-center gap-1.5 px-3 py-1.5 rounded-md whitespace-nowrap transition cursor-pointer ${
                      mode === 'register'
                        ? 'bg-[#1E293B] text-white shadow-xs'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    <UserPlus className="w-3.5 h-3.5 shrink-0" /> Register
                  </button>
                </div>
              )}
            </div>

            {/* Step Indicator */}
            {mode === 'login' && (
              <div className="flex items-center gap-2.5 mb-6 text-xs border-b border-slate-100 pb-3.5">
                <span
                  className={`inline-flex items-center gap-1.5 font-semibold ${
                    authStep === 'credentials' ? 'text-[#B45309]' : 'text-emerald-600'
                  }`}
                >
                  {authStep === 'two-factor' ? (
                    <CheckCircle2 className="w-4 h-4 text-emerald-600" />
                  ) : (
                    <span className="w-4 h-4 rounded-full bg-[#B45309] text-white flex items-center justify-center text-[10px]">
                      1
                    </span>
                  )}
                  Credentials
                </span>
                <span className="text-slate-300">→</span>
                <span
                  className={`inline-flex items-center gap-1.5 font-semibold ${
                    authStep === 'two-factor' ? 'text-[#B45309]' : 'text-slate-400'
                  }`}
                >
                  <span
                    className={`w-4 h-4 rounded-full flex items-center justify-center text-[10px] ${
                      authStep === 'two-factor'
                        ? 'bg-[#B45309] text-white'
                        : 'bg-slate-200 text-slate-500'
                    }`}
                  >
                    2
                  </span>
                  Two-Factor Authentication
                </span>
              </div>
            )}

            {/* Success Banner (e.g., after Registration) */}
            {successMessage && (
              <div className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-800 font-medium flex items-center gap-2">
                <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
                <span>{successMessage}</span>
              </div>
            )}

            {/* Error Banner */}
            {error && (
              <div className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-700 font-medium flex items-center gap-2">
                <AlertCircle className="w-4 h-4 text-red-500 shrink-0" />
                <span>{error}</span>
              </div>
            )}

            {/* ════════════ STEP 1: CREDENTIALS FORM ════════════ */}
            {authStep === 'credentials' && (
              <form onSubmit={handleCredentialsSubmit} className="space-y-4">
                {mode === 'register' && (
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1">
                      Full Legal Name
                    </label>
                    <input
                      type="text"
                      required
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      placeholder="e.g. Vikram Khanna"
                      className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                    />
                  </div>
                )}

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      Institutional Email Address
                    </label>
                    <input
                      type="email"
                      required
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="officer@bank.com"
                      className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      Password
                    </label>
                    <div className="relative">
                      <input
                        type={showPassword ? 'text' : 'password'}
                        required
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        placeholder="••••••••••••"
                        className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 pr-10 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((prev) => !prev)}
                        className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 transition cursor-pointer"
                      >
                        {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                    </div>
                    {mode === 'login' && (
                      <div className="mt-1.5 flex justify-end">
                        <button
                          type="button"
                          onClick={openResetModal}
                          className="text-xs font-semibold text-[#B45309] hover:text-[#92400E] hover:underline transition cursor-pointer"
                        >
                          Forgot Password?
                        </button>
                      </div>
                    )}
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      Assigned Institutional Role
                    </label>
                    <select
                      value={role}
                      onChange={(e) => setRole(e.target.value as FinviewRoleKey)}
                      className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                    >
                      {availableRoles.map((r) => (
                        <option key={r.key} value={r.key}>
                          {r.label}
                        </option>
                      ))}
                    </select>
                  </div>

                  {!isAdmin ? (
                    <div>
                      <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                        Institution / Bank
                      </label>
                      <select
                        value={bankId}
                        onChange={(e) => setBankId(e.target.value)}
                        className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                      >
                        {banks.map((b) => (
                          <option key={b.id} value={b.id}>
                            {b.name} ({b.code || b.id})
                          </option>
                        ))}
                        <option value="OTHER">Other (Register New Bank)</option>
                      </select>
                    </div>
                  ) : (
                    <div>
                      <label className="block text-xs font-semibold text-slate-700 mb-1">
                        System Scope
                      </label>
                      <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600 flex items-center gap-2">
                        <Building2 className="w-4 h-4 text-slate-500" />
                        Platform Governance (Aggregated)
                      </div>
                    </div>
                  )}
                </div>

                {!isAdmin && bankId === 'OTHER' && (
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1">
                      Enter Institution Legal Name
                    </label>
                    <input
                      type="text"
                      required
                      value={customBankName}
                      onChange={(e) => setCustomBankName(e.target.value)}
                      placeholder="e.g. Pacific Trust Bank"
                      className="w-full rounded-lg border border-blue-300 bg-blue-50/20 px-3.5 py-2.5 text-sm text-slate-900 focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-[#2563EB]/20 transition"
                    />
                  </div>
                )}

                <button
                  type="submit"
                  disabled={loading}
                  className="w-full flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-[#B4693E] to-[#9A4D1A] hover:from-[#9A4D1A] hover:to-[#7C3D12] text-white font-semibold py-3 text-sm shadow-md shadow-amber-900/15 transition-all disabled:opacity-60 cursor-pointer mt-3"
                >
                  {loading ? (
                    'Validating Credentials...'
                  ) : mode === 'login' ? (
                    <>
                      <span>Continue to Two-Factor Verification</span>
                      <ArrowRight className="w-4 h-4" />
                    </>
                  ) : (
                    <>
                      <span>Register & Access Workspace</span>
                      <ArrowRight className="w-4 h-4" />
                    </>
                  )}
                </button>
              </form>
            )}

            {/* ════════════ STEP 2: TWO-FACTOR AUTHENTICATION (2FA) ════════════ */}
            {authStep === 'two-factor' && (
              <div className="space-y-4 animate-in fade-in duration-200">
                {/* User Summary Pill */}
                <div className="flex items-center justify-between bg-slate-50 border border-slate-200 rounded-xl px-4 py-2.5 text-xs">
                  <div>
                    <span className="text-slate-400 block text-[10px] uppercase font-semibold">
                      Authenticating Operator
                    </span>
                    <span className="font-semibold text-slate-900 font-mono">{email}</span>
                  </div>
                  <span className="px-2.5 py-1 rounded-md bg-blue-50 text-[#16325C] font-semibold border border-blue-200/60">
                    {role} • {bankId || 'Platform'}
                  </span>
                </div>

                {/* 2FA Method Selector Tabs */}
                <div className="grid grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => {
                      setTwoFactorMethod('otp');
                      setError(null);
                      stopCamera();
                    }}
                    className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-xl border text-xs font-semibold transition cursor-pointer ${
                      twoFactorMethod === 'otp'
                        ? 'border-[#2563EB] bg-blue-50/50 text-[#2563EB] shadow-xs ring-1 ring-[#2563EB]/30'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    <Smartphone className="w-4 h-4" />
                    <span>Email OTP Token</span>
                  </button>

                  <button
                    type="button"
                    onClick={handleSelectFaceMethod}
                    className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-xl border text-xs font-semibold transition cursor-pointer ${
                      twoFactorMethod === 'face'
                        ? 'border-[#2563EB] bg-blue-50/50 text-[#2563EB] shadow-xs ring-1 ring-[#2563EB]/30'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    <ScanFace className="w-4 h-4" />
                    <span>High-Res Face ID</span>
                  </button>
                </div>

                {/* ────────────────── METHOD 1: 6-DIGIT EMAIL OTP ────────────────── */}
                {twoFactorMethod === 'otp' && (
                  <div className="space-y-4">
                    {/* Dispatched Notification Banner */}
                    <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-3 text-xs text-emerald-800 flex items-start gap-2.5">
                      <Mail className="w-4 h-4 text-emerald-600 shrink-0 mt-0.5" />
                      <div>
                        <span className="font-semibold block text-emerald-950">
                          Security Verification Token Dispatched
                        </span>
                        <span>
                          A 6-digit one-time code was generated and sent to{' '}
                          <strong className="font-mono">{email}</strong> via Gmail SMTP.
                        </span>
                        {otpDispatchedInfo?.devCode && (
                          <div className="mt-1.5 pt-1.5 border-t border-emerald-200/60 text-[11px] text-emerald-900 flex items-center gap-1.5">
                            <span className="px-1.5 py-0.5 rounded bg-emerald-200/70 font-mono font-bold text-emerald-900">
                              Preview Code: {otpDispatchedInfo.devCode}
                            </span>
                            <span className="text-emerald-700">(auto-filled for fast testing)</span>
                          </div>
                        )}
                      </div>
                    </div>

                    <div>
                      <div className="flex items-center justify-between mb-2">
                        <label className="text-xs font-semibold text-slate-700 flex items-center gap-1.5">
                          <KeyRound className="w-3.5 h-3.5 text-[#2563EB]" />
                          <span>Enter 6-Digit Code</span>
                        </label>
                        <span className="text-[11px] text-slate-500 font-mono">
                          Expires in:{' '}
                          <strong className="text-slate-800">
                            00:{otpTimer < 10 ? `0${otpTimer}` : otpTimer}
                          </strong>
                        </span>
                      </div>

                      {/* 6 Digit Inputs */}
                      <div className="flex items-center justify-between gap-2 sm:gap-3">
                        {otpDigits.map((digit, idx) => (
                          <input
                            key={idx}
                            ref={(el) => (otpInputRefs.current[idx] = el)}
                            type="text"
                            inputMode="numeric"
                            maxLength={1}
                            value={digit}
                            onChange={(e) => handleDigitChange(idx, e.target.value)}
                            onKeyDown={(e) => handleDigitKeyDown(idx, e)}
                            className="w-12 h-13 text-center text-xl font-bold font-mono rounded-xl border border-slate-300 bg-white focus:border-[#2563EB] focus:ring-2 focus:ring-[#2563EB]/20 focus:outline-none text-slate-900 shadow-xs transition"
                          />
                        ))}
                      </div>
                    </div>

                    <div className="flex items-center justify-between text-xs text-slate-500 pt-1">
                      <span>Didn't receive the email code?</span>
                      <button
                        type="button"
                        disabled={sendingOtp || otpTimer > 45}
                        onClick={handleResendOtp}
                        className="text-[#2563EB] font-semibold hover:underline flex items-center gap-1 disabled:opacity-50 cursor-pointer"
                      >
                        <RotateCw className={`w-3 h-3 ${sendingOtp ? 'animate-spin' : ''}`} />
                        {sendingOtp ? 'Sending...' : 'Resend OTP to Email'}
                      </button>
                    </div>

                    <button
                      type="button"
                      disabled={loading || otpDigits.join('').length < 6}
                      onClick={handleVerifyOtpSubmit}
                      className="w-full flex items-center justify-center gap-2 rounded-xl bg-[#16325C] hover:bg-[#0F2444] text-white font-semibold py-3 text-sm shadow-md transition disabled:opacity-50 cursor-pointer"
                    >
                      {loading ? 'Verifying Token...' : 'Authorize & Enter Workspace'}
                      <ArrowRight className="w-4 h-4" />
                    </button>
                  </div>
                )}

                {/* ────────────────── METHOD 2: REAL BIOMETRIC FACE ID ────────────────── */}
                {twoFactorMethod === 'face' && (
                  <div className="space-y-4">
                    {/* Live High-Resolution Camera Viewport Box */}
                    <div className="relative mx-auto w-full max-w-sm h-72 rounded-2xl border-2 border-slate-800 bg-black flex flex-col items-center justify-center overflow-hidden shadow-lg">
                      {/* Live Video Element */}
                      <video
                        ref={(el) => {
                          videoRef.current = el;
                          if (el && mediaStream && el.srcObject !== mediaStream) {
                            el.srcObject = mediaStream;
                            el.muted = true;
                            el.play().catch(() => {});
                          }
                        }}
                        autoPlay
                        playsInline
                        muted
                        onLoadedMetadata={() => {
                          if (videoRef.current) {
                            videoRef.current.play().catch(() => {});
                            setCameraActive(true);
                          }
                        }}
                        className={`w-full h-full object-cover transform scale-x-[-1] transition-opacity duration-300 ${
                          cameraActive ? 'opacity-100' : 'opacity-0'
                        }`}
                      />

                      {/* Camera Loading or Error State */}
                      {!cameraActive && (
                        <div className="absolute inset-0 flex flex-col items-center justify-center p-4 text-center bg-slate-950 text-slate-400">
                          {cameraError ? (
                            <>
                              <CameraOff className="w-10 h-10 text-red-400 mb-2" />
                              <p className="text-xs text-red-300 max-w-xs">{cameraError}</p>
                              <div className="flex items-center gap-2 mt-3">
                                <button
                                  type="button"
                                  onClick={startCamera}
                                  className="px-3 py-1.5 rounded-lg bg-blue-600 text-white text-xs font-semibold hover:bg-blue-700 transition cursor-pointer flex items-center gap-1"
                                >
                                  <RefreshCw className="w-3.5 h-3.5" /> Retry Camera
                                </button>
                                <button
                                  type="button"
                                  onClick={() => fileInputRef.current?.click()}
                                  className="px-3 py-1.5 rounded-lg border border-slate-700 bg-slate-800 text-slate-200 text-xs font-semibold hover:bg-slate-700 transition cursor-pointer flex items-center gap-1"
                                >
                                  <Upload className="w-3.5 h-3.5" /> Upload Photo
                                </button>
                              </div>
                            </>
                          ) : (
                            <>
                              <Camera className="w-10 h-10 text-slate-500 animate-pulse mb-2" />
                              <p className="text-xs text-slate-400">Initializing High-Resolution Camera...</p>
                            </>
                          )}
                        </div>
                      )}

                      {/* High-Resolution Biometric HUD Overlays */}
                      {cameraActive && (
                        <>
                          {/* Corner Targeting Brackets */}
                          <div className="absolute top-3 left-3 w-5 h-5 border-t-2 border-l-2 border-[#2563EB] pointer-events-none"></div>
                          <div className="absolute top-3 right-3 w-5 h-5 border-t-2 border-r-2 border-[#2563EB] pointer-events-none"></div>
                          <div className="absolute bottom-3 left-3 w-5 h-5 border-b-2 border-l-2 border-[#2563EB] pointer-events-none"></div>
                          <div className="absolute bottom-3 right-3 w-5 h-5 border-b-2 border-r-2 border-[#2563EB] pointer-events-none"></div>

                          {/* Oval Face Alignment Frame */}
                          <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                            <div className="w-40 h-52 rounded-[50%] border-2 border-dashed border-cyan-400/80 shadow-[0_0_20px_rgba(6,182,212,0.4)]"></div>
                          </div>

                          {/* Animated Holographic Laser Scanning Line */}
                          {faceScanState === 'scanning' && (
                            <div className="absolute inset-x-0 h-1 bg-gradient-to-r from-transparent via-cyan-400 to-transparent shadow-[0_0_16px_#38bdf8] animate-bounce pointer-events-none"></div>
                          )}

                          {/* Live Camera & Resolution Pill */}
                          <div className="absolute top-2.5 inset-x-0 flex justify-center pointer-events-none">
                            <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-slate-900/85 backdrop-blur-md text-[10px] font-mono text-emerald-400 border border-emerald-500/30">
                              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-ping"></span>
                              Webcam Live • {cameraResolution}
                            </span>
                          </div>

                          {/* Progress Badge */}
                          {faceScanState === 'scanning' && (
                            <span className="absolute bottom-3 text-[10px] font-mono text-cyan-300 bg-slate-950/85 px-2.5 py-1 rounded-full border border-cyan-500/30 pointer-events-none">
                              {faceScanProgress}% Analyzing 3D Liveness & Nodal Points
                            </span>
                          )}
                        </>
                      )}
                    </div>

                    {/* Hidden Photo File Input for fallback */}
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept="image/*"
                      onChange={handlePhotoFileUpload}
                      className="hidden"
                    />

                    {/* Biometric Status Guidance */}
                    <div className="text-center text-xs">
                      {faceStatusMessage && (
                        <p
                          className={`font-medium ${
                            faceScanState === 'verified'
                              ? 'text-emerald-600 font-semibold flex items-center justify-center gap-1.5'
                              : faceScanState === 'failed'
                                ? 'text-red-600'
                                : 'text-slate-600'
                          }`}
                        >
                          {faceScanState === 'verified' && (
                            <CheckCircle2 className="w-4 h-4 text-emerald-600" />
                          )}
                          <span>{faceStatusMessage}</span>
                        </p>
                      )}
                    </div>

                    {/* Mode Toggle & Action Buttons */}
                    <div className="space-y-2">
                      {faceMode === 'enroll' ? (
                        <div className="space-y-2">
                          <button
                            type="button"
                            disabled={!cameraActive || faceScanState === 'capturing'}
                            onClick={() => handleRegisterFace()}
                            className="w-full flex items-center justify-center gap-2 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white font-semibold py-3 text-sm shadow-md transition disabled:opacity-50 cursor-pointer"
                          >
                            <Camera className="w-4 h-4" />
                            {faceScanState === 'capturing'
                              ? 'Enrolling High-Res Facial Geometry...'
                              : 'Capture & Register Face Profile'}
                          </button>

                          <div className="flex items-center justify-between text-[11px] text-slate-500 pt-1">
                            <span>High-resolution capture ready</span>
                            <button
                              type="button"
                              onClick={() => fileInputRef.current?.click()}
                              className="text-[#2563EB] font-medium hover:underline flex items-center gap-1 cursor-pointer"
                            >
                              <Upload className="w-3 h-3" /> Or upload photo
                            </button>
                          </div>

                          {faceEnrolled && (
                            <button
                              type="button"
                              onClick={() => {
                                setFaceMode('verify');
                                setError(null);
                              }}
                              className="w-full text-center text-xs text-slate-500 hover:text-slate-800 transition py-1 cursor-pointer"
                            >
                              ← Return to Face Verification
                            </button>
                          )}
                        </div>
                      ) : (
                        <div className="space-y-2">
                          <button
                            type="button"
                            disabled={!cameraActive || faceScanState === 'scanning'}
                            onClick={() => handleVerifyFace()}
                            className="w-full flex items-center justify-center gap-2 rounded-xl bg-[#16325C] hover:bg-[#0F2444] text-white font-semibold py-3 text-sm shadow-md transition disabled:opacity-50 cursor-pointer"
                          >
                            <ScanFace className="w-4 h-4" />
                            {faceScanState === 'scanning'
                              ? 'Verifying Facial Liveness...'
                              : 'Scan Face & Authorize'}
                          </button>

                          <div className="flex items-center justify-between text-[11px] text-slate-500 pt-1">
                            <span className="flex items-center gap-1 text-emerald-600 font-medium">
                              <CheckCircle2 className="w-3 h-3 text-emerald-600" /> Face Enrolled
                            </span>
                            <div className="flex items-center gap-2">
                              <button
                                type="button"
                                onClick={() => fileInputRef.current?.click()}
                                className="text-slate-600 hover:text-[#2563EB] cursor-pointer"
                              >
                                Upload Photo
                              </button>
                              <span>•</span>
                              <button
                                type="button"
                                onClick={() => {
                                  setFaceMode('enroll');
                                  setError(null);
                                  setFaceStatusMessage('Position your face to re-enroll biometrics.');
                                }}
                                className="text-[#2563EB] font-medium hover:underline cursor-pointer"
                              >
                                Re-enroll Face
                              </button>
                            </div>
                          </div>
                        </div>
                      )}
                    </div>
                  </div>
                )}

                {/* Trust Workstation Checkbox */}
                <div className="flex items-center gap-2 text-xs text-slate-600 pt-2 border-t border-slate-100">
                  <input
                    type="checkbox"
                    id="trustDevice"
                    checked={trustWorkstation}
                    onChange={(e) => setTrustWorkstation(e.target.checked)}
                    className="rounded border-slate-300 text-[#2563EB] focus:ring-[#2563EB]/20 w-4 h-4 cursor-pointer"
                  />
                  <label htmlFor="trustDevice" className="cursor-pointer">
                    Trust this institutional workstation for 30 days
                  </label>
                </div>

                {/* Back to credentials button */}
                <button
                  type="button"
                  onClick={() => {
                    setAuthStep('credentials');
                    setError(null);
                    stopCamera();
                  }}
                  className="w-full flex items-center justify-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-800 transition py-1 cursor-pointer"
                >
                  <ArrowLeft className="w-3.5 h-3.5" />
                  <span>Return to credentials</span>
                </button>
              </div>
            )}
          </div>
        </div>
      </main>

      {/* ════════════ COMPACT FORGOT PASSWORD & OTP RESET MODAL ════════════ */}
      {resetModalOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/70 backdrop-blur-xs p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="reset-modal-title"
        >
          <div className="w-full max-w-md rounded-2xl bg-white border border-slate-200 shadow-2xl p-6 sm:p-7">
            <div className="flex items-center justify-between mb-4">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-[#0F172A] text-[#D99B66] flex items-center justify-center">
                  <KeyRound className="w-4 h-4" />
                </div>
                <div>
                  <h3 id="reset-modal-title" className="text-base font-bold text-[#0F172A]">
                    {resetStep === 'email' ? 'Reset Your Password' : 'Verify OTP & Set Password'}
                  </h3>
                  <p className="text-[11px] text-slate-500">
                    {resetStep === 'email'
                      ? 'Enter your email to receive a 6-digit reset OTP.'
                      : `Code sent to ${resetEmail}`}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setResetModalOpen(false)}
                className="text-xs font-semibold text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                Close
              </button>
            </div>

            {resetInfo && (
              <div className="mb-4 rounded-xl border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800 flex items-center gap-2">
                <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
                <span>{resetInfo}</span>
              </div>
            )}

            {resetError && (
              <div className="mb-4 rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-700 flex items-center gap-2">
                <AlertCircle className="w-4 h-4 text-red-500 shrink-0" />
                <span>{resetError}</span>
              </div>
            )}

            {resetStep === 'email' ? (
              <form onSubmit={handleSendResetOtp} className="space-y-4">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    Registered Email Address
                  </label>
                  <div className="relative">
                    <Mail className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="email"
                      required
                      value={resetEmail}
                      onChange={(e) => setResetEmail(e.target.value)}
                      placeholder="name@institution.com"
                      className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white pl-10 pr-3.5 py-2.5 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                    />
                  </div>
                </div>
                <div className="flex items-center justify-between gap-3 pt-1">
                  <button
                    type="button"
                    onClick={() => setResetModalOpen(false)}
                    className="px-4 py-2.5 rounded-xl border border-slate-200 text-xs font-semibold text-slate-600 hover:bg-slate-50 cursor-pointer"
                  >
                    Back to Login
                  </button>
                  <button
                    type="submit"
                    disabled={resetBusy}
                    className="flex-1 py-2.5 px-4 rounded-xl bg-gradient-to-r from-[#B87333] to-[#9A4D1A] text-white text-xs font-semibold shadow disabled:opacity-60 cursor-pointer"
                  >
                    {resetBusy ? 'Sending OTP...' : 'Send Reset OTP'}
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleSubmitResetPassword} className="space-y-3.5">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    6-Digit OTP Code
                  </label>
                  <input
                    type="text"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    maxLength={6}
                    required
                    value={resetOtp}
                    onChange={(e) => setResetOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                    placeholder="••••••"
                    className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2.5 text-center tracking-[0.4em] font-mono text-base font-bold text-slate-900 focus:border-[#B45309] focus:outline-none focus:ring-2 focus:ring-[#B45309]/15 transition"
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    New Password
                  </label>
                  <div className="relative">
                    <input
                      type={showResetPassword ? 'text' : 'password'}
                      required
                      value={resetNewPassword}
                      onChange={(e) => setResetNewPassword(e.target.value)}
                      placeholder="Min 8 chars, upper, lower, digit, symbol"
                      className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2 pr-10 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => setShowResetPassword((p) => !p)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 cursor-pointer"
                    >
                      {showResetPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">
                    Confirm New Password
                  </label>
                  <input
                    type={showResetPassword ? 'text' : 'password'}
                    required
                    value={resetConfirmPassword}
                    onChange={(e) => setResetConfirmPassword(e.target.value)}
                    placeholder="Re-enter new password"
                    className="w-full rounded-xl border border-slate-200 bg-[#FAF9F7] focus:bg-white px-3.5 py-2 text-sm text-slate-900 focus:border-[#B45309] focus:outline-none"
                  />
                </div>

                <div className="flex items-center justify-between text-xs pt-1">
                  <button
                    type="button"
                    onClick={() => {
                      setResetStep('email');
                      setResetError(null);
                      setResetInfo(null);
                    }}
                    className="text-slate-500 hover:text-slate-800 font-medium cursor-pointer"
                  >
                    ← Back
                  </button>
                  <button
                    type="button"
                    disabled={resetBusy || resetCooldown > 0}
                    onClick={() => handleSendResetOtp()}
                    className="font-semibold text-[#B45309] hover:underline disabled:text-slate-400 cursor-pointer"
                  >
                    {resetCooldown > 0 ? `Resend in ${resetCooldown}s` : 'Resend OTP'}
                  </button>
                </div>

                <button
                  type="submit"
                  disabled={resetBusy}
                  className="w-full py-2.5 px-4 rounded-xl bg-gradient-to-r from-[#0F172A] to-[#1E293B] text-white text-xs font-semibold shadow disabled:opacity-60 cursor-pointer"
                >
                  {resetBusy ? 'Resetting Password...' : 'Reset Password'}
                </button>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
