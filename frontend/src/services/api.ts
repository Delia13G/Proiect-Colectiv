import axios, {
  AxiosError,
  AxiosHeaders,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from 'axios';

declare module 'axios' {
  export interface AxiosRequestConfig {
    skipUnauthorizedHandler?: boolean;
  }
}

export interface ApiValidationViolation {
  field?: string;
  message: string;
}

export interface ApiAuthHandlers {
  getAccessToken?: () => string | null | undefined;
  onUnauthorized?: (error: ApiError) => void;
}

export type ApiErrorCode =
  | 'CANCELED'
  | 'TIMEOUT'
  | 'NETWORK_ERROR'
  | 'HTTP_ERROR'
  | 'UNKNOWN';

export class ApiError extends Error {
  readonly status: number | null;
  readonly code: ApiErrorCode;
  readonly data: unknown;
  readonly violations: ApiValidationViolation[];
  readonly isCanceled: boolean;
  readonly isTimeout: boolean;
  readonly isNetworkError: boolean;
  readonly originalError?: unknown;

  constructor(params: {
    message: string;
    status?: number | null;
    code: ApiErrorCode;
    data?: unknown;
    violations?: ApiValidationViolation[];
    isCanceled?: boolean;
    isTimeout?: boolean;
    isNetworkError?: boolean;
    originalError?: unknown;
  }) {
    super(params.message);
    Object.setPrototypeOf(this, new.target.prototype);
    this.name = 'ApiError';
    this.status = params.status ?? null;
    this.code = params.code;
    this.data = params.data;
    this.violations = params.violations ?? [];
    this.isCanceled = Boolean(params.isCanceled);
    this.isTimeout = Boolean(params.isTimeout);
    this.isNetworkError = Boolean(params.isNetworkError);
    this.originalError = params.originalError;
  }
}

const DEFAULT_TIMEOUT_MS = 15_000;

const resolveApiBaseUrl = (): string => {
  const configured = import.meta.env.VITE_API_BASE_URL?.trim();
  if (configured) {
    return configured.replace(/\/+$/, '');
  }
  return '';
};

export const API_BASE_URL = resolveApiBaseUrl();

export const resolveWsUrl = (path: string): string => {
  const cleanPath = path.startsWith('/') ? path : `/${path}`;
  if (API_BASE_URL) {
    return `${API_BASE_URL.replace(/^http/i, 'ws')}${cleanPath}`;
  }
  if (typeof window === 'undefined') {
    return `ws://localhost:8080${cleanPath}`;
  }
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${protocol}//${window.location.host}${cleanPath}`;
};

let authHandlers: ApiAuthHandlers = {};

export const configureApiAuth = (handlers: ApiAuthHandlers): void => {
  authHandlers = { ...authHandlers, ...handlers };
};

export const resetApiAuth = (): void => {
  authHandlers = {};
};

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === 'object' && value !== null;

const extractViolations = (data: unknown): ApiValidationViolation[] => {
  if (!isRecord(data)) return [];
  const result: ApiValidationViolation[] = [];

  if (Array.isArray(data.violations)) {
    for (const item of data.violations) {
      if (!isRecord(item) || typeof item.message !== 'string') continue;
      const msg = item.message.trim();
      if (!msg) continue;
      result.push({
        field: typeof item.field === 'string' ? item.field.trim() : undefined,
        message: msg,
      });
    }
  }

  if (isRecord(data.fieldErrors)) {
    for (const [field, rawMsg] of Object.entries(data.fieldErrors)) {
      if (typeof rawMsg !== 'string') continue;
      const msg = rawMsg.trim();
      if (!msg) continue;
      result.push({ field, message: msg });
    }
  }

  return result;
};

const extractServerMessage = (
  data: unknown,
  violations: readonly ApiValidationViolation[]
): string | null => {
  if (typeof data === 'string' && data.trim()) {
    return data.trim();
  }
  if (isRecord(data)) {
    const candidates = [data.message, data.detail, data.error, data.title];
    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        return candidate.trim();
      }
    }
  }
  if (violations.length > 0 && violations[0]?.message) {
    return violations[0].message;
  }
  return null;
};

export const isApiError = (error: unknown): error is ApiError => error instanceof ApiError;

export const isRequestCanceled = (error: unknown): boolean =>
  axios.isCancel(error) || (error instanceof ApiError && error.isCanceled);

export const normalizeApiError = (error: unknown): ApiError => {
  if (error instanceof ApiError) return error;

  if (axios.isCancel(error)) {
    return new ApiError({
      message: 'Request was canceled.',
      code: 'CANCELED',
      isCanceled: true,
      originalError: error,
    });
  }

  if (axios.isAxiosError(error)) {
    const axiosErr = error as AxiosError<unknown>;
    const status = axiosErr.response?.status ?? null;
    const data = axiosErr.response?.data;

    if (axiosErr.code === 'ECONNABORTED' || axiosErr.code === 'ETIMEDOUT') {
      return new ApiError({
        message: 'The request timed out. Please try again.',
        status,
        code: 'TIMEOUT',
        isTimeout: true,
        originalError: error,
      });
    }

    if (!axiosErr.response) {
      return new ApiError({
        message: 'Unable to reach the server. Check your internet connection.',
        status: null,
        code: 'NETWORK_ERROR',
        isNetworkError: true,
        originalError: error,
      });
    }

    const violations = extractViolations(data);
    const serverMessage = extractServerMessage(data, violations);
    const fallbackMessage =
      status === 401
        ? 'Your session has expired. Please sign in again.'
        : status === 403
          ? 'You do not have permission to perform this action.'
          : status === 404
            ? 'The requested resource was not found.'
            : status !== null && status >= 500
              ? 'Server error. Please try again shortly.'
              : `Request failed (${status}).`;

    return new ApiError({
      message: serverMessage ?? fallbackMessage,
      status,
      code: 'HTTP_ERROR',
      data,
      violations,
      originalError: error,
    });
  }

  return new ApiError({
    message: error instanceof Error && error.message ? error.message : 'Unexpected error occurred.',
    code: 'UNKNOWN',
    originalError: error,
  });
};

export const getApiErrorMessage = (
  error: unknown,
  fallback = 'Something went wrong. Please try again.'
): string => {
  const normalized = normalizeApiError(error);
  return normalized.message || fallback;
};

const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: DEFAULT_TIMEOUT_MS,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const headers = AxiosHeaders.from(config.headers);

  if (typeof FormData !== 'undefined' && config.data instanceof FormData) {
    headers.delete('Content-Type');
  }

  const token = (
    authHandlers.getAccessToken?.() ??
    (typeof localStorage !== 'undefined' ? localStorage.getItem('token') : null)
  )?.trim();

  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  config.headers = headers;
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    const normalized = normalizeApiError(error);
    const requestConfig = axios.isAxiosError(error)
      ? (error.config as AxiosRequestConfig | undefined)
      : undefined;

    if (
      normalized.status === 401 &&
      !normalized.isCanceled &&
      !requestConfig?.skipUnauthorizedHandler
    ) {
      try {
        authHandlers.onUnauthorized?.(normalized);
      } catch {
        // Ignore auth handler errors so original ApiError still propagates
      }
    }

    return Promise.reject(normalized);
  }
);

export default api;