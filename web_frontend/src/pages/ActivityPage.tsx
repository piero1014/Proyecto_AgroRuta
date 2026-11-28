import { useState } from 'react';
import type { ActivityRow } from '../api/oversight';
import { ChartCard, LineChart } from '../components/charts';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { DateRange, Empty, ExportButton, LiveIndicator, PageHeader, ProductFilter, SearchBox, q } from '../components/ui';
import { ACTIVITY_ICON, CATEGORY_LABEL, productEmoji, productLabel } from '../lib/catalog';
import { bucketLabel, limaDay, longDate, timeOnly, type PresetKey } from '../lib/dates';
import { formatQuantity } from '../lib/format';
import { useLiveRefresh } from '../lib/live';
import { Link } from '../router';

const CATEGORIES = ['LOT', 'MARKET', 'NEGOTIATION', 'COMMERCE', 'TRANSPORT', 'USERS'];

function initialParam(name: string): string {
  try {
    return new URLSearchParams(window.location.search).get(name) ?? '';
  } catch {
    return '';
  }
}

/** Enlace al registro de origen de un evento (lote, actor). */
function ActivityLinks({ r }: { r: ActivityRow }) {
  return (
    <span className="activity-links">
      {r.lotId && r.lotCode && (
        <Link to={`/trazabilidad/lotes/${r.lotId}`} className="mono">
          {r.lotCode}
        </Link>
      )}
      {!r.lotId && r.lotCode && <span className="mono">{r.lotCode}</span>}
      {r.participantId && r.participantName && <Link to={`/actores/${r.participantId}`}>{r.participantName}</Link>}
      {r.counterpartId && r.counterpartName && (
        <>
          {' '}
          → <Link to={`/actores/${r.counterpartId}`}>{r.counterpartName}</Link>
        </>
      )}
    </span>
  );
}

