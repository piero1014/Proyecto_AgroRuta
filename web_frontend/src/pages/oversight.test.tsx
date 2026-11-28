import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App } from '../App';
import type { Dashboard, ListingRow, LotTraceability } from '../api/oversight';
import { AuthProvider, type StoredSession } from '../auth';
import { RouterProvider } from '../router';
import { fakeFetch, page, sessionFor } from '../test/fakeBackend';

type Handler = Parameters<typeof fakeFetch>[0];

function renderAt(path: string, handler: Handler, session: StoredSession | null) {
  window.history.pushState(null, '', path);
  const f = fakeFetch(handler);
  const utils = render(
    <AuthProvider clientOptions={f.options} initialSession={session}>
      <RouterProvider initialPath={path.split('?')[0]}>
        <App />
      </RouterProvider>
    </AuthProvider>,
  );
  return { ...utils, calls: f.calls };
}

const dashboard: Dashboard = {
  generatedAt: '2026-11-26T15:00:00Z',
  from: '2026-10-28',
  to: '2026-11-26',
  productType: null,
  granularity: 'DAY',
  participants: { producers: 1284, carriers: 356, collectors: 128, total: 1768, active: 1700, registeredInPeriod: 40, registeredLast30Days: 40 },
  market: { offersActive: 52, offersSold: 31, offersClosed: 4, offersPublishedInPeriod: 60, offersStale: 3, needsActive: 12, needsFulfilled: 8, needsClosed: 1, needsPublishedInPeriod: 15 },
  transport: { requestsActive: 5, requestsInPeriod: 9, operationsActive: 7, inTransit: 2, completed: 40, cancelled: 1, completedInPeriod: 6 },
  negotiations: { open: 9, accepted: 30, rejected: 4, cancelled: 2, expired: 1, averageHoursToAgreement: 5.5, acceptedSample: 30 },
  lots: { originalLots: 450, subLots: 90, registeredInPeriod: 33, originalsByStage: { REGISTERED: 300, SCHEDULED: 20, IN_TRANSPORT: 30, DELIVERED: 100 } },
  series: [
    { bucket: '2026-11-25', offersPublished: 3, needsPublished: 1, lotsRegistered: 2, lotEvents: 10, agreements: 1, transportsCompleted: 0 },
    { bucket: '2026-11-26', offersPublished: 5, needsPublished: 2, lotsRegistered: 1, lotEvents: 7, agreements: 2, transportsCompleted: 1 },
  ],
  byProduct: [{ productType: 'BANANA', activeOffers: 20, activeNeeds: 3, originalLots: 100, agreementsInPeriod: 4 }],
};

function base(u: URL): { status: number; body: unknown } | undefined {
  if (u.pathname === '/api/v1/oversight/product-types') return { status: 200, body: ['BANANA', 'AVOCADO'] };
  if (u.pathname === '/api/v1/oversight/dashboard') return { status: 200, body: { ...dashboard, productType: u.searchParams.get('productType') } };
  if (u.pathname === '/api/v1/oversight/activity') return { status: 200, body: page([]) };
  return undefined;
}

const listing = (over: Partial<ListingRow> = {}): ListingRow => ({
  id: 'o1', listingType: 'OFFER', productType: 'BANANA', variety: null, quality: null, quantity: 500, availableQuantity: 500, committedQuantity: 0, unit: 'KG',
  priceMode: 'FIXED', unitPrice: 3.2, currency: 'PEN', participantId: 'p1', participantName: 'Juan Pérez', participantRole: 'PRODUCER',
  actingCapability: 'PRODUCER', locationDescription: 'Lurín', latitude: null, longitude: null, createdAt: '2026-11-24T10:00:00Z', closedAt: null,
  status: 'ACTIVE', ageDays: 2, ageCategory: 'RECENT', lotCodes: ['LOT-2026-000001'], ...over,
});

