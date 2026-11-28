import { ApiClient, ApiError } from './client';
import type {
  ActivityRow,
  ActivitySummary,
  AuditEntry,
  Dashboard,
  ListingRow,
  LotRow,
  LotTraceability,
  MapPoint,
  ParticipantRow,
  PurgeResult,
  Query,
  RetentionPreview,
} from './oversight';
import type {
  AuthUser,
  CommercialAgreement,
  Delivery,
  LoginResponse,
  LogisticsAgreement,
  Negotiation,
  ProductListingSummary,
  ReportSummary,
  Role,
  TransportListingSummary,
  EnvironmentalObservation,
  Genealogy,
  Lot,
  LotEvent,
  LotSummary,
  PageResponse,
  Participant,
  PublicTraceability,
  TrackingPoint,
  TransportOperation,
} from './types';

/**
 * Endpoints documentados en contracts/api-conventions.md. Escrituras de la web: solo administración
 * (participantes y cuentas, Sprint 5). El servidor aplica la matriz de permisos por rol (ADR-042).
 */
export class AgroRutaApi {
  constructor(readonly client: ApiClient = new ApiClient()) {}

  // ---- Autenticación y cuentas (§11) ----
  login(username: string, password: string) {
    return this.client.post<LoginResponse>('/auth/login', { username, password });
  }
  me() {
    return this.client.get<AuthUser>('/auth/me');
  }
  listUsers(page = 0, size = 20) {
    return this.client.get<PageResponse<AuthUser>>('/users', { page, size });
  }
  createUser(body: { username: string; password: string; role: Role; participantId?: string | null }) {
    return this.client.post<AuthUser>('/users', body);
  }
  changeUserStatus(id: string, status: 'ACTIVE' | 'DISABLED') {
    return this.client.post<AuthUser>(`/users/${encodeURIComponent(id)}/status`, { status });
  }
  createParticipant(body: { displayName: string; participantType: string; capabilities?: string[] }) {
    return this.client.post<Participant>('/participants', body);
  }

  // ---- Reportes agregados (§12) ----
  reportSummary(range: { from?: string; to?: string } = {}) {
    return this.client.get<ReportSummary>('/reports/summary', range);
  }

  // ---- Supervisión: ADMIN y REGULATOR (§15, ADR-048) ----
  dashboard(q: Query = {}) {
    return this.client.get<Dashboard>('/oversight/dashboard', q);
  }
  productTypes() {
    return this.client.get<string[]>('/oversight/product-types');
  }
  oversightListings(q: Query) {
    return this.client.get<PageResponse<ListingRow>>('/oversight/listings', q);
  }
  oversightParticipants(q: Query) {
    return this.client.get<PageResponse<ParticipantRow>>('/oversight/participants', q);
  }
  oversightParticipant(id: string) {
    return this.client.get<ParticipantRow>(`/oversight/participants/${encodeURIComponent(id)}`);
  }
  activity(q: Query) {
    return this.client.get<PageResponse<ActivityRow>>('/oversight/activity', q);
  }
  activitySummary(q: Query) {
    return this.client.get<ActivitySummary>('/oversight/activity/summary', q);
  }
  oversightLots(q: Query) {
    return this.client.get<PageResponse<LotRow>>('/oversight/lots', q);
  }
  lotByCode(code: string) {
    return this.client.get<LotRow>(`/oversight/lots/by-code/${encodeURIComponent(code.trim())}`);
  }
  traceability(id: string) {
    return this.client.get<LotTraceability>(`/oversight/lots/${encodeURIComponent(id)}/traceability`);
  }
  mapPoints(q: Query = {}) {
    return this.client.get<MapPoint[]>('/oversight/map', q);
  }
  /** Exportación CSV con los mismos filtros de la vista (dataset: listings | participants | activity | lots). */
  exportCsv(dataset: string, q: Query = {}) {
    return this.client.download(`/oversight/export/${dataset}`, q);
  }
  exportTraceability(lotId: string) {
    return this.client.download(`/oversight/export/lots/${encodeURIComponent(lotId)}/traceability`);
  }

  // ---- Gestión: solo ADMIN (§16, ADR-049) ----
  auditLog(q: Query) {
    return this.client.get<PageResponse<AuditEntry>>('/admin/audit-log', q);
  }
  retentionPreview(before: string, categories: string[]) {
    return this.client.get<RetentionPreview>('/admin/data-retention/preview', { before, categories: categories.join(',') });
  }
  purge(body: { before: string; categories: string[]; expectedTotal: number; confirm: boolean }) {
    return this.client.post<PurgeResult>('/admin/data-retention/purge', body);
  }