/** Línea temporal agrupada por día (hora de Lima). */
export function ActivityTimeline({ rows }: { rows: ActivityRow[] }) {
  if (rows.length === 0) return <Empty>No hay eventos registrados con estos filtros.</Empty>;
  const days: [string, ActivityRow[]][] = [];
  for (const r of rows) {
    const d = limaDay(r.occurredAt);
    const last = days[days.length - 1];
    if (last && last[0] === d) last[1].push(r);
    else days.push([d, [r]]);
  }
  return (
    <div className="activity">
      {days.map(([day, items]) => (
        <div key={day} className="activity-day">
          <h3>{longDate(day)}</h3>
          <ul>
            {items.map((r) => (
              <li key={`${r.entityType}-${r.entityId}-${r.type}-${r.occurredAt}`} className={`activity-item cat-${r.category.toLowerCase()}`}>
                <span className="activity-icon" aria-hidden="true">
                  {ACTIVITY_ICON[r.category] ?? '•'}
                </span>
                <span className="activity-time">{timeOnly(r.occurredAt)}</span>
                <span className="activity-body">
                  <span className="activity-title">{r.title}</span>
                  <span className="activity-meta">
                    <span className="tag">{CATEGORY_LABEL[r.category] ?? r.category}</span>
                    {r.productType && (
                      <span>
                        {productEmoji(r.productType)} {productLabel(r.productType)}
                      </span>
                    )}
                    {r.locationDescription && <span>📍 {r.locationDescription}</span>}
                    <ActivityLinks r={r} />
                  </span>
                </span>
              </li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}

/** Lista compacta de los últimos eventos (para paneles y fichas de actor). */
export function RecentActivity({ productType, participantId, category, size = 8 }: { productType?: string | null; participantId?: string; category?: string; size?: number }) {
  const api = useApi();
  const data = useAsync(() => api.activity(q({ productType, participantId, category, page: 0, size })), [api, productType, participantId, category, size]);
  if (data.loading) return <Loading />;
  if (data.error) return <ErrorBox error={data.error} onRetry={data.reload} />;
  return <ActivityTimeline rows={data.data?.content ?? []} />;
}

/**
 * Historial general (prompt §16, §26): eventos reales compuestos por el servidor, con filtros por fecha, tipo,
 * producto, lote, actor y texto; vista de línea temporal o tabla, gráfico por periodo y exportación CSV.
 */
export function ActivityPage({ title, subtitle, defaultCategories }: { title: string; subtitle: string; defaultCategories: string[] }) {
  const api = useApi();
  const [range, setRange] = useState<{ from: string; to: string; preset?: PresetKey | 'all' }>({ from: '', to: '', preset: 'all' });
  const participantId = initialParam('participantId') || undefined;
  // Con un actor elegido se muestran todos sus eventos, no solo los de la sección.
  const [categories, setCategories] = useState<string[]>(participantId ? [] : defaultCategories);
  const [products, setProducts] = useState<string[]>([]);
  const [text, setText] = useState('');
  const [lotCode, setLotCode] = useState(initialParam('lotCode'));
  const [view, setView] = useState<'timeline' | 'table'>('timeline');
  const [page, setPage] = useState(0);
  const filters = q({ from: range.from, to: range.to, category: categories, productType: products, lotCode, q: text, participantId });
  const key = JSON.stringify(filters);
  const rows = useAsync(() => api.activity({ ...filters, page, size: 25 }), [api, key, page]);
  const summary = useAsync(() => api.activitySummary(filters), [api, key]);
  const live = useLiveRefresh(() => {
    rows.reload();
    summary.reload();
  });
  const toggle = (c: string) => {
    setPage(0);
    setCategories((v) => (v.includes(c) ? v.filter((x) => x !== c) : [...v, c]));
  };
  const s = summary.data;
  const shown = (s ? Object.keys(s.byCategory) : []).filter((c) => categories.length === 0 || categories.includes(c)).slice(0, 4);

  return (
    <section>
      <PageHeader title={title} subtitle={subtitle} actions={<><LiveIndicator state={live} /><ExportButton dataset="activity" query={filters} /></>} />
      <div className="filter-panel card">
        <DateRange value={range} allowEmpty onChange={(v) => { setRange(v); setPage(0); }} />
        <div className="chips" role="group" aria-label="Tipo de evento">
          {CATEGORIES.map((c) => (
            <button key={c} type="button" className={`chip${categories.includes(c) ? ' on' : ''}`} aria-pressed={categories.includes(c)} onClick={() => toggle(c)}>
              {ACTIVITY_ICON[c]} {CATEGORY_LABEL[c]}
            </button>
          ))}
        </div>
        <ProductFilter value={products} onChange={(v) => { setProducts(v); setPage(0); }} />
        <div className="filter-row">
          <SearchBox value={text} onChange={(v) => { setText(v); setPage(0); }} placeholder="Buscar actor, ubicación o producto…" />
          <SearchBox value={lotCode} onChange={(v) => { setLotCode(v); setPage(0); }} placeholder="Código de lote" />
          {participantId && <span className="tag">Filtrado por actor</span>}
          <button type="button" className="link-button" onClick={() => { setRange({ from: '', to: '', preset: 'all' }); setCategories(defaultCategories); setProducts([]); setText(''); setLotCode(''); setPage(0); }}>
            Limpiar filtros
          </button>
        </div>
      </div>

      {s && (
        <ChartCard
          title={`Eventos por ${s.granularity === 'DAY' ? 'día' : 'mes'}`}
          subtitle={`${longDate(s.from)} – ${longDate(s.to)}${range.preset === 'all' ? ' (últimos 30 días; elija un periodo para ampliar)' : ''}`}
          table={{ headers: ['Periodo', 'Total', ...shown.map((c) => CATEGORY_LABEL[c] ?? c)], rows: s.series.map((b) => [bucketLabel(b.bucket), b.total, ...shown.map((c) => b.byCategory[c] ?? 0)]) }}
        >
          <LineChart
            categories={s.series.map((b) => bucketLabel(b.bucket))}
            series={shown.map((c) => ({ name: CATEGORY_LABEL[c] ?? c, values: s.series.map((b) => b.byCategory[c] ?? 0) }))}
          />
        </ChartCard>
      )}

      <section className="card">
        <div className="card-head">
          <h2>{rows.data ? `${rows.data.totalElements.toLocaleString('es-PE')} eventos` : 'Eventos'}</h2>
          <div className="segmented" role="group" aria-label="Vista">
            <button type="button" className={view === 'timeline' ? 'on' : undefined} onClick={() => setView('timeline')}>
              Línea temporal
            </button>
            <button type="button" className={view === 'table' ? 'on' : undefined} onClick={() => setView('table')}>
              Tabla
            </button>
          </div>
        </div>
        {rows.loading && <Loading />}
        {!!rows.error && <ErrorBox error={rows.error} onRetry={rows.reload} />}
        {rows.data &&
          (view === 'timeline' ? (
            <ActivityTimeline rows={rows.data.content} />
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Fecha y hora</th>
                    <th>Evento</th>
                    <th>Tipo</th>
                    <th>Producto</th>
                    <th>Lote</th>
                    <th>Actor</th>
                    <th>Ubicación</th>
                    <th className="num">Cantidad</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.data.content.map((r) => (
                    <tr key={`${r.entityType}-${r.entityId}-${r.type}-${r.occurredAt}`}>
                      <td className="nowrap">
                        {longDate(r.occurredAt)} {timeOnly(r.occurredAt)}
                      </td>
                      <td>{r.title}</td>
                      <td>{CATEGORY_LABEL[r.category]}</td>
                      <td>{r.productType ? productLabel(r.productType) : '—'}</td>
                      <td className="mono">{r.lotId ? <Link to={`/trazabilidad/lotes/${r.lotId}`}>{r.lotCode}</Link> : (r.lotCode ?? '—')}</td>
                      <td>{r.participantId ? <Link to={`/actores/${r.participantId}`}>{r.participantName}</Link> : '—'}</td>
                      <td>{r.locationDescription ?? '—'}</td>
                      <td className="num">{r.quantity !== null ? formatQuantity(r.quantity, r.unit) : '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {rows.data.content.length === 0 && <Empty>No hay eventos registrados con estos filtros.</Empty>}
            </div>
          ))}
        {rows.data && <Pager page={rows.data.page} totalPages={rows.data.totalPages} totalElements={rows.data.totalElements} onPage={setPage} />}
      </section>
    </section>
  );
}
