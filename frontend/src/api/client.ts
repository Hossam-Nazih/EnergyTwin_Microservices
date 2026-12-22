import type {
  AccuracyDto,
  AlertDto,
  AlertStatus,
  BuildingDto,
  ComparisonDto,
  ImportJobDto,
  ObservationDto,
  PageResponse,
  PredictionDto,
  QualityReportDto,
  ThresholdDto,
  ThresholdRequest,
  TokenResponse,
  UserDto,
} from '../types';

export const API_BASE_URL =
  (import.meta.env.VITE_API_BASE_URL as string | undefined) || 'http://localhost:8080';

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

// The short-lived access token lives only in memory. The long-lived refresh token is an HttpOnly
// cookie set by the server: a script running in the page cannot read it (it is not in localStorage).
let accessToken: string | null = null;

export function getAccessToken(): string | null {
  return accessToken;
}

export function setTokens(tokens: TokenResponse): void {
  accessToken = tokens.accessToken;
}

export function clearTokens(): void {
  accessToken = null;
}

/** Tells the server to cancel the refresh token (and delete the cookie), then forgets the access token. */
export async function logoutOnServer(): Promise<void> {
  try {
    await fetch(`${API_BASE_URL}/api/auth/logout`, { method: 'POST', credentials: 'include' });
  } catch {
    // offline: the local token is still dropped below
  }
  clearTokens();
}

function secondsLeft(token: string): number {
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))) as { exp: number };
    return payload.exp - Date.now() / 1000;
  } catch {
    return 0;
  }
}

/** A token that is valid for at least 30 more seconds (refreshes it first if needed). Used before each WebSocket connection. */
export async function getFreshAccessToken(): Promise<string | null> {
  const t = accessToken;
  if (t && secondsLeft(t) > 30) return t;
  return refreshAccessToken();
}

let refreshPromise: Promise<string | null> | null = null;

export async function refreshAccessToken(): Promise<string | null> {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const res = await fetch(`${API_BASE_URL}/api/auth/refresh`, {
          method: 'POST',
          credentials: 'include', // sends the HttpOnly cookie
        });
        if (!res.ok) {
          clearTokens();
          return null;
        }
        const data = (await res.json()) as TokenResponse;
        setTokens(data);
        return data.accessToken;
      } catch {
        clearTokens();
        return null;
      } finally {
        refreshPromise = null;
      }
    })();
  }
  return refreshPromise;
}

async function parseErrorMessage(res: Response): Promise<string> {
  try {
    const body = (await res.json()) as { message?: string; error?: string };
    return body.message || body.error || `HTTP ${res.status}`;
  } catch {
    return `HTTP ${res.status} ${res.statusText}`;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  retryOn401 = true,
): Promise<T> {
  const headers = new Headers(options.headers || {});
  const token = getAccessToken();
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const res = await fetch(`${API_BASE_URL}${path}`, { ...options, headers, credentials: 'include' });

  if (res.status === 401 && retryOn401 && !path.startsWith('/api/auth/')) {
    const nextToken = await refreshAccessToken();
    if (nextToken) {
      headers.set('Authorization', `Bearer ${nextToken}`);
      const retried = await fetch(`${API_BASE_URL}${path}`, { ...options, headers, credentials: 'include' });
      if (retried.ok) {
        if (retried.status === 204) return undefined as T;
        return (await retried.json()) as T;
      }
      throw new ApiError(retried.status, await parseErrorMessage(retried));
    }
  }

  if (!res.ok) {
    throw new ApiError(res.status, await parseErrorMessage(res));
  }
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

export const api = {
  login: (username: string, password: string) =>
    request<TokenResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }, false),

  register: (username: string, email: string, password: string) =>
    request<UserDto>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify({ username, email, password }),
    }, false),

  me: () => request<UserDto>('/api/auth/me'),

  listBuildings: () => request<BuildingDto[]>('/api/buildings'),

  createBuilding: (payload: {
    code: string;
    name: string;
    timezone: string;
    stepMinutes: number;
    unit: string;
  }) =>
    request<BuildingDto>('/api/buildings', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  buildingQuality: (id: number) => request<QualityReportDto>(`/api/buildings/${id}/quality`),

  observations: (buildingId: number, size = 100, page = 0) =>
    request<PageResponse<ObservationDto>>(
      `/api/observations?buildingId=${buildingId}&page=${page}&size=${size}`,
    ),

  importCsv: (buildingId: number, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return request<ImportJobDto>(`/api/data/import?buildingId=${buildingId}`, {
      method: 'POST',
      body: form,
    });
  },

  importJob: (jobId: string) => request<ImportJobDto>(`/api/data/import/${jobId}`),

  predict: (buildingId: number, model: string) =>
    request<PredictionDto>('/api/predictions', {
      method: 'POST',
      body: JSON.stringify({ buildingId, model }),
    }),

  listPredictions: (buildingId: number, page = 0, size = 10) =>
    request<PageResponse<PredictionDto>>(
      `/api/predictions?buildingId=${buildingId}&page=${page}&size=${size}`,
    ),

  compareModels: (buildingId: number, modelA: string, modelB: string) =>
    request<ComparisonDto>('/api/predictions/compare', {
      method: 'POST',
      body: JSON.stringify({ buildingId, modelA, modelB }),
    }),

  accuracy: (buildingId: number, window = 100) =>
    request<AccuracyDto>(`/api/predictions/accuracy?buildingId=${buildingId}&window=${window}`),

  listThresholds: (buildingId?: string) => {
    const qs = buildingId ? `?buildingId=${encodeURIComponent(buildingId)}` : '';
    return request<ThresholdDto[]>(`/api/thresholds${qs}`);
  },

  createThreshold: (payload: ThresholdRequest) =>
    request<ThresholdDto>('/api/thresholds', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateThreshold: (id: number, payload: ThresholdRequest) =>
    request<ThresholdDto>(`/api/thresholds/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  deleteThreshold: (id: number) =>
    request<void>(`/api/thresholds/${id}`, {
      method: 'DELETE',
    }),

  listAlerts: (params: { buildingId?: string; status?: AlertStatus | ''; page?: number; size?: number }) => {
    const search = new URLSearchParams();
    if (params.buildingId) search.set('buildingId', params.buildingId);
    if (params.status) search.set('status', params.status);
    search.set('page', String(params.page ?? 0));
    search.set('size', String(params.size ?? 20));
    return request<PageResponse<AlertDto>>(`/api/alerts?${search.toString()}`);
  },

  acknowledgeAlert: (id: number) =>
    request<AlertDto>(`/api/alerts/${id}/ack`, {
      method: 'PATCH',
    }),
};

