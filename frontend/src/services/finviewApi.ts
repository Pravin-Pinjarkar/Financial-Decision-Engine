import { apiUrl } from '@/lib/apiConfig';
import type {
  AlertRecord,
  ApprovalRecord,
  AuditLogRecord,
  BankRecord,
  FinviewSession,
  RecommendationItem,
} from '@/types/finview';

export const SESSION_STORAGE_KEY = 'finview_session_v1';

export function getStoredSession(): FinviewSession | null {
  try {
    const raw = localStorage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as FinviewSession;
    if (!parsed?.token) return null;

    try {
      const parts = parsed.token.split('.');
      if (parts.length === 3) {
        const payloadJson = JSON.parse(atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')));
        if (payloadJson.exp && payloadJson.exp * 1000 < Date.now()) {
          console.warn('[FinView] Stored session token is expired, clearing.');
          localStorage.removeItem(SESSION_STORAGE_KEY);
          return null;
        }
      }
    } catch {
      // Keep parsed session if atob decode fails
    }

    return parsed;
  } catch {
    return null;
  }
}

export function getAuthToken(): string | null {
  return getStoredSession()?.token ?? null;
}

export async function apiRequest<T = any>(
  url: string,
  options: RequestInit & { rawText?: boolean } = {},
): Promise<T> {
  const isPublicAuthEndpoint =
    url.includes('/api/auth/login') ||
    url.includes('/api/auth/register') ||
    url.includes('/api/auth/banks') ||
    url.includes('/api/auth/otp') ||
    url.includes('/api/auth/face') ||
    url.includes('/api/auth/forgot-password') ||
    url.includes('/api/auth/verify-reset-otp') ||
    url.includes('/api/auth/reset-password') ||
    url.includes('/api/auth/password-reset');
  const token = isPublicAuthEndpoint ? null : getAuthToken();
  const headers = new Headers(options.headers || {});
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  if (
    options.body &&
    !(options.body instanceof FormData) &&
    !headers.has('Content-Type')
  ) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(apiUrl(url), {
    ...options,
    headers,
  });

  const isAuthEndpoint =
    url.includes('/api/auth/login') ||
    url.includes('/api/auth/register') ||
    url.includes('/api/auth/otp') ||
    url.includes('/api/auth/face') ||
    url.includes('/api/auth/forgot-password') ||
    url.includes('/api/auth/verify-reset-otp') ||
    url.includes('/api/auth/reset-password') ||
    url.includes('/api/auth/password-reset');
  if (response.status === 401 && !isAuthEndpoint) {
    console.warn('[FinView Auth] 401 Unauthorized received for URL:', url);
    let eventName = 'finview:unauthorized';
    try {
      const cloned = await response.clone().json();
      if (cloned?.error === 'SESSION_EXPIRED') {
        eventName = 'finview:session-expired';
      }
    } catch {
      // ignore json parse failure
    }
    window.dispatchEvent(new CustomEvent(eventName));
  }

  if (!response.ok) {
    const errText = await response.text().catch(() => '');
    let parsedMessage = errText;
    try {
      const json = JSON.parse(errText);
      parsedMessage = json.message || json.detail || json.error || errText;
    } catch {
      // keep raw text
    }
    throw new Error(parsedMessage || `Request failed with status ${response.status}`);
  }

  if (options.rawText) {
    return (await response.text()) as unknown as T;
  }
  const text = await response.text();
  if (!text) return undefined as unknown as T;
  return JSON.parse(text) as T;
}

export const finviewApi = {
  getBanks: () => apiRequest<BankRecord[]>('/api/auth/banks'),

  login: (payload: {
    email: string;
    password: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) =>
    apiRequest<FinviewSession>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  register: (payload: {
    email: string;
    password: string;
    displayName: string;
    role: string;
    bankId?: string;
    customBankName?: string;
    faceData?: string;
  }) =>
    apiRequest<FinviewSession>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  sendOtp: (payload: { email: string; password?: string }) =>
    apiRequest<{ success: boolean; message: string; email: string; expiresInSeconds: number; devCode?: string }>(
      '/api/auth/otp/send',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    ),

  verifyOtp: (payload: {
    email: string;
    password: string;
    code: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) =>
    apiRequest<FinviewSession>('/api/auth/otp/verify', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  getFaceStatus: (email: string) =>
    apiRequest<{ faceRegistered: boolean; faceRegisteredAt?: string }>(
      `/api/auth/face/status?email=${encodeURIComponent(email)}`,
    ),

  registerFace: (payload: { email: string; password: string; faceData: string }) =>
    apiRequest<{ success: boolean; message: string; faceRegisteredAt?: string }>(
      '/api/auth/face/register',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    ),

  verifyFace: (payload: {
    email: string;
    password: string;
    faceFrame: string;
    role: string;
    bankId?: string;
    customBankName?: string;
  }) =>
    apiRequest<FinviewSession>('/api/auth/face/verify', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  me: () => apiRequest<FinviewSession>('/api/auth/me'),

  health: () =>
    apiRequest<{
      status: string;
      platform: string;
      mongodb: string;
      highsSolverService: string;
      timestamp: string;
    }>('/api/finview/health'),

  getDashboard: () => apiRequest<any>('/api/finview/dashboard'),

  getRecommendations: (background = false) =>
    apiRequest<RecommendationItem[]>('/api/finview/recommendations', {
      headers: background ? { 'X-Finview-Background': 'true' } : undefined,
    }),

  getApprovals: () => apiRequest<ApprovalRecord[]>('/api/finview/approvals'),

  decideRecommendation: (
    key: string,
    payload: { decision: 'APPROVE' | 'REJECT' | 'MODIFY'; notes?: string; modifiedParameters?: Record<string, unknown> },
  ) =>
    apiRequest<ApprovalRecord>(`/api/finview/recommendations/${encodeURIComponent(key)}/decide`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  getAlerts: () => apiRequest<AlertRecord[]>('/api/finview/alerts'),

  ackAlert: (id: string) =>
    apiRequest<AlertRecord>(`/api/finview/alerts/${encodeURIComponent(id)}/ack`, {
      method: 'POST',
    }),

  getAuditLogs: () => apiRequest<AuditLogRecord[]>('/api/finview/audit'),

  exportCsvReport: () => apiRequest<string>('/api/finview/reports/export', { rawText: true }),

  getAdminDashboard: () => apiRequest<any>('/api/finview/admin/dashboard'),

  getAdminBanks: () => apiRequest<BankRecord[]>('/api/finview/admin/banks'),

  createAdminBank: (payload: { id?: string; name: string; code?: string; country?: string; baseCurrency?: string }) =>
    apiRequest<BankRecord>('/api/finview/admin/banks', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  getAdminUsers: () => apiRequest<any[]>('/api/finview/admin/users'),

  updateAdminUser: (id: string, payload: { role?: string; active?: boolean }) =>
    apiRequest<any>(`/api/finview/admin/users/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    }),

  forgotPassword: (email: string) =>
    apiRequest<{ sent: boolean; message: string; resendCooldownSeconds: number; expiresInSeconds: number }>(
      '/api/auth/forgot-password',
      {
        method: 'POST',
        body: JSON.stringify({ email }),
      },
    ),

  resetPassword: (payload: { email: string; otp: string; newPassword: string }) =>
    apiRequest<{ success: boolean; message: string }>(
      '/api/auth/reset-password',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    ),

  sendPasswordResetOtp: (email: string) =>
    apiRequest<{ sent: boolean; message: string; resendCooldownSeconds: number; expiresInSeconds: number }>(
      '/api/auth/password-reset/send-otp',
      {
        method: 'POST',
        body: JSON.stringify({ email }),
      },
    ),

  verifyPasswordResetOtp: (email: string, otp: string) =>
    apiRequest<{ verified: boolean; message: string; resetToken: string }>(
      '/api/auth/verify-reset-otp',
      {
        method: 'POST',
        body: JSON.stringify({ email, otp }),
      },
    ),

  confirmPasswordReset: (payload: {
    email: string;
    resetToken: string;
    newPassword: string;
    confirmPassword: string;
  }) =>
    apiRequest<{ success: boolean; message: string }>(
      '/api/auth/reset-password',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    ),
};

