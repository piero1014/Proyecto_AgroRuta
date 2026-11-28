import { useState } from 'react';
import type { Dashboard } from '../api/oversight';
import { useAuth } from '../auth';
import { ChartCard, LineChart, RankedBars, SegmentedBar } from '../components/charts';
import { ErrorBox, Loading, useApi, useAsync } from '../components/common';
import { DateRange, Kpi, LiveIndicator, PageHeader, ProductName } from '../components/ui';
import { NEGOTIATION_STATUS_LABEL, STAGE_LABEL, formatCount, productEmoji, productLabel } from '../lib/catalog';
import { bucketLabel, presetRange, type PresetKey } from '../lib/dates';
import { useLiveRefresh } from '../lib/live';
import { Link, useRouter } from '../router';
import { RecentActivity } from './ActivityPage';

type Range = { from: string; to: string; preset?: PresetKey | 'all' };

/**
 * Panel principal (prompt §4–§7, §34, §38). Métricas calculadas en el servidor (GET /oversight/dashboard);
 * el filtro de producto y el periodo actualizan todos los indicadores y gráficos. Se recarga solo al recibir
 * avisos del WebSocket de supervisión.
 */
export function DashboardPage() {
  const api = useApi();
  const { session } = useAuth();
  const regulator = session?.user.role === 'REGULATOR';
  const [range, setRange] = useState<Range>({ ...presetRange('30d'), preset: '30d' });
  const [product, setProduct] = useState('');
  const types = useAsync(() => api.productTypes(), [api]);
  const valid = !range.from || !range.to || range.from <= range.to;
  const data = useAsync(
    () => (valid ? api.dashboard({ from: range.from || undefined, to: range.to || undefined, productType: product || undefined }) : Promise.reject(new Error('Periodo no válido'))),
    [api, range.from, range.to, product],
  );
  const [tick, setTick] = useState(0);
  const live = useLiveRefresh(() => {
    data.reload();
    setTick((t) => t + 1);
  });

  return (
    <section>
      <PageHeader
        title={regulator ? 'Panel de fiscalización' : 'Panel de administración'}
        subtitle={regulator ? 'Lotes, movimientos y trazabilidad de los productos registrados en AgroRuta.' : 'Estado general de participantes, mercado, negociaciones, transporte y trazabilidad.'}
        actions={<LiveIndicator state={live} />}
      />
      {regulator && <LotQuickSearch />}
      <div className="filter-bar">
        <DateRange value={range} onChange={setRange} />
        <label className="inline-field">
          Producto{' '}
          <select value={product} onChange={(e) => setProduct(e.target.value)}>
            <option value="">Todos</option>
            {(types.data ?? []).map((t) => (
              <option key={t} value={t}>
                {productEmoji(t)} {productLabel(t)}
              </option>
            ))}
          </select>
        </label>
      </div>
      {data.loading && !data.data && <Loading label="Calculando métricas…" />}
      {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
      {data.data && (regulator ? <RegulatorView d={data.data} tick={tick} /> : <AdminView d={data.data} tick={tick} />)}
    </section>
  );
}

function LotQuickSearch() {
  const { navigate } = useRouter();
  const [value, setValue] = useState('');
  return (
    <form
      className="hero-search card"
      role="search"
      onSubmit={(e) => {
        e.preventDefault();
        if (value.trim()) navigate(`/trazabilidad/lotes?q=${encodeURIComponent(value.trim())}`);
      }}
    >
      <label htmlFor="hero-q">
        <strong>🔎 Buscar lote</strong>
        <span className="muted small"> Código (p. ej. LOT-2026-000001), producto, productor o lugar de origen</span>
      </label>
      <div className="hero-row">
        <input id="hero-q" value={value} onChange={(e) => setValue(e.target.value)} placeholder="LOT-2026-000001" />
        <button type="submit" className="primary">
          Buscar
        </button>
      </div>
    </form>
  );
}

/** 0.0 h no significa "cero": el servidor redondea a décimas de hora. */
function hoursText(h: number): string {
  if (h < 0.1) return 'menos de 6 minutos';
  return h < 48 ? `${h.toLocaleString('es-PE')} h` : `${(h / 24).toLocaleString('es-PE', { maximumFractionDigits: 1 })} días`;
}

function periodNote(d: Dashboard) {
  return `en el periodo${d.productType ? ` · ${productLabel(d.productType)}` : ''}`;
}

function AdminView({ d, tick }: { d: Dashboard; tick: number }) {
  const cats = d.series.map((s) => bucketLabel(s.bucket));
  const negotiations = [
    { label: 'En curso', value: d.negotiations.open },
    { label: NEGOTIATION_STATUS_LABEL.ACCEPTED, value: d.negotiations.accepted },
    { label: NEGOTIATION_STATUS_LABEL.REJECTED, value: d.negotiations.rejected },
    { label: NEGOTIATION_STATUS_LABEL.CANCELLED, value: d.negotiations.cancelled },
    { label: NEGOTIATION_STATUS_LABEL.EXPIRED, value: d.negotiations.expired },
  ];
  return (
    <>
      <div className="kpis kpis-4">
        <Kpi icon="🌱" label="Productores" value={formatCount(d.participants.producers)} to="/actores/productores" />
        <Kpi icon="🚚" label="Transportistas" value={formatCount(d.participants.carriers)} to="/actores/transportistas" />
        <Kpi icon="🏪" label="Acopiadores" value={formatCount(d.participants.collectors)} to="/actores/acopiadores" />
        <Kpi
          icon="📦"
          label="Lotes registrados"
          value={formatCount(d.lots.originalLots)}
          note={`${formatCount(d.lots.subLots)} sublotes · ${formatCount(d.lots.registeredInPeriod)} ${periodNote(d)}`}
          to="/trazabilidad/lotes"
        />
      </div>
      <div className="kpis kpis-5">
        <Kpi label="Productos en mercado" value={formatCount(d.market.offersActive)} note={`${formatCount(d.market.offersPublishedInPeriod)} publicados ${periodNote(d)}`} to="/mercado/productos" />
        <Kpi label="Productos vendidos" value={formatCount(d.market.offersSold)} note="ofertas totalmente comprometidas" />
        <Kpi label="Necesidades activas" value={formatCount(d.market.needsActive)} note={`${formatCount(d.market.needsFulfilled)} atendidas`} to="/mercado/necesidades" />
        <Kpi label="Transportes activos" value={formatCount(d.transport.operationsActive)} note={`${formatCount(d.transport.inTransit)} en tránsito`} to="/operaciones/transportes" />
        <Kpi label="Negociaciones activas" value={formatCount(d.negotiations.open)} note={`${formatCount(d.negotiations.accepted)} completadas`} to="/operaciones/negociaciones" />
      </div>
      {d.market.offersStale > 0 && (
        <p className="warning">
          ⚠ {formatCount(d.market.offersStale)} oferta(s) activa(s) llevan más de 30 días sin comercializarse.{' '}
          <Link to="/mercado/productos?age=GT_30">Ver productos antiguos</Link>
        </p>
      )}

      <div className="grid-2">
        <ChartCard
          title="Publicaciones por día"
          subtitle={`Ofertas y necesidades creadas (hora de Lima)${d.productType ? ` · ${productLabel(d.productType)}` : ''}.`}
          table={{ headers: ['Periodo', 'Ofertas', 'Necesidades'], rows: d.series.map((s) => [bucketLabel(s.bucket), s.offersPublished, s.needsPublished]) }}
        >
          <LineChart categories={cats} series={[{ name: 'Ofertas', values: d.series.map((s) => s.offersPublished) }, { name: 'Necesidades', values: d.series.map((s) => s.needsPublished) }]} />
        </ChartCard>
        <ChartCard
          title="Acuerdos y transportes completados"
          table={{ headers: ['Periodo', 'Acuerdos comerciales', 'Transportes completados'], rows: d.series.map((s) => [bucketLabel(s.bucket), s.agreements, s.transportsCompleted]) }}
        >
          <LineChart categories={cats} series={[{ name: 'Acuerdos', values: d.series.map((s) => s.agreements) }, { name: 'Transportes', values: d.series.map((s) => s.transportsCompleted) }]} />
        </ChartCard>
      </div>

      <div className="grid-2">
        <ChartCard
          title="Lotes originales por estado"
          subtitle="Estado derivado de los transportes registrados de cada lote y sus fracciones."
          table={{ headers: ['Estado', 'Lotes'], rows: Object.entries(d.lots.originalsByStage).map(([k, v]) => [STAGE_LABEL[k] ?? k, v]) }}
        >
          <SegmentedBar data={Object.entries(d.lots.originalsByStage).map(([k, v]) => ({ label: STAGE_LABEL[k] ?? k, value: v }))} unitLabel="lotes" />
        </ChartCard>
        <ChartCard
          title="Negociaciones por estado"
          subtitle={
            d.negotiations.averageHoursToAgreement !== null
              ? `Tiempo promedio hasta el acuerdo: ${hoursText(d.negotiations.averageHoursToAgreement)} (${d.negotiations.acceptedSample} negociaciones aceptadas).`
              : 'Sin negociaciones aceptadas para calcular el tiempo promedio.'
          }
          table={{ headers: ['Estado', 'Negociaciones'], rows: negotiations.map((n) => [n.label, n.value]) }}
        >
          <RankedBars data={negotiations} unitLabel="negociaciones" emptyText="Sin negociaciones." />
        </ChartCard>
      </div>

      <div className="grid-2">
        <ChartCard
          title="Mercado por producto"
          subtitle="Ofertas activas por tipo de producto."
          table={{
            headers: ['Producto', 'Ofertas activas', 'Necesidades activas', 'Lotes originales', 'Acuerdos en el periodo'],
            rows: d.byProduct.map((p) => [productLabel(p.productType), p.activeOffers, p.activeNeeds, p.originalLots, p.agreementsInPeriod]),
          }}
        >
          <RankedBars data={d.byProduct.map((p) => ({ label: `${productEmoji(p.productType)} ${productLabel(p.productType)}`, value: p.activeOffers }))} unitLabel="ofertas activas" emptyText="Sin ofertas activas." />
        </ChartCard>
        <section className="card">
          <div className="card-head">
            <h2>Actividad reciente</h2>
            <Link to="/mercado/historial">Ver historial</Link>
          </div>
          <RecentActivity key={tick} productType={d.productType} size={8} />
        </section>
      </div>
      <section className="card">
        <h2>Transporte</h2>
        <div className="mini-stats">
          <span>
            <strong>{formatCount(d.transport.requestsActive)}</strong> solicitudes activas
          </span>
          <span>
            <strong>{formatCount(d.transport.requestsInPeriod)}</strong> solicitadas {periodNote(d)}
          </span>
          <span>
            <strong>{formatCount(d.transport.completed)}</strong> completados
          </span>
          <span>
            <strong>{formatCount(d.transport.cancelled)}</strong> cancelados
          </span>
          <span>
            <strong>{formatCount(d.participants.active)}</strong> participantes activos · {formatCount(d.participants.registeredLast30Days)} registrados en 30 días
          </span>
        </div>
      </section>
    </>
  );
}

function RegulatorView({ d, tick }: { d: Dashboard; tick: number }) {
  const cats = d.series.map((s) => bucketLabel(s.bucket));
  const stage = d.lots.originalsByStage;
  return (
    <>
      <div className="kpis kpis-4">
        <Kpi icon="📦" label="Lotes registrados" value={formatCount(d.lots.originalLots)} note={`${formatCount(d.lots.registeredInPeriod)} ${periodNote(d)}`} to="/trazabilidad/lotes" />
        <Kpi icon="🚚" label="Lotes en transporte" value={formatCount(stage.IN_TRANSPORT ?? 0)} note={`${formatCount(stage.SCHEDULED ?? 0)} por despachar`} to="/trazabilidad/lotes?stage=IN_TRANSPORT" />
        <Kpi icon="🏁" label="Lotes entregados" value={formatCount(stage.DELIVERED ?? 0)} to="/trazabilidad/lotes?stage=DELIVERED" />
        <Kpi icon="🧺" label="Productos registrados" value={formatCount(d.byProduct.length)} note="tipos de producto con lotes o publicaciones" />
      </div>
      <div className="grid-2">
        <ChartCard
          title="Movimientos por día"
          subtitle="Eventos de trazabilidad registrados en los lotes (registro, salida, traslado, entrega…)."
          table={{ headers: ['Periodo', 'Eventos de lote', 'Lotes registrados'], rows: d.series.map((s) => [bucketLabel(s.bucket), s.lotEvents, s.lotsRegistered]) }}
        >
          <LineChart categories={cats} area series={[{ name: 'Eventos de lote', values: d.series.map((s) => s.lotEvents) }, { name: 'Lotes registrados', values: d.series.map((s) => s.lotsRegistered) }]} />
        </ChartCard>
        <ChartCard
          title="Lotes por estado"
          table={{ headers: ['Estado', 'Lotes'], rows: Object.entries(stage).map(([k, v]) => [STAGE_LABEL[k] ?? k, v]) }}
        >
          <SegmentedBar data={Object.entries(stage).map(([k, v]) => ({ label: STAGE_LABEL[k] ?? k, value: v }))} unitLabel="lotes" />
          <h3 className="sub">Lotes por producto</h3>
          <ul className="product-list">
            {d.byProduct
              .filter((p) => p.originalLots > 0)
              .map((p) => (
                <li key={p.productType}>
                  <ProductName code={p.productType} /> <strong>{p.originalLots}</strong>
                </li>
              ))}
          </ul>
        </ChartCard>
      </div>
      <section className="card">
        <div className="card-head">
          <h2>Movimientos recientes</h2>
          <Link to="/trazabilidad/historial">Ver historial completo</Link>
        </div>
        <RecentActivity key={tick} productType={d.productType} size={10} category="LOT,TRANSPORT" />
      </section>
    </>
  );
}
