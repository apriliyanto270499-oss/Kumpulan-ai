const SERVER_URL_STORAGE_KEY = 'kumpulan_ai_server_url';

export const DEFAULT_APK_BACKEND_URL =
  'https://ais-pre-2qjtn7i6g2vohi52myaz4g-1061359989635.asia-east1.run.app';

export function isNativeApp(): boolean {
  if (typeof window === 'undefined') return false;
  const win = window as unknown as {
    Capacitor?: { isNativePlatform?: () => boolean; getPlatform?: () => string };
  };
  if (win.Capacitor?.isNativePlatform?.()) return true;
  return window.location.protocol === 'capacitor:';
}

export function normalizeBaseUrl(raw: string): string {
  const trimmed = (raw || '').trim().replace(/\/+$/, '');
  if (!trimmed) return '';
  if (!/^https?:\/\//i.test(trimmed)) return '';
  try {
    const parsed = new URL(trimmed);
    return `${parsed.protocol}//${parsed.host}${parsed.pathname}`.replace(/\/+$/, '');
  } catch {
    return '';
  }
}

export function getSavedServerUrl(): string {
  if (typeof window === 'undefined') return '';
  try {
    return normalizeBaseUrl(localStorage.getItem(SERVER_URL_STORAGE_KEY) || '');
  } catch {
    return '';
  }
}

export function setSavedServerUrl(url: string): string {
  const normalized = normalizeBaseUrl(url);
  if (typeof window !== 'undefined') {
    try {
      if (normalized) {
        localStorage.setItem(SERVER_URL_STORAGE_KEY, normalized);
      } else {
        localStorage.removeItem(SERVER_URL_STORAGE_KEY);
      }
    } catch {
      // ignore storage errors
    }
  }
  return normalized;
}

export function getApiBaseUrl(): string {
  const custom = getSavedServerUrl();
  if (custom) return custom;

  const envUrl = normalizeBaseUrl((import.meta.env.VITE_API_BASE_URL as string) || '');
  if (isNativeApp()) {
    return envUrl || DEFAULT_APK_BACKEND_URL;
  }

  return '';
}

export function apiUrl(path: string): string {
  const cleanPath = path.startsWith('/') ? path : `/${path}`;
  const base = getApiBaseUrl();
  return base ? `${base}${cleanPath}` : cleanPath;
}
