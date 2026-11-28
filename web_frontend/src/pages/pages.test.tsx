import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App } from '../App';
import { AuthProvider, type StoredSession } from '../auth';
import { RouterProvider } from '../router';
import { fakeFetch, page, sessionFor } from '../test/fakeBackend';

const TOKEN = 'rOKpRK7pFCHj9wXhbycP5ONSVVAPv5_goDkTR5asb8U';

type Handler = Parameters<typeof fakeFetch>[0];

function renderAt(path: string, handler: Handler, session: StoredSession | null = null) {
  window.history.pushState(null, '', path);
  const f = fakeFetch(handler);
  const utils = render(
    <AuthProvider clientOptions={f.options} initialSession={session}>
      <RouterProvider initialPath={path}>
        <App />
      </RouterProvider>
    </AuthProvider>,
  );
  return { ...utils, calls: f.calls };
}

const report = {
  generatedAt: '2026-11-09T12:00:00Z',
  from: null,
  to: null,
  lots: { originalLots: 38, subLots: 39, byProduct: [{ productType: 'AVOCADO', unit: 'KG', originalLots: 38, subLots: 39, registeredQuantity: 27420 }] },
  marketplace: {
    productListings: [{ group: 'OFFER', status: 'ACTIVE', count: 3 }],
    transportListings: [],
    negotiations: [{ group: 'PRODUCT', status: 'ACCEPTED', count: 5 }],
    commercialAgreementsByStatus: { ACTIVE: 5 },
    agreedQuantityByUnit: [{ unit: 'KG', quantity: 4500 }],
    logisticsAgreementsByStatus: { ACTIVE: 4 },
  },
  transport: {
    operationsByStatus: { COMPLETED: 8, ARRIVED: 2 },
    deliveriesByReceptionStatus: { ACCEPTED: 6, PARTIAL: 2 },
    deliveredByUnit: [{ unit: 'KG', transported: 7200, delivered: 7150, notReceived: 50 }],
    tracking: { points: 120, averageAccuracyMeters: 14.2, operationsWithPoints: 9 },
    observationsBySource: { PHYSICAL_SENSOR: 3, WEATHER_ESTIMATE: 1 },
  },
  monthly: [{ month: '2026-11', originalLots: 38, transportsStarted: 10, transportsCompleted: 8, commercialAgreements: 5 }],
};

const publicBody = {
  lotCode: 'LOT-2026-000066',
  product: { type: 'AVOCADO', variety: 'HASS' },
  origin: { publicProducerName: 'Productores Huaral', locationDescription: 'Huaral, Lima, Peru' },
  productionDate: null,
  harvestDate: '2026-11-07',
  quantity: { value: 600, unit: 'KG' },
  events: [
    { type: 'MOVED', occurredAt: '2026-11-09T07:33:18Z', locationDescription: null, description: 'Traslado', lotCode: 'LOT-2026-000066',
      fromLocationDescription: 'Huaral, Lima', toLocationDescription: 'Mercado Mayorista de Lima' },
  ],
  genealogy: { isSubLot: true, originalLotCode: 'LOT-2026-000065', parentLotCode: 'LOT-2026-000065', lineage: ['LOT-2026-000065'], subLotCount: 0 },
  lastUpdatedAt: '2026-11-09T07:33:18Z',
};

describe('Ficha pública /lote/:token (sin sesión)', () => {
  it('muestra la ficha sin pedir login ni enviar token', async () => {
    const { calls } = renderAt(`/lote/${TOKEN}`, (u) => (u.pathname === `/api/v1/public/traceability/${TOKEN}` ? { status: 200, body: publicBody } : undefined));
    expect(await screen.findByText('Lote LOT-2026-000066')).toBeInTheDocument();
    expect(screen.getByText(/Parte del lote original LOT-2026-000065/)).toBeInTheDocument();
    expect(screen.getByText('Huaral, Lima → Mercado Mayorista de Lima')).toBeInTheDocument();
    expect(calls[0].headers.get('Authorization')).toBeNull();
  });

  it('QR inexistente/revocado y token mal formado', async () => {
    renderAt(`/lote/${TOKEN}`, () => ({ status: 404, body: { status: 404, code: 'PUBLIC_TRACEABILITY_NOT_FOUND', message: 'x', details: [] } }));
    expect(await screen.findByText(/No existe información pública para este código/)).toBeInTheDocument();
  });
});

