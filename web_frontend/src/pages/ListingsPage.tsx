import { useState } from 'react';
import type { ListingRow } from '../api/oversight';
import { useAuth } from '../auth';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { Badge, DateRange, Empty, ExportButton, LiveIndicator, PageHeader, ProductFilter, ProductName, SearchBox, SortTh, q } from '../components/ui';
import { AGE_BUCKETS, AGE_LABEL, LISTING_STATUS_LABEL, LISTING_STATUS_TONE, ROLE_LABEL, ageText, formatMoney } from '../lib/catalog';
import { longDate, type PresetKey } from '../lib/dates';
import { formatQuantity, unitLabel } from '../lib/format';
import { useLiveRefresh } from '../lib/live';
import { Link } from '../router';

const AGE_TONE: Record<string, string> = { RECENT: 'active', NORMAL: 'info', OLD: 'warn', VERY_OLD: 'danger' };

function param(name: string): string {
  try {
    return new URLSearchParams(window.location.search).get(name) ?? '';
  } catch {
    return '';
  }
}

/** Antigüedad visible: texto + insignia (nunca solo color). */
export function AgeBadge({ row }: { row: ListingRow }) {
  return (
    <span className="age">
      <Badge tone={AGE_TONE[row.ageCategory]}>{AGE_LABEL[row.ageCategory]}</Badge>
      <span className="muted small">{row.closedAt ? `${row.ageDays} días en mercado` : `Publicado ${ageText(row.ageDays)}`}</span>
    </span>
  );
}

/**
 * Productos en mercado (ofertas) y necesidades (prompt §8–§11, §41, §49). Filtros y orden en el servidor;
 * la exportación usa exactamente los mismos filtros. El fiscalizador no recibe precios.
 */