describe('Dashboard del administrador', () => {
  it('muestra métricas del servidor y el filtro de producto vuelve a pedirlas filtradas', async () => {
    const { calls } = renderAt('/panel', base, sessionFor('ADMIN'));
    expect(await screen.findByRole('heading', { name: 'Panel de administración' })).toBeInTheDocument();
    const producers = await screen.findByText('Productores', { selector: '.kpi-label' });
    expect(producers.closest('a')).toHaveAttribute('href', '/actores/productores');
    expect(producers.closest('a')).toHaveTextContent('1,284');
    expect(screen.getByText('Productos en mercado').closest('a')).toHaveTextContent('52');
    expect(screen.getByText(/3 oferta\(s\) activa\(s\) llevan más de 30 días/)).toBeInTheDocument();
    expect(screen.getByText(/Tiempo promedio hasta el acuerdo: 5.5 h/)).toBeInTheDocument();
    // Tabla alternativa del gráfico de lotes por estado
    const card = screen.getByRole('heading', { name: 'Lotes originales por estado' }).closest('section')!;
    fireEvent.click(within(card).getByRole('button', { name: 'Ver tabla' }));
    expect(within(card).getByRole('table')).toHaveTextContent('En transporte30');
    // Filtro de producto
    fireEvent.change(await screen.findByLabelText(/Producto/), { target: { value: 'BANANA' } });
    await waitFor(() => expect(calls.filter((c) => c.url.pathname === '/api/v1/oversight/dashboard').at(-1)!.url.searchParams.get('productType')).toBe('BANANA'));
    // Periodo: 7 días
    fireEvent.click(screen.getByRole('button', { name: '7 días' }));
    await waitFor(() => {
      const last = calls.filter((c) => c.url.pathname === '/api/v1/oversight/dashboard').at(-1)!.url.searchParams;
      expect(last.get('from')).not.toBeNull();
      expect(Date.parse(last.get('to')!) - Date.parse(last.get('from')!)).toBe(6 * 86400_000);
    });
    expect(calls.every((c) => c.method === 'GET')).toBe(true);
  });
});

describe('Fiscalizador', () => {
  it('panel con búsqueda de lote destacada y menú reducido; sin acceso a gestión', async () => {
    renderAt('/panel', base, sessionFor('REGULATOR'));
    expect(await screen.findByRole('heading', { name: 'Panel de fiscalización' })).toBeInTheDocument();
    expect(screen.getByPlaceholderText('LOT-2026-000001')).toBeInTheDocument();
    expect((await screen.findByText('Lotes en transporte')).closest('a')).toHaveTextContent('30');
    const nav = screen.getByRole('complementary', { name: 'Navegación principal' });
    expect(within(nav).queryByRole('link', { name: /Productores/ })).toBeNull();
    expect(within(nav).queryByRole('link', { name: /Auditoría/ })).toBeNull();
  });

  it('no entra a la gestión de datos', () => {
    renderAt('/gestion/datos', base, sessionFor('REGULATOR'));
    expect(screen.getByText('Sin acceso')).toBeInTheDocument();
  });

  it('productos sin columna de precio', async () => {
    renderAt('/mercado/productos', (u) => (u.pathname === '/api/v1/oversight/listings' ? { status: 200, body: page([listing({ unitPrice: null, currency: null })]) } : base(u)), sessionFor('REGULATOR'));
    expect(await screen.findByRole('link', { name: 'Juan Pérez' })).toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Precio' })).toBeNull();
  });
});

describe('Productos en mercado', () => {
  it('filtra por antigüedad en el servidor, muestra la antigüedad con texto y exporta con los mismos filtros', async () => {
    const { calls } = renderAt('/mercado/productos', (u) => (u.pathname === '/api/v1/oversight/listings' ? { status: 200, body: page([listing()]) } : base(u)), sessionFor('ADMIN'));
    expect(await screen.findByText('Publicado hace 2 días')).toBeInTheDocument();
    expect(screen.getByText('Reciente')).toBeInTheDocument();
    expect(screen.getByText('S/ 3.20/kg')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText(/Tiempo en mercado/), { target: { value: 'GT_30' } });
    await waitFor(() => expect(calls.filter((c) => c.url.pathname === '/api/v1/oversight/listings').at(-1)!.url.searchParams.get('age')).toBe('GT_30'));
    const listingQuery = calls.filter((c) => c.url.pathname === '/api/v1/oversight/listings').at(-1)!.url.searchParams;
    fireEvent.click(screen.getByRole('button', { name: /Exportar CSV/ }));
    await waitFor(() => expect(calls.some((c) => c.url.pathname === '/api/v1/oversight/export/listings')).toBe(true));
    const exp = calls.find((c) => c.url.pathname === '/api/v1/oversight/export/listings')!;
    for (const k of ['listingType', 'status', 'age', 'sort']) expect(exp.url.searchParams.get(k)).toBe(listingQuery.get(k));
    expect(exp.url.searchParams.get('page')).toBeNull();
    expect(exp.headers.get('Authorization')).toBe('Bearer tok-ADMIN');
  });
});

