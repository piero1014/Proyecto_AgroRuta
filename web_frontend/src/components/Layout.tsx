import { useState, type ReactNode } from 'react';
import { apiBaseUrl } from '../api/client';
import { ROLE_LABEL, useAuth } from '../auth';
import { Link, useRouter } from '../router';

export interface NavItem {
  to: string;
  label: string;
  icon: string;
}

export interface NavGroup {
  title?: string;
  items: NavItem[];
}

/** Menú del administrador (prompt §35/§37). */
export const ADMIN_MENU: NavGroup[] = [
  { items: [{ to: '/panel', label: 'Dashboard', icon: '📊' }] },
  {
    title: 'Mercado',
    items: [
      { to: '/mercado/productos', label: 'Productos', icon: '🧺' },
      { to: '/mercado/necesidades', label: 'Necesidades', icon: '📋' },
      { to: '/mercado/historial', label: 'Historial', icon: '🕘' },
    ],
  },
  {
    title: 'Usuarios',
    items: [
      { to: '/actores/productores', label: 'Productores', icon: '🌱' },
      { to: '/actores/transportistas', label: 'Transportistas', icon: '🚚' },
      { to: '/actores/acopiadores', label: 'Acopiadores', icon: '🏪' },
    ],
  },
  {
    title: 'Operaciones',
    items: [
      { to: '/operaciones/negociaciones', label: 'Negociaciones', icon: '🤝' },
      { to: '/operaciones/transportes', label: 'Transportes', icon: '🛣️' },
    ],
  },
  {
    title: 'Trazabilidad',
    items: [
      { to: '/trazabilidad/lotes', label: 'Lotes', icon: '📦' },
      { to: '/trazabilidad/historial', label: 'Historial', icon: '🧾' },
      { to: '/trazabilidad/mapa', label: 'Mapa', icon: '🗺️' },
    ],
  },
  {
    title: 'Reportes',
    items: [
      { to: '/reportes', label: 'Indicadores', icon: '📈' },
      { to: '/reportes/exportar', label: 'Exportar datos', icon: '⬇️' },
    ],
  },
  {
    title: 'Gestión',
    items: [
      { to: '/gestion/datos', label: 'Datos antiguos', icon: '🗄️' },
      { to: '/gestion/auditoria', label: 'Auditoría', icon: '🔍' },
    ],
  },
  {
    title: 'Configuración',
    items: [
      { to: '/config/cuentas', label: 'Cuentas de usuario', icon: '🔑' },
      { to: '/config/participantes', label: 'Participantes', icon: '🪪' },
    ],
  },
];

/** Menú del fiscalizador (prompt §36): consulta, trazabilidad y reportes; sin herramientas administrativas. */
export const REGULATOR_MENU: NavGroup[] = [
  { items: [{ to: '/panel', label: 'Dashboard', icon: '📊' }] },
  {
    title: 'Trazabilidad',
    items: [
      { to: '/trazabilidad/lotes', label: 'Buscar lote', icon: '🔎' },
      { to: '/trazabilidad/historial', label: 'Historial', icon: '🧾' },
      { to: '/trazabilidad/mapa', label: 'Mapa', icon: '🗺️' },
    ],
  },
  { title: 'Mercado', items: [{ to: '/mercado/productos', label: 'Productos', icon: '🧺' }] },
  {
    title: 'Reportes',
    items: [
      { to: '/reportes', label: 'Indicadores', icon: '📈' },
      { to: '/reportes/exportar', label: 'Exportar datos', icon: '⬇️' },
    ],
  },
];

function GlobalSearch() {
  const { navigate } = useRouter();
  const [value, setValue] = useState('');
  return (
    <form
      className="global-search"
      role="search"
      onSubmit={(e) => {
        e.preventDefault();
        const v = value.trim();
        if (v) navigate(`/trazabilidad/lotes?q=${encodeURIComponent(v)}`);
      }}
    >
      <span aria-hidden="true">🔎</span>
      <input aria-label="Buscar lote, producto o productor" placeholder="Buscar lote, producto o productor…" value={value} onChange={(e) => setValue(e.target.value)} />
    </form>
  );
}

export function Layout({ children }: { children: ReactNode }) {
  const { path } = useRouter();
  const { session, logout } = useAuth();
  const [open, setOpen] = useState(false);
  const role = session?.user.role;
  const menu = role === 'ADMIN' ? ADMIN_MENU : REGULATOR_MENU;
  const isActive = (to: string) => path === to || (to !== '/panel' && to !== '/reportes' && path.startsWith(`${to}/`));
  return (
    <div className={`shell${open ? ' nav-open' : ''}`}>
      <aside className="sidebar" aria-label="Navegación principal">
        <Link to="/panel" className="brand" onClick={() => setOpen(false)}>
          <img src="/agroruta_logo.png" alt="" width={34} height={42} />
          <span>
            <strong>AgroRuta</strong>
            <small>{role === 'ADMIN' ? 'Administración' : 'Fiscalización'}</small>
          </span>
        </Link>
        <nav>
          {menu.map((g, i) => (
            <div key={g.title ?? i} className="nav-group">
              {g.title && <span className="nav-title">{g.title}</span>}
              {g.items.map((it) => (
                <Link key={it.to} to={it.to} className={isActive(it.to) ? 'active' : undefined} aria-current={isActive(it.to) ? 'page' : undefined} onClick={() => setOpen(false)}>
                  <span aria-hidden="true">{it.icon}</span> {it.label}
                </Link>
              ))}
            </div>
          ))}
        </nav>
        {role === 'REGULATOR' && <p className="sidebar-note">Acceso de solo lectura. Sin precios ni datos de contacto.</p>}
      </aside>
      <div className="main">
        <header className="topbar">
          <button type="button" className="menu-toggle" aria-label="Abrir menú" aria-expanded={open} onClick={() => setOpen((v) => !v)}>
            ☰
          </button>
          <GlobalSearch />
          <span className="user-box">
            <span className="user-name">{session?.user.username}</span>
            <span className="user-role">{ROLE_LABEL[role ?? '']}</span>
            <button type="button" className="secondary small" onClick={logout}>
              Cerrar sesión
            </button>
          </span>
        </header>
        <main className="content">{children}</main>
        <footer className="footer muted small">Backend: {apiBaseUrl()} · Los permisos los aplica el servidor según el rol de la cuenta.</footer>
      </div>
      {open && <button type="button" className="scrim" aria-label="Cerrar menú" onClick={() => setOpen(false)} />}
    </div>
  );
}
