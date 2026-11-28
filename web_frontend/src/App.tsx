import type { ReactNode } from 'react';
import { useAuth } from './auth';
import { Layout } from './components/Layout';
import { ActivityPage } from './pages/ActivityPage';
import { ActorDetailPage, ActorsPage } from './pages/ActorsPage';
import { DashboardPage } from './pages/DashboardPage';
import { AuditPage, DataManagementPage } from './pages/DataManagementPage';
import { ExportPage } from './pages/ExportPage';
import { ListingsPage } from './pages/ListingsPage';
import { LoginPage } from './pages/LoginPage';
import { LotDetailPage } from './pages/LotDetailPage';
import { LotSearchPage } from './pages/LotSearchPage';
import { LotTracePage } from './pages/LotTracePage';
import { MarketplacePage } from './pages/MarketplacePage';
import { OversightMapPage } from './pages/OversightMapPage';
import { ParticipantsPage } from './pages/ParticipantsPage';
import { PublicLotPage } from './pages/PublicLotPage';
import { ReportsPage } from './pages/ReportsPage';
import { TransportDetailPage } from './pages/TransportDetailPage';
import { TransportsPage } from './pages/TransportsPage';
import { UsersPage } from './pages/UsersPage';
import { Link, matchPath } from './router';
import { useRouter } from './router';

type Role = 'ADMIN' | 'REGULATOR';

/** Rutas de versiones anteriores (Sprints 1–7) que siguen funcionando. */
const LEGACY: Record<string, string> = {
  '/': '/panel',
  '/admin': '/panel',
  '/admin/panel': '/panel',
  '/regulador': '/panel',
  '/admin/lotes': '/trazabilidad/lotes',
  '/admin/transportes': '/operaciones/transportes',
  '/admin/marketplace': '/operaciones/negociaciones',
  '/admin/participantes': '/config/participantes',
  '/admin/usuarios': '/config/cuentas',
};

const ACTOR_ROLE: Record<string, 'PRODUCER' | 'CARRIER' | 'COLLECTOR'> = {
  productores: 'PRODUCER',
  transportistas: 'CARRIER',
  acopiadores: 'COLLECTOR',
};

/**
 * Resuelve la página. `only` indica qué roles la ven; el servidor aplica los mismos permisos (ADR-042/048/049),
 * de modo que ocultar una ruta nunca es la única protección.
 */
function route(path: string, role: Role): { page: ReactNode; only?: Role[] } | null {
  const p = LEGACY[path] ?? path;
  let m: Record<string, string> | null;
  if ((m = matchPath('/trazabilidad/lotes/:id', p))) return { page: <LotTracePage id={m.id} /> };
  if ((m = matchPath('/admin/lotes/:id', p))) return { page: <LotDetailPage id={m.id} />, only: ['ADMIN'] };
  if ((m = matchPath('/operaciones/transportes/:id', p)) || (m = matchPath('/admin/transportes/:id', p)))
    return { page: <TransportDetailPage id={m.id} />, only: ['ADMIN'] };
  if ((m = matchPath('/actores/:segment', p))) {
    const r = ACTOR_ROLE[m.segment];
    return r ? { page: <ActorsPage key={r} role={r} />, only: ['ADMIN'] } : { page: <ActorDetailPage id={m.segment} /> };
  }
  switch (p) {
    case '/panel':
      return { page: <DashboardPage /> };
    case '/mercado/productos':
      return { page: <ListingsPage key="offers" kind="OFFER" /> };
    case '/mercado/necesidades':
      return { page: <ListingsPage key="needs" kind="PURCHASE_REQUEST" />, only: ['ADMIN'] };
    case '/mercado/historial':
      return {
        page: <ActivityPage key="market" title="Historial del mercado" subtitle="Publicaciones, negociaciones y acuerdos registrados." defaultCategories={['MARKET', 'NEGOTIATION', 'COMMERCE']} />,
        only: ['ADMIN'],
      };
    case '/trazabilidad/lotes':
      return { page: <LotSearchPage /> };
    case '/trazabilidad/historial':
      return { page: <ActivityPage key="trace" title="Historial de movimientos" subtitle="Eventos de lotes y transportes: registro, salida, traslados, entregas y divisiones." defaultCategories={['LOT', 'TRANSPORT']} /> };
    case '/trazabilidad/mapa':
      return { page: <OversightMapPage /> };
    case '/operaciones/negociaciones':
      return { page: <MarketplacePage />, only: ['ADMIN'] };
    case '/operaciones/transportes':
      return { page: <TransportsPage />, only: ['ADMIN'] };
    case '/reportes':
      return { page: <ReportsPage audience={role === 'ADMIN' ? 'admin' : 'regulator'} /> };
    case '/reportes/exportar':
      return { page: <ExportPage /> };
    case '/gestion/datos':
      return { page: <DataManagementPage />, only: ['ADMIN'] };
    case '/gestion/auditoria':
      return { page: <AuditPage />, only: ['ADMIN'] };
    case '/config/cuentas':
      return { page: <UsersPage />, only: ['ADMIN'] };
    case '/config/participantes':
      return { page: <ParticipantsPage />, only: ['ADMIN'] };
    default:
      return null;
  }
}

/**
 * Áreas por rol: la ficha pública del QR no requiere sesión; ADMIN y REGULATOR (fiscalizador) usan la
 * plataforma web; OPERATOR usa la app móvil.
 */
export function App() {
  const { path } = useRouter();
  const { session, logout } = useAuth();
  // Ficha pública del QR (ADR-050): /traceability/{token}; /lote/{token} se mantiene por compatibilidad.
  const pub = matchPath('/traceability/:token', path) ?? matchPath('/lote/:token', path);
  if (pub) return <PublicLotPage token={pub.token} />;
  if (!session) return <LoginPage />;

  const role = session.user.role;
  if (role === 'OPERATOR') {
    return (
      <main className="login">
        <div className="card login-card">
          <h1>Usa la app móvil</h1>
          <p>La web es para administración y fiscalización. Las cuentas de operador trabajan desde la app AgroRuta.</p>
          <button type="button" onClick={logout}>
            Cerrar sesión
          </button>
        </div>
      </main>
    );
  }
  const r = route(path, role);
  let page: ReactNode;
  if (!r) {
    page = (
      <>
        <h1>Página no encontrada</h1>
        <Link to="/panel">Ir al panel</Link>
      </>
    );
  } else if (r.only && !r.only.includes(role)) {
    page = (
      <>
        <h1>Sin acceso</h1>
        <p>Esta sección es de administración. El fiscalizador consulta lotes, trazabilidad, mapa, historial, productos y reportes en modo de solo lectura.</p>
        <Link to="/panel">Ir al panel</Link>
      </>
    );
  } else page = r.page;
  return <Layout>{page}</Layout>;
}