const trace: LotTraceability = {
  generatedAt: '2026-11-26T15:00:00Z',
  lot: { id: 'l1', code: 'LOT-2026-000001', productType: 'BANANA', variety: null, quantity: 500, availableQuantity: 0, unit: 'KG', producerName: 'Juan Pérez',
    registrantParticipantId: 'p1', registrantName: 'Juan Pérez', locationDescription: 'Lurín', latitude: -12.27, longitude: -76.87, productionDate: null,
    harvestDate: '2026-11-20', createdAt: '2026-11-20T13:00:00Z', parentLotId: null, rootLotId: 'l1', rootLotCode: 'LOT-2026-000001', original: true,
    stage: 'DELIVERED', transportCount: 1 },
  publicTraceabilityUrl: 'http://localhost:8081/lote/abc',
  origin: { producerName: 'Juan Pérez', registrantParticipantId: 'p1', registrantName: 'Juan Pérez', registrantRole: 'PRODUCER',
    location: { description: 'Lurín', latitude: -12.27, longitude: -76.87 }, productionDate: null, harvestDate: '2026-11-20', registeredAt: '2026-11-20T13:00:00Z' },
  lineage: [],
  descendants: [],
  timeline: [
    { eventId: 'e1', occurredAt: '2026-11-20T13:00:00Z', recordedAt: '2026-11-20T13:00:00Z', stage: 'ORIGIN', eventType: 'LOT_REGISTERED', description: 'Alta del lote',
      lotCode: 'LOT-2026-000001', lotDepth: 0, actorName: 'Juan Pérez', source: 'SYSTEM', location: { description: 'Lurín', latitude: -12.27, longitude: -76.87 },
      from: null, to: null, quantity: 500, unit: 'KG', operationId: null, operationKind: null, counterpartName: null, publicVisible: true },
    { eventId: 'e2', occurredAt: '2026-11-21T13:30:00Z', recordedAt: '2026-11-21T13:30:00Z', stage: 'DISPATCH', eventType: 'DISPATCHED', description: 'Inicio del transporte',
      lotCode: 'LOT-2026-000001', lotDepth: 0, actorName: null, source: 'SYSTEM', location: { description: 'Lurín', latitude: null, longitude: null },
      from: null, to: null, quantity: 500, unit: 'KG', operationId: 't1', operationKind: 'TRANSPORT', counterpartName: 'Carlos Transporte', publicVisible: true },
  ],
  transports: [
    { id: 't1', status: 'COMPLETED', carrierParticipantId: 'c1', carrierName: 'Carlos Transporte', shipperParticipantId: 'b1', shipperName: 'Acopio Chorrillos',
      origin: 'Lurín', destination: 'Chorrillos', vehiclePlate: 'ABC-123', vehicleType: 'TRUCK', driverName: null,
      lots: [{ lotId: 'l1', lotCode: 'LOT-2026-000001', quantity: 500, unit: 'KG' }], createdAt: '2026-11-21T12:00:00Z', startedAt: '2026-11-21T13:30:00Z',
      arrivedAt: '2026-11-21T17:00:00Z', deliveredAt: '2026-11-21T17:20:00Z', completedAt: '2026-11-21T17:30:00Z', cancelledAt: null, trackingPointCount: 0,
      trackingTruncated: false, trackingPoints: [],
      delivery: { receiverParticipantId: 'b1', receiverName: 'Acopio Chorrillos', receiverCapability: 'COLLECTOR', deliveredAt: '2026-11-21T17:20:00Z',
        receptionStatus: 'ACCEPTED', deliveredQuantity: 500, rejectedQuantity: 0, unit: 'KG', observations: null } },
  ],
  agreements: [],
  missingData: ['Sin puntos GPS registrados: el recorrido se muestra solo con los eventos.'],
};