describe('Ficha pública /traceability/:token (ADR-050)', () => {
  it('muestra condición estimada, tiempo en mercado, recorrido y ambiente sin pedir sesión', async () => {
    const body = {
      ...publicBody,
      registeredAt: '2026-11-07T15:00:00Z',
      status: { code: 'DELIVERED', label: 'Entregado' },
      timeSinceRegistration: { days: 19 },
      marketAge: { firstPublishedAt: '2026-11-08T15:00:00Z', until: '2026-11-09T15:00:00Z', days: 1, onMarket: false },
      conditionEstimate: { level: 'PROLONGED', label: 'Prolongado', confidence: 'MEDIUM', referenceType: 'HARVEST', referenceDate: '2026-11-07',
        elapsedDays: 12, factors: ['Cosechado hace 12 días', 'Tiempo de transporte registrado: 95 min'], method: 'Días desde la cosecha…',
        disclaimer: 'No certifica inocuidad, calidad ni aptitud para consumo.' },
      route: { legs: [{ status: 'COMPLETED', statusLabel: 'Entregado', originDescription: 'Huaral, Lima', destinationDescription: 'Mercado Mayorista de Lima',
        startedAt: '2026-11-09T06:00:00Z', arrivedAt: '2026-11-09T07:35:00Z', deliveredAt: '2026-11-09T07:35:00Z', durationMinutes: 95, registeredPoints: 0, points: [] }],
        precisionNote: 'Coordenadas aproximadas (≈1 km)' },
      environment: [{ variable: 'AIR_TEMPERATURE', unit: 'CELSIUS', scope: 'CARGO_COMPARTMENT', sourceType: 'PHYSICAL_SENSOR', measured: true, min: 6.5, max: 8.5,
        average: 7.5, count: 2, firstCapturedAt: '2026-11-09T06:10:00Z', lastCapturedAt: '2026-11-09T07:00:00Z',
        interpretation: 'Condición del aire del compartimento de carga (medido con sensor). No representa la temperatura interna del producto.' }],
    };
    const { calls } = renderAt(`/traceability/${TOKEN}`, (u) => (u.pathname === `/api/v1/public/traceability/${TOKEN}` ? { status: 200, body } : undefined));
    expect(await screen.findByText('Lote LOT-2026-000066')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /Palta/ })).toBeInTheDocument();
    expect(screen.getAllByText('Prolongado')[0]).toBeInTheDocument();
    expect(screen.getByText('Cosechado hace 12 días')).toBeInTheDocument();
    expect(screen.getByText(/No certifica inocuidad/)).toBeInTheDocument();
    expect(screen.getByText('1 día')).toBeInTheDocument();
    expect(screen.getByText(/no es la edad del producto/)).toBeInTheDocument();
    expect(screen.getByText('Temperatura: 6.5–8.5 °C')).toBeInTheDocument();
    expect(screen.getByText(/95 min de viaje/)).toBeInTheDocument();
    expect(screen.getByText(/no registró posiciones GPS/)).toBeInTheDocument();
    expect(calls[0].headers.get('Authorization')).toBeNull();
  });
});

describe('Inicio de sesión', () => {
  it('sin sesión pide login; credenciales incorrectas muestran el error; las correctas llevan al panel del administrador', async () => {
    const { calls } = renderAt('/trazabilidad/lotes', (u, init) => {
      if (u.pathname === '/api/v1/auth/login') {
        const body = JSON.parse(String(init?.body));
        if (body.password !== 'Admin-2026')
          return { status: 401, body: { status: 401, code: 'INVALID_CREDENTIALS', message: 'Usuario o contrasena incorrectos', details: [] } };
        return { status: 200, body: { accessToken: 'tok-admin', tokenType: 'Bearer', expiresAt: new Date(Date.now() + 3600_000).toISOString(), user: sessionFor('ADMIN').user } };
      }
      if (u.pathname === '/api/v1/oversight/lots') return { status: 200, body: page([]) };
      if (u.pathname === '/api/v1/oversight/product-types') return { status: 200, body: [] };
    });
    fireEvent.change(screen.getByLabelText('Usuario'), { target: { value: 'admin' } });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'mala' } });
    fireEvent.click(screen.getByRole('button', { name: 'Ingresar' }));
    expect(await screen.findByText('Usuario o contraseña incorrectos.')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'Admin-2026' } });
    fireEvent.click(screen.getByRole('button', { name: 'Ingresar' }));
    expect(await screen.findByRole('heading', { name: 'Lotes y trazabilidad' })).toBeInTheDocument();
    await waitFor(() => expect(calls.some((c) => c.url.pathname === '/api/v1/oversight/lots')).toBe(true));
    expect(calls.find((c) => c.url.pathname === '/api/v1/oversight/lots')!.headers.get('Authorization')).toBe('Bearer tok-admin');
  });

  it('un 401 durante la sesión (token vencido o cuenta deshabilitada) vuelve al login', async () => {
    renderAt('/trazabilidad/lotes', () => ({ status: 401, body: { status: 401, code: 'UNAUTHENTICATED', message: 'x', details: [] } }), sessionFor('ADMIN'));
    expect(await screen.findByRole('button', { name: 'Ingresar' })).toBeInTheDocument();
  });

  it('una cuenta de operador no usa la web', () => {
    renderAt('/', () => undefined, sessionFor('OPERATOR'));
    expect(screen.getByText('Usa la app móvil')).toBeInTheDocument();
  });
});

