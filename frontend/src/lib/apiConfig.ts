const rawBase = (import.meta.env.VITE_API_BASE_URL || '').trim().replace(/\/+$/, '');

export const API_ORIGIN = rawBase;

export function apiUrl(path: string): string {
  if (!path) return rawBase;
  if (/^https?:\/\//i.test(path)) return path;
  const normalized = path.startsWith('/') ? path : `/${path}`;
  return `${rawBase}${normalized}`;
}

export function wsUrl(path = '/ws'): string {
  const normalized = path.startsWith('/') ? path : `/${path}`;
  return `${rawBase}${normalized}`;
}