export function ListingsPage({ kind }: { kind: 'OFFER' | 'PURCHASE_REQUEST' }) {
  const api = useApi();
  const { session } = useAuth();
  const regulator = session?.user.role === 'REGULATOR';
  const offers = kind === 'OFFER';
  const [products, setProducts] = useState<string[]>([]);
  const [status, setStatus] = useState(param('status') || 'ACTIVE');
  const [age, setAge] = useState(param('age'));
  const [range, setRange] = useState<{ from: string; to: string; preset?: PresetKey | 'all' }>({ from: '', to: '', preset: 'all' });
  const [text, setText] = useState('');
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);
  const [view, setView] = useState<'cards' | 'table'>('table');
  const filters = q({ listingType: kind, productType: products, status, age, from: range.from, to: range.to, q: text, sort });
  const key = JSON.stringify(filters);
  const data = useAsync(() => api.oversightListings({ ...filters, page, size: 20 }), [api, key, page]);
  const live = useLiveRefresh(() => data.reload());
  const reset = () => {
    setProducts([]);
    setStatus('ACTIVE');
    setAge('');
    setRange({ from: '', to: '', preset: 'all' });
    setText('');
    setPage(0);
  };
  const set = <T,>(f: (v: T) => void) => (v: T) => {
    f(v);
    setPage(0);
  };

  return (
    <section>
      <PageHeader
        title={offers ? 'Productos en mercado' : 'Necesidades de compra'}
        subtitle={offers ? 'Ofertas publicadas por productores e intermediarios, con su antigüedad en el mercado.' : 'Demandas publicadas por acopiadores y compradores.'}
        actions={
          <>
            <LiveIndicator state={live} />
            <ExportButton dataset="listings" query={filters} />
          </>
        }
      />
      <div className="filter-panel card">
        <ProductFilter value={products} onChange={set(setProducts)} />
        <div className="filter-row">
          <label className="inline-field">
            Estado{' '}
            <select value={status} onChange={(e) => set(setStatus)(e.target.value)}>
              <option value="">Todos</option>
              <option value="ACTIVE">Activo</option>
              <option value="FULLY_COMMITTED">{offers ? 'Vendido / comprometido' : 'Atendida / comprometida'}</option>
              <option value="CLOSED">Cerrado o retirado</option>
            </select>
          </label>
          <label className="inline-field">
            Tiempo en mercado{' '}
            <select value={age} onChange={(e) => set(setAge)(e.target.value)}>
              <option value="">Cualquiera</option>
              {AGE_BUCKETS.map(([k, label]) => (
                <option key={k} value={k}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <SearchBox value={text} onChange={set(setText)} placeholder="Ubicación, productor o variedad…" />
        </div>
        <div className="filter-row">
          <span className="muted small">Fecha de publicación:</span>
          <DateRange value={range} allowEmpty onChange={set(setRange)} />
          <button type="button" className="link-button" onClick={reset}>
            Limpiar filtros
          </button>
        </div>
        <p className="muted small">
          Antigüedad: Reciente (0–3 días) · Normal (4–7) · Antiguo (8–30) · Muy antiguo (más de 30). Se mide desde la publicación hasta hoy o hasta el cierre.
        </p>
      </div>

      <section className="card">
        <div className="card-head">
          <h2>{data.data ? `${data.data.totalElements.toLocaleString('es-PE')} ${offers ? 'productos' : 'necesidades'}` : 'Resultados'}</h2>
          <div className="segmented" role="group" aria-label="Vista">
            <button type="button" className={view === 'table' ? 'on' : undefined} onClick={() => setView('table')}>
              Tabla
            </button>
            <button type="button" className={view === 'cards' ? 'on' : undefined} onClick={() => setView('cards')}>
              Tarjetas
            </button>
          </div>
        </div>
        {data.loading && <Loading />}
        {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
        {data.data && data.data.content.length === 0 && <Empty>No hay publicaciones con estos filtros.</Empty>}
        {data.data && data.data.content.length > 0 && view === 'cards' && (
          <div className="listing-cards">
            {data.data.content.map((r) => (
              <article key={r.id} className="listing-card">
                <h3>
                  <ProductName code={r.productType} /> {r.variety && <span className="muted">· {r.variety}</span>}
                </h3>
                <p className="big">{formatQuantity(r.availableQuantity, r.unit)}</p>
                {!regulator && r.unitPrice !== null && (
                  <p>
                    {formatMoney(r.unitPrice, r.currency)}/{unitLabel(r.unit)}
                  </p>
                )}
                <p>
                  {ROLE_LABEL[r.participantRole] ?? 'Participante'}: <Link to={`/actores/${r.participantId}`}>{r.participantName}</Link>
                </p>
                <p>📍 {r.locationDescription}</p>
                <AgeBadge row={r} />
                <p>
                  <Badge tone={LISTING_STATUS_TONE[r.status]}>{LISTING_STATUS_LABEL[r.status] ?? r.status}</Badge>
                </p>
              </article>
            ))}
          </div>
        )}
        {data.data && data.data.content.length > 0 && view === 'table' && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <SortTh field="productType" label="Producto" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <SortTh field="quantity" label="Cantidad" sort={sort} onSort={set(setSort)} />
                  {!regulator && <th className="num">Precio</th>}
                  <SortTh field="participantName" label={offers ? 'Productor / vendedor' : 'Comprador'} sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <SortTh field="location" label="Ubicación" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  <SortTh field="createdAt" label="Publicado" sort={sort} onSort={set(setSort)} />
                  <th>Antigüedad</th>
                  <SortTh field="status" label="Estado" sort={sort} onSort={set(setSort)} defaultDir="asc" />
                  {offers && <th>Lotes</th>}
                </tr>
              </thead>
              <tbody>
                {data.data.content.map((r) => (
                  <tr key={r.id}>
                    <td>
                      <ProductName code={r.productType} />
                      {r.variety && <div className="muted small">{r.variety}</div>}
                    </td>
                    <td className="num">
                      {formatQuantity(r.availableQuantity, r.unit)}
                      {r.availableQuantity !== r.quantity && <div className="muted small">de {formatQuantity(r.quantity, r.unit)}</div>}
                    </td>
                    {!regulator && <td className="num">{r.unitPrice !== null ? `${formatMoney(r.unitPrice, r.currency)}/${unitLabel(r.unit)}` : 'A negociar'}</td>}
                    <td>
                      <Link to={`/actores/${r.participantId}`}>{r.participantName}</Link>
                      <div className="muted small">{ROLE_LABEL[r.participantRole]}</div>
                    </td>
                    <td>{r.locationDescription}</td>
                    <td className="nowrap">{longDate(r.createdAt)}</td>
                    <td>
                      <AgeBadge row={r} />
                    </td>
                    <td>
                      <Badge tone={LISTING_STATUS_TONE[r.status]}>{LISTING_STATUS_LABEL[r.status] ?? r.status}</Badge>
                    </td>
                    {offers && (
                      <td className="mono small">
                        {r.lotCodes.length === 0
                          ? '—'
                          : r.lotCodes.map((c) => (
                              <div key={c}>
                                <Link to={`/trazabilidad/lotes?q=${encodeURIComponent(c)}`}>{c}</Link>
                              </div>
                            ))}
                      </td>
                    )}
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