describe('Regulador', () => {
  it('reportes agregados del servidor: KPI, gráficos con tabla y menú sin herramientas de administración', async () => {
    const { calls, container } = renderAt('/reportes', (u) => (u.pathname === '/api/v1/reports/summary' ? { status: 200, body: report } : undefined), sessionFor('REGULATOR'));
    expect(await screen.findByText('Lotes originales')).toBeInTheDocument();
    expect(screen.getByText('75 %')).toBeInTheDocument(); // 6 aceptadas de 8 entregas
    expect(screen.getByRole('img', { name: /Completado: 8/ })).toBeInTheDocument();
    const nav = screen.getByRole('complementary', { name: 'Navegación principal' });
    expect(within(nav).getByRole('link', { name: /Buscar lote/ })).toBeInTheDocument();
    expect(within(nav).queryByRole('link', { name: /Datos antiguos/ })).toBeNull();
    expect(within(nav).queryByRole('link', { name: /Cuentas de usuario/ })).toBeNull();
    expect(container.querySelector('main')!.querySelectorAll('a')).toHaveLength(0);
    expect(calls.every((c) => c.method === 'GET')).toBe(true);
    // Vista de tabla alternativa
    const card = screen.getByRole('heading', { name: 'Operaciones de transporte por estado' }).closest('section')!;
    fireEvent.click(within(card).getByRole('button', { name: 'Ver tabla' }));
    expect(within(card).getByRole('table')).toHaveTextContent('Completado8');
    // Filtro de periodo: inicio del día en Lima y fin exclusivo al día siguiente
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '2026-11-01' } });
    fireEvent.change(screen.getByLabelText('Hasta'), { target: { value: '2026-11-30' } });
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar' }));
    await waitFor(() => expect(calls.at(-1)!.url.searchParams.get('to')).toBe('2026-12-01T00:00:00-05:00'));
    expect(calls.at(-1)!.url.searchParams.get('from')).toBe('2026-11-01T00:00:00-05:00');
  });

  it('no accede a las rutas de administración', () => {
    renderAt('/admin/usuarios', () => undefined, sessionFor('REGULATOR'));
    expect(screen.getByText('Sin acceso')).toBeInTheDocument();
  });
});

