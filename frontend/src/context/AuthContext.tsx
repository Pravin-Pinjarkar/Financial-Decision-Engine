import React, { createContext, useContext, useEffect, useState, useCallback, useRef } from 'react';
import type { FinviewSession } from '@/types/finview';
import { SESSION_STORAGE_KEY, finviewApi, getStoredSession } from '@/services/finviewApi';

const INACTIVITY_LIMIT_MS = 15 * 60 * 1000; // 15 minutes
const LAST_ACTIVITY_KEY = 'finview_last_activity_v1';

interface AuthContextValue {
  session: FinviewSession | null;
  loading: boolean;
  sessionExpired: boolean;
  clearSessionExpired: () => void;
  login: (payload: {
    email: string;
    password: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) => Promise<FinviewSession>;
  verifyOtp: (payload: {
    email: string;
    password: string;
    code: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) => Promise<FinviewSession>;
  verifyFace: (payload: {
    email: string;
    password: string;
    faceFrame: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) => Promise<FinviewSession>;
  register: (payload: {
    email: string;
    password: string;
    displayName: string;
    role: string;
    bankId?: string;
    customBankName?: string;
    faceData?: string;
  }) => Promise<FinviewSession>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<FinviewSession | null>(() => getStoredSession());
  const [loading, setLoading] = useState(false);
  const [sessionExpired, setSessionExpired] = useState(false);
  const lastActivityRef = useRef<number>(Date.now());

  const persistSession = useCallback((next: FinviewSession | null) => {
    setSession(next);
    if (next) {
      const now = Date.now();
      lastActivityRef.current = now;
      localStorage.setItem(LAST_ACTIVITY_KEY, String(now));
      localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(next));
      setSessionExpired(false);
    } else {
      localStorage.removeItem(SESSION_STORAGE_KEY);
      localStorage.removeItem(LAST_ACTIVITY_KEY);
    }
  }, []);

  const clearSessionExpired = useCallback(() => {
    setSessionExpired(false);
  }, []);

  const logout = useCallback(() => {
    setSessionExpired(false);
    persistSession(null);
  }, [persistSession]);

  useEffect(() => {
    const onUnauthorized = () => {
      console.warn('[FinView AuthContext] 401 Unauthorized detected from backend API.');
    };
    const onSessionExpired = () => {
      console.warn('[FinView AuthContext] Session expired due to 15 minutes of inactivity.');
      persistSession(null);
      setSessionExpired(true);
    };
    window.addEventListener('finview:unauthorized', onUnauthorized);
    window.addEventListener('finview:session-expired', onSessionExpired);
    return () => {
      window.removeEventListener('finview:unauthorized', onUnauthorized);
      window.removeEventListener('finview:session-expired', onSessionExpired);
    };
  }, [persistSession]);

  useEffect(() => {
    if (!session) return;

    const storedLast = Number(localStorage.getItem(LAST_ACTIVITY_KEY) || 0);
    if (storedLast > 0 && Date.now() - storedLast > INACTIVITY_LIMIT_MS) {
      persistSession(null);
      setSessionExpired(true);
      return;
    }

    const recordActivity = () => {
      const now = Date.now();
      // Throttle localStorage writes to once per 5 seconds
      if (now - lastActivityRef.current > 5000) {
        localStorage.setItem(LAST_ACTIVITY_KEY, String(now));
      }
      lastActivityRef.current = now;
    };

    const events: (keyof WindowEventMap)[] = [
      'mousemove',
      'mousedown',
      'keydown',
      'touchstart',
      'scroll',
    ];
    events.forEach((evt) => window.addEventListener(evt, recordActivity, { passive: true }));

    const checkExpiry = () => {
      const last = Math.max(
        lastActivityRef.current,
        Number(localStorage.getItem(LAST_ACTIVITY_KEY) || 0),
      );
      if (Date.now() - last > INACTIVITY_LIMIT_MS) {
        persistSession(null);
        setSessionExpired(true);
      }
    };

    const interval = window.setInterval(checkExpiry, 15000);
    window.addEventListener('focus', checkExpiry);
    return () => {
      events.forEach((evt) => window.removeEventListener(evt, recordActivity));
      window.clearInterval(interval);
      window.removeEventListener('focus', checkExpiry);
    };
  }, [session, persistSession]);

  const login = useCallback(
    async (payload: {
      email: string;
      password: string;
      role: string;
      bankId?: string;
      customBankName?: string;
    }) => {
      setLoading(true);
      try {
        const res = await finviewApi.login(payload);
        persistSession(res);
        return res;
      } finally {
        setLoading(false);
      }
    },
    [persistSession],
  );

  const verifyOtp = useCallback(
    async (payload: {
      email: string;
      password: string;
      code: string;
      role: string;
      bankId?: string;
      customBankName?: string;
    }) => {
      setLoading(true);
      try {
        const res = await finviewApi.verifyOtp(payload);
        persistSession(res);
        return res;
      } finally {
        setLoading(false);
      }
    },
    [persistSession],
  );

  const verifyFace = useCallback(
    async (payload: {
      email: string;
      password: string;
      faceFrame: string;
      role: string;
      bankId?: string;
      customBankName?: string;
    }) => {
      setLoading(true);
      try {
        const res = await finviewApi.verifyFace(payload);
        persistSession(res);
        return res;
      } finally {
        setLoading(false);
      }
    },
    [persistSession],
  );

  const register = useCallback(
    async (payload: {
      email: string;
      password: string;
      displayName: string;
      role: string;
      bankId?: string;
      customBankName?: string;
    }) => {
      setLoading(true);
      try {
        // Do not auto-login or persist session on registration; user must sign in manually with 2FA.
        return await finviewApi.register(payload);
      } finally {
        setLoading(false);
      }
    },
    [],
  );

  return (
    <AuthContext.Provider
      value={{ session, loading, sessionExpired, clearSessionExpired, login, verifyOtp, verifyFace, register, logout }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return ctx;
}