  // ---- Marketplace (lectura de administración) ----
  productListings(page = 0, size = 20, filters: { listingType?: string; status?: string } = {}) {
    return this.client.get<PageResponse<ProductListingSummary>>('/product-listings', { page, size, ...filters });
  }
  transportListings(page = 0, size = 20, filters: { listingType?: string; status?: string } = {}) {
    return this.client.get<PageResponse<TransportListingSummary>>('/transport-listings', { page, size, ...filters });
  }
  negotiations(page = 0, size = 20, filters: { market?: string; status?: string } = {}) {
    return this.client.get<PageResponse<Negotiation>>('/negotiations', { page, size, ...filters });
  }
  commercialAgreements(page = 0, size = 20, filters: { status?: string } = {}) {
    return this.client.get<PageResponse<CommercialAgreement>>('/commercial-agreements', { page, size, ...filters });
  }
  logisticsAgreements(page = 0, size = 20, filters: { status?: string } = {}) {
    return this.client.get<PageResponse<LogisticsAgreement>>('/logistics-agreements', { page, size, ...filters });
  }

  listLots(page = 0, size = 20) {
    return this.client.get<PageResponse<LotSummary>>('/lots', { page, size });
  }
  getLot(id: string) {
    return this.client.get<Lot>(`/lots/${encodeURIComponent(id)}`);
  }
  lotEvents(id: string, includeAncestors = true) {
    return this.client.get<LotEvent[]>(`/lots/${encodeURIComponent(id)}/events`, { includeAncestors });
  }
  genealogy(id: string) {
    return this.client.get<Genealogy>(`/lots/${encodeURIComponent(id)}/genealogy`);
  }
  publicTraceability(token: string) {
    return this.client.get<PublicTraceability>(`/public/traceability/${encodeURIComponent(token)}`);
  }
  listParticipants(page = 0, size = 20, filters: { participantType?: string; capability?: string } = {}) {
    return this.client.get<PageResponse<Participant>>('/participants', { page, size, ...filters });
  }
  getParticipant(id: string) {
    return this.client.get<Participant>(`/participants/${encodeURIComponent(id)}`);
  }
  listTransportOperations(page = 0, size = 20, filters: { status?: string; participantId?: string } = {}) {
    return this.client.get<PageResponse<TransportOperation>>('/transport-operations', { page, size, ...filters });
  }
  getTransportOperation(id: string) {
    return this.client.get<TransportOperation>(`/transport-operations/${encodeURIComponent(id)}`);
  }
  trackingPoints(id: string, page = 0, size = 100, range: { from?: string; to?: string } = {}) {
    return this.client.get<PageResponse<TrackingPoint>>(`/transport-operations/${encodeURIComponent(id)}/tracking-points`, {
      page,
      size,
      ...range,
    });
  }
  /** Última posición por instante de captura; null si aún no hay puntos (404 TRACKING_POINT_NOT_FOUND). */
  async latestTrackingPoint(id: string): Promise<TrackingPoint | null> {
    try {
      return await this.client.get<TrackingPoint>(`/transport-operations/${encodeURIComponent(id)}/tracking-points/latest`);
    } catch (e) {
      if (e instanceof ApiError && e.code === 'TRACKING_POINT_NOT_FOUND') return null;
      throw e;
    }
  }
  observations(id: string, page = 0, size = 100) {
    return this.client.get<PageResponse<EnvironmentalObservation>>(
      `/transport-operations/${encodeURIComponent(id)}/environmental-observations`,
      { page, size },
    );
  }
  /** null si aún no hay entrega (404 DELIVERY_NOT_FOUND). */
  async delivery(id: string): Promise<Delivery | null> {
    try {
      return await this.client.get<Delivery>(`/transport-operations/${encodeURIComponent(id)}/delivery`);
    } catch (e) {
      if (e instanceof ApiError && e.code === 'DELIVERY_NOT_FOUND') return null;
      throw e;
    }
  }

  /** Recorre todas las páginas (size máximo del contrato: 100) con un tope para no cargar sin límite. */
  async fetchAll<T>(load: (page: number, size: number) => Promise<PageResponse<T>>, maxPages = 50): Promise<{ items: T[]; truncated: boolean }> {
    const items: T[] = [];
    let page = 0;
    for (;;) {
      const res = await load(page, 100);
      items.push(...res.content);
      page++;
      if (page >= res.totalPages) return { items, truncated: false };
      if (page >= maxPages) return { items, truncated: true };
    }
  }

  /** Todos los puntos GPS de una operación, ordenados por capturedAt (orden del backend). */
  async allTrackingPoints(id: string) {
    return this.fetchAll((p, s) => this.trackingPoints(id, p, s));
  }
}

/** Token del QR: último segmento de `.../lote/<token>` (§2.1). Acepta la URL completa o el token solo. */
export function extractPublicToken(input: string): string | null {
  const raw = input.trim();
  if (!raw) return null;
  let candidate = raw;
  try {
    const url = new URL(raw);
    const segments = url.pathname.split('/').filter(Boolean);
    candidate = segments[segments.length - 1] ?? '';
  } catch {
    // no es URL: se trata como token
  }
  return /^[A-Za-z0-9_-]{20,128}$/.test(candidate) ? candidate : null;
}