describe('Administración', () => {
  it('busca lotes en el servidor con paginación y muestra el error del backend con su código', async () => {
    let fail = true;
    const { calls } = renderAt(
      '/trazabilidad/lotes',
      (u) => {
        if (u.pathname === '/api/v1/oversight/product-types') return { status: 200, body: ['AVOCADO'] };
        if (u.pathname !== '/api/v1/oversight/lots') return undefined;
        if (fail) return { status: 500, body: { status: 500, code: 'INTERNAL_ERROR', message: 'Error interno', details: [] } };
        return {
          status: 200,
          body: page([{ id: 'l1', code: 'LOT-2026-000001', productType: 'AVOCADO', variety: 'HASS', quantity: 1000, availableQuantity: 400, unit: 'KG',
            producerName: 'Asoc. Huaral', registrantParticipantId: 'p1', registrantName: 'Asoc. Huaral', locationDescription: 'Huaral', latitude: null, longitude: null,
            productionDate: null, harvestDate: '2026-11-02', createdAt: '2026-11-07T12:00:00Z', parentLotId: null, rootLotId: 'l1', rootLotCode: 'LOT-2026-000001',
            original: true, stage: 'IN_TRANSPORT', transportCount: 1 }], 0, 20, 45),
        };
      },
      sessionFor('ADMIN'),
    );
    expect(await screen.findByText(/Error interno/)).toHaveTextContent('INTERNAL_ERROR');
    fail = false;
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
    expect(await screen.findByRole('link', { name: 'LOT-2026-000001' })).toHaveAttribute('href', '/trazabilidad/lotes/l1');
    expect(screen.getByText('Página 1 de 3 · 45 registros')).toBeInTheDocument();
    expect(screen.getByRole('table')).toHaveTextContent('En transporte');
    fireEvent.click(await screen.findByRole('button', { name: /Palta/ }));
    await waitFor(() => expect(calls.at(-1)!.url.searchParams.get('productType')).toBe('AVOCADO'));
  });

  it('crea una cuenta de operador vinculada a un participante (y exige elegirlo)', async () => {
    const { calls } = renderAt(
      '/admin/usuarios',
      (u, init) => {
        if (u.pathname === '/api/v1/users' && init?.method === 'POST')
          return { status: 201, body: { ...sessionFor('OPERATOR').user, username: 'productor.huaral' } };
        if (u.pathname === '/api/v1/users') return { status: 200, body: page([sessionFor('ADMIN').user]) };
        if (u.pathname === '/api/v1/participants')
          return { status: 200, body: page([{ id: 'p1', displayName: 'Productores Huaral', participantType: 'PRODUCER', capabilities: ['PRODUCER', 'SELLER'], status: 'ACTIVE', registeredAt: '2026-11-09T00:00:00Z' }]) };
      },
      sessionFor('ADMIN'),
    );
    await screen.findByText('Productores Huaral (PRODUCER, SELLER)');
    fireEvent.change(screen.getByLabelText('Usuario'), { target: { value: 'productor.huaral' } });
    fireEvent.change(screen.getByLabelText('Contraseña inicial'), { target: { value: 'Clave-Segura-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }));
    expect(await screen.findByText('Un operador debe representar a un participante.')).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'POST')).toBe(false);
    fireEvent.change(screen.getByLabelText('Participante'), { target: { value: 'p1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }));
    expect(await screen.findByText(/Cuenta productor.huaral creada/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')!.body).toEqual({ username: 'productor.huaral', password: 'Clave-Segura-1', role: 'OPERATOR', participantId: 'p1' });
  });

  it('detalle de transporte: recorrido, tramos sin captura, observaciones con interpretación y entrega', async () => {
    const op = {
      id: 'op1', logisticsAgreementId: 'la', relatedCommercialAgreementId: null, carrierParticipantId: 'c', shipperParticipantId: 's',
      status: 'COMPLETED', allowedActions: [], cargoDescription: 'Palta Hass 900 kg', quantity: 900, unit: 'KG', origin: 'Huaral', destination: 'Lima',
      plannedPickupAt: null, plannedDeliveryAt: null, trackingIntervalMinutes: 10, vehicle: { plate: 'ABC-123', vehicleType: 'TRUCK' }, driverName: null,
      lots: [{ lotId: 'l1', lotCode: 'LOT-2', parentLotId: 'l0', rootLotId: 'l0', rootLotCode: 'LOT-1', subLot: true, quantity: 600, unit: 'KG' }],
      assignedAt: null, readyAt: null, startedAt: '2026-11-07T12:00:00Z', arrivedAt: null, deliveredAt: null, completedAt: '2026-11-07T14:00:00Z',
      cancelledAt: null, cancelReason: null, createdAt: '2026-11-07T11:00:00Z', updatedAt: '2026-11-07T14:00:00Z',
    };
    const p = (lat: number, t: string) => ({ id: t, transportOperationId: 'op1', clientPointId: t, latitude: lat, longitude: -77, capturedAt: t, receivedAt: t,
      gpsAccuracyMeters: 9, speed: null, source: 'DEVICE_GPS', deviceReference: null });
    const points = [p(-11.4, '2026-11-07T12:00:00Z'), p(-11.5, '2026-11-07T12:10:00Z'), p(-11.9, '2026-11-07T13:30:00Z')];
    renderAt(
      '/admin/transportes/op1',
      (u) => {
        const path = u.pathname.replace('/api/v1/transport-operations/op1', '');
        if (path === '') return { status: 200, body: op };
        if (path === '/tracking-points') return { status: 200, body: page(points, 0, 100) };
        if (path === '/tracking-points/latest') return { status: 200, body: points[2] };
        if (path === '/environmental-observations')
          return { status: 200, body: page([{ id: 'e', variable: 'AIR_TEMPERATURE', value: 6.5, unit: 'CELSIUS', scope: 'CARGO_COMPARTMENT',
            sourceType: 'PHYSICAL_SENSOR', sensorReference: 'LOGGER-01', capturedAt: '2026-11-07T12:05:00Z', measured: true,
            interpretation: 'No representa la temperatura interna del producto.' }]) };
        if (path === '/delivery') return { status: 404, body: { status: 404, code: 'DELIVERY_NOT_FOUND', message: 'x', details: [] } };
      },
      sessionFor('ADMIN'),
    );
    expect(await screen.findByRole('img', { name: 'Recorrido con 3 puntos GPS' })).toBeInTheDocument();
    expect(screen.getByText('Tramos sin capturas')).toBeInTheDocument();
    expect(screen.getByText(/80 min/)).toBeInTheDocument();
    expect(screen.getByText('No representa la temperatura interna del producto.')).toBeInTheDocument();
    expect(await screen.findByText('Aún no hay entrega registrada.')).toBeInTheDocument();
  });
});
