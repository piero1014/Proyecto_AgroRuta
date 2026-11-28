/**
 * Integración REAL con el backend (Spring Boot + PostgreSQL) usando las clases de la web.
 * Ejecutar: $env:AGRORUTA_BACKEND_URL="http://localhost:8081"; $env:AGRORUTA_ADMIN_USER="admin";
 *           $env:AGRORUTA_ADMIN_PASSWORD="..."; npm run test:integration
 * Crea un productor, su cuenta, un regulador y un lote "(demo web)" en la BD de desarrollo.
 */
import { ApiClient, ApiError } from './client';
import { AgroRutaApi, extractPublicToken } from './endpoints';

const base = process.env.AGRORUTA_BACKEND_URL;
const adminUser = process.env.AGRORUTA_ADMIN_USER;
const adminPassword = process.env.AGRORUTA_ADMIN_PASSWORD;

function apiWithToken(token: string | null) {
  return new AgroRutaApi(new ApiClient({ baseUrl: base, token: () => token }));
}

describe.skipIf(!base || !adminUser || !adminPassword)('web ↔ backend real (con autenticación)', () => {
  const stamp = Date.now().toString(36);
  let admin: AgroRutaApi;

  beforeAll(async () => {
    const login = await apiWithToken(null).login(adminUser!, adminPassword!);
    expect(login.user.role).toBe('ADMIN');
    admin = apiWithToken(login.accessToken);
  });

  it('administrador: crea participante y cuenta; el productor registra un lote; el admin lo consulta y la ficha pública responde', async () => {
    const producer = await admin.createParticipant({ displayName: `Productores Huaral (demo web ${stamp})`, participantType: 'PRODUCER' });
    await admin.createUser({ username: `web-prod-${stamp}`, password: 'Clave-Segura-1', role: 'OPERATOR', participantId: producer.id });
    const prodToken = (await apiWithToken(null).login(`web-prod-${stamp}`, 'Clave-Segura-1')).accessToken;

    const today = new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10);
    const lot = await new ApiClient({ baseUrl: base, token: () => prodToken }).post<{ id: string; publicTraceabilityUrl: string; registeredByParticipantId: string }>(
      '/lots',
      { productType: 'AVOCADO', variety: 'HASS', quantity: 120, unit: 'KG', productionLocation: { description: 'Huaral, Lima, Peru', latitude: -11.49, longitude: -77.2 },
        producerName: `Productores Huaral (demo web ${stamp})`, harvestDate: today },
    );
    expect(lot.registeredByParticipantId).toBe(producer.id);
    expect((await admin.getLot(lot.id)).code).toMatch(/^[A-Z]+-\d{4}-\d{6}$/);
    expect((await admin.lotEvents(lot.id)).map((e) => e.eventType)).toContain('LOT_REGISTERED');

    const pub = await apiWithToken(null).publicTraceability(extractPublicToken(lot.publicTraceabilityUrl)!);
    expect(pub.origin.publicProducerName).toContain('demo web');
    expect(JSON.stringify(pub)).not.toContain(lot.id);

    // El administrador no opera en nombre de participantes
    const err = await admin.client.post('/lots', {}).catch((e: unknown) => e);
    expect((err as ApiError).status).toBe(403);
  });

  it('regulador: solo reportes agregados; sin nombres ni identificadores; el resto le está prohibido', async () => {
    await admin.createUser({ username: `web-reg-${stamp}`, password: 'Clave-Segura-1', role: 'REGULATOR' });
    const regulator = apiWithToken((await apiWithToken(null).login(`web-reg-${stamp}`, 'Clave-Segura-1')).accessToken);
    const r = await regulator.reportSummary();
    expect(r.lots.originalLots).toBeGreaterThan(0);
    expect(Object.keys(r.transport.operationsByStatus).length).toBeGreaterThan(0);
    expect(JSON.stringify(r)).not.toMatch(/Productores|participantId|unitPrice|latitude/);
    const ranged = await regulator.reportSummary({ from: '2001-01-01T00:00:00-05:00', to: '2001-02-01T00:00:00-05:00' });
    expect(ranged.lots.originalLots).toBe(0);
    const denied = await regulator.listLots().catch((e: unknown) => e);
    expect((denied as ApiError).code).toBe('FORBIDDEN_ROLE');
  });

  it('administrador: transportes (GPS, entrega) y marketplace de solo lectura', async () => {
    const ops = await admin.listTransportOperations(0, 50, { status: 'COMPLETED' });
    expect(ops.totalElements).toBeGreaterThan(0);
    const op = ops.content[0];
    const pts = await admin.allTrackingPoints(op.id);
    const times = pts.items.map((p) => Date.parse(p.capturedAt));
    expect(times).toEqual([...times].sort((a, b) => a - b));
    expect((await admin.delivery(op.id))?.transportOperationId).toBe(op.id);
    expect((await admin.negotiations(0, 5)).totalElements).toBeGreaterThan(0);
    expect((await admin.commercialAgreements(0, 5)).totalElements).toBeGreaterThan(0);
    expect((await admin.logisticsAgreements(0, 5)).totalElements).toBeGreaterThan(0);
    expect((await admin.productListings(0, 5)).totalElements).toBeGreaterThan(0);
    expect((await admin.listUsers(0, 5)).totalElements).toBeGreaterThan(0);
  });

  it('sin token no hay acceso a datos operativos', async () => {
    const err = await apiWithToken(null).listLots().catch((e: unknown) => e);
    expect((err as ApiError).code).toBe('UNAUTHENTICATED');
  });
});
