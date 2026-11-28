import { ApiClient, ApiError, buildUrl, describeError, NetworkError } from '../api/client';
import { extractPublicToken } from '../api/endpoints';
import type { TrackingPoint } from '../api/types';
import { niceTicks } from '../components/charts';
import { limaDayStart, monthLabel } from '../pages/ReportsPage';
import { captureGaps, projectRoute, routeDistanceKm } from './route';

const TOKEN = 'rOKpRK7pFCHj9wXhbycP5ONSVVAPv5_goDkTR5asb8U';

describe('extractPublicToken (§2.1: último segmento de .../lote/<token>)', () => {
  it('acepta la URL del QR, el token solo y rechaza lo inválido', () => {
    expect(extractPublicToken(`http://localhost:8081/lote/${TOKEN}`)).toBe(TOKEN);
    expect(extractPublicToken(`https://agroruta.pe/lote/${TOKEN}/`)).toBe(TOKEN);
    expect(extractPublicToken(`  ${TOKEN} `)).toBe(TOKEN);
    expect(extractPublicToken('corto')).toBeNull();
    expect(extractPublicToken('http://x/lote/con espacios y ñ')).toBeNull();
    expect(extractPublicToken('')).toBeNull();
  });
});

describe('ApiClient', () => {
  it('arma la URL con /api/v1 y omite parámetros vacíos', () => {
    expect(buildUrl('http://h:8081', '/lots', { page: 0, size: 20, status: '', x: undefined })).toBe('http://h:8081/api/v1/lots?page=0&size=20');
  });

  it('convierte la estructura de error del backend en ApiError con código y detalles', async () => {
    const client = new ApiClient({
      baseUrl: 'http://b',
      fetchImpl: (async () =>
        new Response(JSON.stringify({ status: 404, code: 'LOT_NOT_FOUND', message: 'Lote no encontrado', details: [{ field: 'id', message: 'x' }] }), {
          status: 404,
        })) as typeof fetch,
    });
    const err = (await client.get('/lots/1').catch((e: unknown) => e)) as ApiError;
    expect(err).toBeInstanceOf(ApiError);
    expect(err.code).toBe('LOT_NOT_FOUND');
    expect(err.status).toBe(404);
    expect(describeError(err)).toBe('Lote no encontrado — id: x (LOT_NOT_FOUND)');
  });

  it('distingue un backend caído (NetworkError) de un error de negocio', async () => {
    const client = new ApiClient({ baseUrl: 'http://b', fetchImpl: (async () => Promise.reject(new TypeError('Failed to fetch'))) as typeof fetch });
    const err = await client.get('/lots').catch((e) => e);
    expect(err).toBeInstanceOf(NetworkError);
    expect(describeError(err)).toContain('No se pudo conectar con el backend');
  });
});

describe('reportes', () => {
  it('marcas del eje redondas que cubren el máximo, empezando en 0', () => {
    expect(niceTicks(7)).toEqual([0, 2, 4, 6, 8]);
    expect(niceTicks(1)).toEqual([0, 1]);
    expect(niceTicks(38)).toEqual([0, 10, 20, 30, 40]);
  });
  it('el filtro de fechas usa el inicio del día en Lima y etiqueta los meses en español', () => {
    expect(limaDayStart('2026-11-01')).toBe('2026-11-01T00:00:00-05:00');
    expect(monthLabel('2026-11')).toMatch(/nov/);
  });
});

describe('ApiClient con sesión', () => {
  it('envía Authorization: Bearer y avisa del 401 (no del login fallido)', async () => {
    const seen: Headers[] = [];
    let unauthorized = 0;
    const respond = (status: number, code: string) =>
      (async (_u: RequestInfo | URL, init?: RequestInit) => {
        seen.push(new Headers(init?.headers));
        return new Response(JSON.stringify({ status, code, message: 'x', details: [] }), { status });
      }) as typeof fetch;
    const c = new ApiClient({ baseUrl: 'http://b', fetchImpl: respond(401, 'UNAUTHENTICATED'), token: () => 'tok', onUnauthorized: () => unauthorized++ });
    await c.get('/lots').catch(() => null);
    expect(seen[0].get('Authorization')).toBe('Bearer tok');
    expect(unauthorized).toBe(1);
    const login = new ApiClient({ baseUrl: 'http://b', fetchImpl: respond(401, 'INVALID_CREDENTIALS'), onUnauthorized: () => unauthorized++ });
    await login.post('/auth/login', {}).catch(() => null);
    expect(unauthorized).toBe(1);
    expect(seen[1].get('Authorization')).toBeNull();
    expect(seen[1].get('Content-Type')).toBe('application/json');
  });
});

function pt(lat: number, lon: number, capturedAt: string): TrackingPoint {
  return { id: capturedAt, transportOperationId: 'op', clientPointId: capturedAt, latitude: lat, longitude: lon, capturedAt, receivedAt: capturedAt,
    gpsAccuracyMeters: 10, speed: null, source: 'DEVICE_GPS', deviceReference: null };
}

describe('recorrido', () => {
  const pts = [pt(-11.95, -77.06, '2026-11-07T12:20:00Z'), pt(-11.48, -77.19, '2026-11-07T12:00:00Z'), pt(-11.4, -77.15, '2026-11-07T12:10:00Z')];

  it('proyecta en orden de captura (no de llegada), dentro del lienzo y con el norte arriba', () => {
    const p = projectRoute(pts, 600, 400, 20);
    expect(p.map((x) => x.point.capturedAt)).toEqual(['2026-11-07T12:00:00Z', '2026-11-07T12:10:00Z', '2026-11-07T12:20:00Z']);
    for (const q of p) {
      expect(q.x).toBeGreaterThanOrEqual(20 - 1e-9);
      expect(q.x).toBeLessThanOrEqual(580 + 1e-9);
      expect(q.y).toBeGreaterThanOrEqual(20 - 1e-9);
      expect(q.y).toBeLessThanOrEqual(380 + 1e-9);
    }
    const north = p.find((x) => x.point.latitude === -11.4)!;
    const south = p.find((x) => x.point.latitude === -11.95)!;
    expect(north.y).toBeLessThan(south.y);
  });

  it('un único punto o puntos idénticos quedan centrados', () => {
    expect(projectRoute([pts[0]], 100, 100)).toMatchObject([{ x: 50, y: 50 }]);
  });

  it('calcula la distancia y detecta tramos sin capturas', () => {
    expect(routeDistanceKm(pts)).toBeGreaterThan(55);
    expect(routeDistanceKm(pts)).toBeLessThan(75);
    const withGap = [...pts, pt(-12, -77, '2026-11-07T13:00:00Z')];
    expect(captureGaps(withGap, 10)).toEqual([{ from: '2026-11-07T12:20:00Z', to: '2026-11-07T13:00:00Z', minutes: 40 }]);
  });
});
