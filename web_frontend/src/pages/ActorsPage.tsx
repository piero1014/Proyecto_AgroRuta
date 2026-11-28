import { useState } from 'react';
import type { ParticipantRow } from '../api/oversight';
import { useAuth } from '../auth';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { Badge, Empty, ExportButton, Kpi, PageHeader, ProductName, SearchBox, SortTh, q } from '../components/ui';
import { ROLE_LABEL, ROLE_PLURAL, formatCount, productEmoji, productLabel } from '../lib/catalog';
import { longDate } from '../lib/dates';
import { formatQuantity } from '../lib/format';
import { Link } from '../router';
import { RecentActivity } from './ActivityPage';

type Role = 'PRODUCER' | 'CARRIER' | 'COLLECTOR';

/** Columnas por tipo de actor (prompt §12–§14). */
function columns(role: Role): { label: string; value: (r: ParticipantRow) => React.ReactNode; num?: boolean }[] {
  const s = (f: (r: ParticipantRow) => number) => (r: ParticipantRow) => formatCount(f(r));
  switch (role) {
    case 'PRODUCER':
      return [
        { label: 'Lotes', value: s((r) => r.stats.lotsRegistered), num: true },
        { label: 'Productos publicados', value: s((r) => r.stats.offersPublished), num: true },
        { label: 'Ventas', value: s((r) => r.stats.sales), num: true },
      ];
    case 'CARRIER':
      return [
        { label: 'Vehículo', value: (r) => (r.vehicleType ? `${r.vehicleType}${r.vehicleCapacity ? ` · ${formatQuantity(r.vehicleCapacity, r.vehicleCapacityUnit)}` : ''}` : '—') },
        { label: 'Transportes realizados', value: s((r) => r.stats.transportsCompleted), num: true },
        { label: 'Transportes activos', value: s((r) => r.stats.transportsActive), num: true },
      ];
    case 'COLLECTOR':
      return [
        { label: 'Necesidades publicadas', value: s((r) => r.stats.needsPublished), num: true },
        { label: 'Necesidades activas', value: s((r) => r.stats.needsActive), num: true },
        { label: 'Compras realizadas', value: s((r) => r.stats.purchases), num: true },
      ];
  }
}

