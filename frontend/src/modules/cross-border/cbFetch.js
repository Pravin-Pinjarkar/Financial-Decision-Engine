import { getAuthToken } from '@/services/finviewApi';

export async function cbFetch(url, options = {}) {
  const token = getAuthToken();
  const headers = new Headers(options.headers || {});
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  const response = await fetch(url, { ...options, headers });
  if (response.status === 401) {
    let eventName = 'finview:unauthorized';
    try {
      const cloned = await response.clone().json();
      if (cloned?.error === 'SESSION_EXPIRED') {
        eventName = 'finview:session-expired';
      }
    } catch {
      // ignore
    }
    window.dispatchEvent(new CustomEvent(eventName));
  }
  return response;
}

