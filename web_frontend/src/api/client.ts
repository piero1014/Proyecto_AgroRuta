/**
 * Cliente REST del backend AgroRuta (`/api/v1`, ver contracts/api-conventions.md).
 * Un único punto define la URL base: VITE_API_BASE_URL (por defecto http://localhost:8080).
 */

export interface ApiErrorDetail {
  field?: string | null;
  message: string;
}

/** Error con la estructura uniforme del backend: { timestamp, status, code, message, details[], path }. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: ApiErrorDetail[];

  constructor(status: number, code: string, message: string, details: ApiErrorDetail[] = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

/** El backend no respondió (caído, CORS, red). Distinto de un error de negocio. */
export class NetworkError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'NetworkError';
  }
}

export function apiBaseUrl(): string {
  const configured = (import.meta.env?.VITE_API_BASE_URL as string | undefined) ?? '';
  return (configured || 'http://localhost:8080').replace(/\/+$/, '');
}

export type QueryValue = string | number | boolean | null | undefined;

export function buildUrl(base: string, path: string, query?: Record<string, QueryValue>): string {
  const url = new URL(`${base}/api/v1${path}`);
  for (const [k, v] of Object.entries(query ?? {})) {
    if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
  }
  return url.toString();
}

export async function parseError(res: Response): Promise<ApiError> {
  let body: unknown = null;
  try {
    body = await res.json();
  } catch {
    // cuerpo vacío o no JSON
  }
  if (body && typeof body === 'object' && 'code' in body) {
    const b = body as { code: string; message?: string; details?: ApiErrorDetail[] };
    return new ApiError(res.status, b.code, b.message ?? res.statusText, Array.isArray(b.details) ? b.details : []);
  }
  return new ApiError(res.status, `HTTP_${res.status}`, res.statusText || 'Error del servidor');
}

export interface ApiClientOptions {
  baseUrl?: string;
  fetchImpl?: typeof fetch;
  /** Token de acceso vigente (Sprint 5, ADR-042). */
  token?: () => string | null;
  /** Se invoca ante un 401 de un endpoint protegido (sesión vencida o cuenta deshabilitada). */
  onUnauthorized?: () => void;
}

/**
 * Cliente REST. La web lee todo lo que su rol permite; las únicas escrituras son de administración
 * (participantes, cuentas de usuario). Las operaciones comerciales y logísticas pertenecen a la app operativa.
 */
export class ApiClient {
  private readonly baseUrl: string;
  private readonly fetchImpl: typeof fetch;
  token: () => string | null;
  onUnauthorized: () => void;

  constructor(options: ApiClientOptions = {}) {
    this.baseUrl = (options.baseUrl ?? apiBaseUrl()).replace(/\/+$/, '');
    this.fetchImpl = options.fetchImpl ?? ((...args) => fetch(...args));
    this.token = options.token ?? (() => null);
    this.onUnauthorized = options.onUnauthorized ?? (() => {});
  }

  get<T>(path: string, query?: Record<string, QueryValue>): Promise<T> {
    return this.request<T>('GET', path, undefined, query);
  }

  /** URL base del backend (para el WebSocket de supervisión). */
  get base(): string {
    return this.baseUrl;
  }

  post<T>(path: string, body: unknown): Promise<T> {
    return this.request<T>('POST', path, body);
  }

  /**
   * Descarga un archivo (CSV) con el token vigente y devuelve su contenido y nombre sugerido por el servidor.
   * Los errores siguen el formato uniforme de la API.
   */
  async download(path: string, query?: Record<string, QueryValue>): Promise<{ blob: Blob; filename: string }> {
    const headers: Record<string, string> = { Accept: 'text/csv' };
    const token = this.token();
    if (token) headers.Authorization = `Bearer ${token}`;
    let res: Response;
    try {
      res = await this.fetchImpl(buildUrl(this.baseUrl, path, query), { method: 'GET', headers });
    } catch (e) {
      throw new NetworkError(`No se pudo conectar con el backend (${this.baseUrl}): ${(e as Error).message}`);
    }
    if (!res.ok) {
      const error = await parseError(res);
      if (res.status === 401) this.onUnauthorized();
      throw error;
    }
    const disposition = res.headers.get('Content-Disposition') ?? '';
    const filename = /filename="([^"]+)"/.exec(disposition)?.[1] ?? 'agroruta.csv';
    return { blob: await res.blob(), filename };
  }

  private async request<T>(method: string, path: string, body?: unknown, query?: Record<string, QueryValue>): Promise<T> {
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const token = this.token();
    if (token) headers.Authorization = `Bearer ${token}`;
    let res: Response;
    try {
      res = await this.fetchImpl(buildUrl(this.baseUrl, path, query), {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
      });
    } catch (e) {
      throw new NetworkError(`No se pudo conectar con el backend (${this.baseUrl}): ${(e as Error).message}`);
    }
    if (!res.ok) {
      const error = await parseError(res);
      if (res.status === 401 && error.code !== 'INVALID_CREDENTIALS') this.onUnauthorized();
      throw error;
    }
    return (await res.json()) as T;
  }
}

/** Mensaje legible por categoría de error (no un texto genérico). */
export function describeError(e: unknown): string {
  if (e instanceof NetworkError) return e.message;
  if (e instanceof ApiError) {
    const det = e.details.map((d) => (d.field ? `${d.field}: ${d.message}` : d.message)).join('; ');
    return `${e.message}${det ? ` — ${det}` : ''} (${e.code})`;
  }
  return e instanceof Error ? e.message : String(e);
}