export function ActorsPage({ role }: { role: Role }) {
  const api = useApi();
  const { session } = useAuth();
  const admin = session?.user.role === 'ADMIN';
  const [text, setText] = useState('');
  const [status, setStatus] = useState('');
  const [sort, setSort] = useState('displayName,asc');
  const [page, setPage] = useState(0);
  const filters = q({ role, status, q: text, sort });
  const key = JSON.stringify(filters);
  const data = useAsync(() => api.oversightParticipants({ ...filters, page, size: 20 }), [api, key, page]);
  const cols = columns(role);
  const zoneLabel = role === 'CARRIER' ? 'Zona de operación' : 'Ubicación';
  return (
    <section>
      <PageHeader
        title={ROLE_PLURAL[role]}
        subtitle="Datos de perfil autorizados y actividad registrada. Teléfono y correo no se muestran."
        actions={<ExportButton dataset="participants" query={filters} />}
      />
      <div className="filter-bar">
        <SearchBox value={text} onChange={(v) => { setText(v); setPage(0); }} placeholder={`Buscar ${ROLE_LABEL[role].toLowerCase()} por nombre o ubicación…`} />
        <label className="inline-field">
          Estado{' '}
          <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            <option value="">Todos</option>
            <option value="ACTIVE">Activo</option>
            <option value="INACTIVE">Inactivo</option>
          </select>
        </label>
      </div>
      <section className="card">
        {data.loading && <Loading />}
        {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
        {data.data && data.data.content.length === 0 && <Empty>No hay {ROLE_PLURAL[role].toLowerCase()} con estos filtros.</Empty>}
        {data.data && data.data.content.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <SortTh field="displayName" label="Nombre" sort={sort} onSort={setSort} defaultDir="asc" />
                  {admin && <th>Documento</th>}
                  <SortTh field="location" label={zoneLabel} sort={sort} onSort={setSort} defaultDir="asc" />
                  {cols.map((c) => (
                    <th key={c.label} className={c.num ? 'num' : undefined}>
                      {c.label}
                    </th>
                  ))}
                  <SortTh field="status" label="Estado" sort={sort} onSort={setSort} defaultDir="asc" />
                  <SortTh field="registeredAt" label="Registro" sort={sort} onSort={setSort} />
                </tr>
              </thead>
              <tbody>
                {data.data.content.map((r) => (
                  <tr key={r.id}>
                    <td>
                      <Link to={`/actores/${r.id}`}>{r.displayName}</Link>
                      {r.mainProducts.length > 0 && (
                        <div className="muted small">{r.mainProducts.slice(0, 4).map((p) => `${productEmoji(p)} ${productLabel(p)}`).join(' · ')}</div>
                      )}
                    </td>
                    {admin && <td className="mono small">{r.documentMasked ?? '—'}</td>}
                    <td>{(role === 'CARRIER' ? r.operationZone : null) ?? r.locationDescription ?? <span className="muted">Sin perfil</span>}</td>
                    {cols.map((c) => (
                      <td key={c.label} className={c.num ? 'num' : undefined}>
                        {c.value(r)}
                      </td>
                    ))}
                    <td>
                      <Badge tone={r.status === 'ACTIVE' ? 'active' : 'danger'}>{r.status === 'ACTIVE' ? 'Activo' : 'Inactivo'}</Badge>
                    </td>
                    <td className="nowrap">{longDate(r.registeredAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {data.data && <Pager page={data.data.page} totalPages={data.data.totalPages} totalElements={data.data.totalElements} onPage={setPage} />}
      </section>
    </section>
  );
}

/** Ficha del actor (prompt §15–§16): datos autorizados, contadores y su historial. */
export function ActorDetailPage({ id }: { id: string }) {
  const api = useApi();
  const { session } = useAuth();
  const admin = session?.user.role === 'ADMIN';
  const data = useAsync(() => api.oversightParticipant(id), [api, id]);
  if (data.loading) return <Loading />;
  if (data.error || !data.data) return <ErrorBox error={data.error} onRetry={data.reload} />;
  const p = data.data;
  const s = p.stats;
  return (
    <section>
      <PageHeader
        title={p.displayName}
        subtitle={
          <>
            <Badge tone="info">{ROLE_LABEL[p.role]}</Badge> <Badge tone={p.status === 'ACTIVE' ? 'active' : 'danger'}>{p.status === 'ACTIVE' ? 'Activo' : 'Inactivo'}</Badge>{' '}
            <span className="muted">Registrado el {longDate(p.registeredAt)}</span>
          </>
        }
        actions={<Link to={`/${p.role === 'PRODUCER' ? 'actores/productores' : p.role === 'CARRIER' ? 'actores/transportistas' : 'actores/acopiadores'}`}>← {ROLE_PLURAL[p.role]}</Link>}
      />
      <div className="grid-2">
        <section className="card">
          <h2>Datos del actor</h2>
          <dl>
            <dt>Ubicación</dt>
            <dd>{p.locationDescription ?? <span className="muted">Información no registrada</span>}</dd>
            {p.operationZone && (
              <>
                <dt>{p.role === 'PRODUCER' ? 'Zona de producción' : 'Zona de operación'}</dt>
                <dd>{p.operationZone}</dd>
              </>
            )}
            {admin && (
              <>
                <dt>Documento</dt>
                <dd className="mono">{p.documentMasked ?? '—'}</dd>
              </>
            )}
            {p.businessType && (
              <>
                <dt>Tipo</dt>
                <dd>{p.businessType}</dd>
              </>
            )}
            {p.mainProducts.length > 0 && (
              <>
                <dt>Productos</dt>
                <dd>
                  {p.mainProducts.map((c) => (
                    <span key={c} className="tag">
                      <ProductName code={c} />
                    </span>
                  ))}
                </dd>
              </>
            )}
            {p.vehicleType && (
              <>
                <dt>Vehículo</dt>
                <dd>
                  {p.vehicleType}
                  {p.vehicleCapacity ? ` · ${formatQuantity(p.vehicleCapacity, p.vehicleCapacityUnit)}` : ''}
                </dd>
              </>
            )}
            <dt>Última actividad</dt>
            <dd>{s.lastActivityAt ? longDate(s.lastActivityAt) : '—'}</dd>
          </dl>
          {!p.hasProfile && <p className="muted small">Participante creado por administración, sin perfil de registro: ubicación y datos de rol no registrados.</p>}
          <p className="muted small">El teléfono y el correo son privados y no se muestran en la plataforma web.</p>
        </section>
        <div className="kpis kpis-2">
          {p.role === 'PRODUCER' && (
            <>
              <Kpi label="Lotes registrados" value={formatCount(s.lotsRegistered)} />
              <Kpi label="Productos publicados" value={formatCount(s.offersPublished)} note={`${formatCount(s.offersActive)} activos`} />
              <Kpi label="Ventas" value={formatCount(s.sales)} />
              <Kpi label="Transportes solicitados" value={formatCount(s.transportRequests)} />
            </>
          )}
          {p.role === 'CARRIER' && (
            <>
              <Kpi label="Transportes realizados" value={formatCount(s.transportsCompleted)} />
              <Kpi label="Transportes activos" value={formatCount(s.transportsActive)} />
              <Kpi label="Ventas" value={formatCount(s.sales)} />
              <Kpi label="Compras" value={formatCount(s.purchases)} />
            </>
          )}
          {p.role === 'COLLECTOR' && (
            <>
              <Kpi label="Necesidades publicadas" value={formatCount(s.needsPublished)} note={`${formatCount(s.needsActive)} activas`} />
              <Kpi label="Compras realizadas" value={formatCount(s.purchases)} />
              <Kpi label="Ventas" value={formatCount(s.sales)} />
              <Kpi label="Transportes solicitados" value={formatCount(s.transportRequests)} />
            </>
          )}
        </div>
      </div>
      <section className="card">
        <div className="card-head">
          <h2>Historial</h2>
          <Link to={`/mercado/historial?participantId=${p.id}`}>Ver con filtros</Link>
        </div>
        <RecentActivity participantId={p.id} size={20} />
      </section>
    </section>
  );
}