describe('Trazabilidad de lote', () => {
  it('reconstruye origen → salida → transportista → destino → receptor y avisa de los datos faltantes', async () => {
    renderAt('/trazabilidad/lotes/l1', (u) => (u.pathname === '/api/v1/oversight/lots/l1/traceability' ? { status: 200, body: trace } : base(u)), sessionFor('REGULATOR'));
    expect(await screen.findByRole('heading', { name: 'Trazabilidad del lote LOT-2026-000001' })).toBeInTheDocument();
    const chain = screen.getByRole('list', { name: 'Recorrido del lote' });
    expect(chain).toHaveTextContent('Juan Pérez');
    expect(chain).toHaveTextContent('Carlos Transporte · ABC-123');
    expect(chain).toHaveTextContent('Sin puntos GPS');
    expect(chain).toHaveTextContent('Acopio Chorrillos');
    expect(screen.getByText(/Sin puntos GPS registrados/)).toBeInTheDocument();
    expect(screen.getByText(/no establece la causa de un problema sanitario/)).toBeInTheDocument();
    expect(screen.getByText('🚚 Transportista: Carlos Transporte')).toBeInTheDocument();
    // Vista de movimientos
    fireEvent.click(screen.getByRole('button', { name: 'Movimientos' }));
    expect(screen.getAllByRole('table')[0]).toHaveTextContent('Despacho');
    // El fiscalizador no tiene el enlace a la ficha técnica administrativa
    expect(screen.queryByRole('link', { name: 'Ficha técnica y QR' })).toBeNull();
  });
});

describe('Gestión de datos antiguos', () => {
  it('vista previa, doble confirmación y envío del total confirmado', async () => {
    const { calls } = renderAt(
      '/gestion/datos',
      (u, init) => {
        if (u.pathname === '/api/v1/admin/data-retention/preview')
          return { status: 200, body: { before: u.searchParams.get('before'), latestAllowed: '2026-10-27', minAgeDays: 30, selected: ['ENDED_NEGOTIATIONS'],
            deletable: [{ key: 'ENDED_NEGOTIATIONS', label: 'Negociaciones terminadas sin acuerdo', count: 7, deletable: true, reason: 'No intervienen en la trazabilidad.' }],
            protectedData: [{ key: 'LOTS', label: 'Lotes y sublotes', count: 40, deletable: false, reason: 'Necesario para reconstruir la trazabilidad: no se elimina.' }], total: 7 } };
        if (u.pathname === '/api/v1/admin/data-retention/purge' && init?.method === 'POST')
          return { status: 200, body: { before: '2025-01-01', deleted: { ENDED_NEGOTIATIONS: 7 }, total: 7, auditId: 'abcdef12-0000' } };
        return base(u);
      },
      sessionFor('ADMIN'),
    );
    fireEvent.change(screen.getByLabelText('Eliminar información anterior a'), { target: { value: '2025-01-01' } });
    fireEvent.click(screen.getByRole('button', { name: 'Buscar registros' }));
    expect(await screen.findByText('🔒 Lotes y sublotes')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Eliminar 7 registros/ }));
    expect(screen.getByText('⚠️ Esta acción es irreversible.')).toBeInTheDocument();
    const confirm = screen.getByRole('button', { name: 'Confirmar eliminación' });
    expect(confirm).toBeDisabled();
    fireEvent.click(screen.getByLabelText(/no se puede deshacer/));
    fireEvent.click(confirm);
    expect(await screen.findByText(/Se eliminaron 7 registros/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')!.body).toEqual({ before: '2025-01-01', categories: ['ENDED_NEGOTIATIONS'], expectedTotal: 7, confirm: true });
  });
});
