import { useState } from 'react';
import type { ReportSummary } from '../api/types';
import { ChartCard, ColumnChart, RankedBars, StatTile } from '../components/charts';
import { ErrorBox, Loading, useApi, useAsync } from '../components/common';
import { formatDateTime, formatQuantity, SOURCE_LABEL, TRANSPORT_STATUS_LABEL, unitLabel } from '../lib/format';

const RECEPTION_LABEL: Record<string, string> = {
  ACCEPTED: 'Aceptada',
  ACCEPTED_WITH_OBSERVATIONS: 'Aceptada con observaciones',
  PARTIAL: 'Parcial',
  REJECTED: 'Rechazada',
};
const NEGOTIATION_LABEL: Record<string, string> = {
  PENDING: 'Esperando respuesta',
  COUNTEROFFERED: 'Con contraoferta',
  ACCEPTED: 'Aceptada',
  REJECTED: 'Rechazada',
  CANCELLED: 'Cancelada',
  EXPIRED: 'Vencida',
};
const MARKET_LABEL: Record<string, string> = { PRODUCT: 'Productos', TRANSPORT: 'Transporte' };

/** Etiqueta de mes 2026-11 → "nov 2026". */
export function monthLabel(m: string): string {
  const [y, mm] = m.split('-').map(Number);
  return new Date(Date.UTC(y, mm - 1, 15)).toLocaleDateString('es-PE', { month: 'short', year: 'numeric', timeZone: 'UTC' });
}

/** Fecha calendario de Lima → instante ISO del inicio de ese día en Lima (UTC-5). */
export function limaDayStart(date: string): string {
  return `${date}T00:00:00-05:00`;
}

function addDays(date: string, days: number): string {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

function todayLima(): string {
  return new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10);
}

function entries(map: Record<string, number>, labels: Record<string, string>) {
  return Object.entries(map).map(([k, v]) => ({ label: labels[k] ?? k, value: v }));
}

/**
 * Reportes agregados del servidor (GET /api/v1/reports/summary, ADR-043). Solo lectura: el regulador no tiene
 * acciones; el administrador ve el mismo panel. No hay datos de participantes ni precios.
 */
export function ReportsPage({ audience }: { audience: 'regulator' | 'admin' }) {
  const api = useApi();
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [applied, setApplied] = useState<{ from?: string; to?: string }>({});
  const invalid = from && to && from > to;
  const report = useAsync(() => api.reportSummary(applied), [api, applied.from, applied.to]);

  const apply = (f: string, t: string) => {
    setFrom(f);
    setTo(t);
    setApplied({ from: f ? limaDayStart(f) : undefined, to: t ? limaDayStart(addDays(t, 1)) : undefined });
  };

  return (
    <section>
      <h1>{audience === 'regulator' ? 'Reportes agregados' : 'Panel de la plataforma'}</h1>
      {audience === 'regulator' && (
        <p className="notice">
          Vista de regulador: <strong>solo lectura</strong>. Totales calculados en el servidor; no permite aprobar, bloquear ni modificar
          operaciones y no contiene datos de participantes, precios ni ubicaciones.
        </p>
      )}

      <form
        className="filters"
        onSubmit={(e) => {
          e.preventDefault();
          if (!invalid) apply(from, to);
        }}
      >
        <label>
          Desde <input type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} />
        </label>
        <label>
          Hasta <input type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} />
        </label>
        <button type="submit" disabled={!!invalid}>
          Aplicar
        </button>
        <span className="presets">
          <button type="button" onClick={() => apply('', '')}>
            Todo
          </button>
          <button type="button" onClick={() => apply(addDays(todayLima(), -29), todayLima())}>
            Últimos 30 días
          </button>
          <button type="button" onClick={() => apply(`${todayLima().slice(0, 4)}-01-01`, todayLima())}>
            Este año
          </button>
        </span>
        {invalid && <span className="error-inline">La fecha inicial es posterior a la final</span>}
      </form>

      {report.loading && <Loading label="Calculando reportes…" />}
      {!!report.error && <ErrorBox error={report.error} onRetry={report.reload} />}
      {report.data && <ReportView r={report.data} />}
    </section>
  );
}

function ReportView({ r }: { r: ReportSummary }) {
  const months = r.monthly.map((m) => monthLabel(m.month));
  const completed = r.transport.operationsByStatus.COMPLETED ?? 0;
  const totalOps = Object.values(r.transport.operationsByStatus).reduce((a, b) => a + b, 0);
  const deliveries = Object.values(r.transport.deliveriesByReceptionStatus).reduce((a, b) => a + b, 0);
  const fullyAccepted = (r.transport.deliveriesByReceptionStatus.ACCEPTED ?? 0) + (r.transport.deliveriesByReceptionStatus.ACCEPTED_WITH_OBSERVATIONS ?? 0);
  const agreements = Object.values(r.marketplace.commercialAgreementsByStatus).reduce((a, b) => a + b, 0);

  return (
    <>
      <p className="muted small">
        Periodo: {r.from ? formatDateTime(r.from) : 'desde el inicio'} – {r.to ? formatDateTime(r.to) : 'hasta hoy'} · generado{' '}
        {formatDateTime(r.generatedAt)}
      </p>
      <div className="stats">
        <StatTile value={String(r.lots.originalLots)} label="Lotes originales" note={`${r.lots.subLots} sublotes por división`} />
        <StatTile value={String(agreements)} label="Acuerdos comerciales" note={`${r.marketplace.commercialAgreementsByStatus.ACTIVE ?? 0} vigentes`} />
        <StatTile value={String(totalOps)} label="Operaciones de transporte" note={`${completed} completadas`} />
        <StatTile
          value={deliveries ? `${Math.round((fullyAccepted / deliveries) * 100)} %` : '—'}
          label="Entregas recibidas completas"
          note={`${fullyAccepted} de ${deliveries} entregas`}
        />
        <StatTile
          value={String(r.transport.tracking.points)}
          label="Puntos GPS registrados"
          note={r.transport.tracking.averageAccuracyMeters !== null ? `precisión media ±${r.transport.tracking.averageAccuracyMeters} m` : undefined}
        />
      </div>

      <div className="grid-2">
        <ChartCard
          title="Lotes originales registrados por mes"
          subtitle="Hora de Lima. Los sublotes no se cuentan: forman parte de su lote original."
          table={{ headers: ['Mes', 'Lotes originales'], rows: r.monthly.map((m) => [monthLabel(m.month), m.originalLots]) }}
        >
          <ColumnChart categories={months} series={[{ name: 'Lotes originales', values: r.monthly.map((m) => m.originalLots) }]} />
        </ChartCard>
        <ChartCard
          title="Transportes iniciados y completados por mes"
          table={{
            headers: ['Mes', 'Iniciados', 'Completados'],
            rows: r.monthly.map((m) => [monthLabel(m.month), m.transportsStarted, m.transportsCompleted]),
          }}
        >
          <ColumnChart
            categories={months}
            series={[
              { name: 'Iniciados', values: r.monthly.map((m) => m.transportsStarted) },
              { name: 'Completados', values: r.monthly.map((m) => m.transportsCompleted) },
            ]}
          />
        </ChartCard>
      </div>

      <div className="grid-2">
        <ChartCard
          title="Operaciones de transporte por estado"
          table={{ headers: ['Estado', 'Operaciones'], rows: entries(r.transport.operationsByStatus, TRANSPORT_STATUS_LABEL).map((d) => [d.label, d.value]) }}
        >
          <RankedBars data={entries(r.transport.operationsByStatus, TRANSPORT_STATUS_LABEL)} unitLabel="operaciones" />
        </ChartCard>
        <ChartCard
          title="Entregas por estado de recepción"
          table={{ headers: ['Estado', 'Entregas'], rows: entries(r.transport.deliveriesByReceptionStatus, RECEPTION_LABEL).map((d) => [d.label, d.value]) }}
        >
          <RankedBars data={entries(r.transport.deliveriesByReceptionStatus, RECEPTION_LABEL)} unitLabel="entregas" />
        </ChartCard>
      </div>

      <div className="grid-2">
        <ChartCard
          title="Lotes originales por producto"
          subtitle="Cantidades por unidad, sin convertir entre unidades."
          table={{
            headers: ['Producto', 'Unidad', 'Lotes originales', 'Sublotes', 'Cantidad registrada'],
            rows: r.lots.byProduct.map((p) => [p.productType, unitLabel(p.unit), p.originalLots, p.subLots, p.registeredQuantity]),
          }}
        >
          <RankedBars
            data={r.lots.byProduct.map((p) => ({ label: `${p.productType} (${unitLabel(p.unit)})`, value: p.originalLots }))}
            unitLabel="lotes originales"
          />
        </ChartCard>
        <ChartCard
          title="Negociaciones por estado"
          table={{
            headers: ['Mercado', 'Estado', 'Negociaciones'],
            rows: r.marketplace.negotiations.map((n) => [MARKET_LABEL[n.group] ?? n.group, NEGOTIATION_LABEL[n.status] ?? n.status, n.count]),
          }}
        >
          <RankedBars
            data={r.marketplace.negotiations.map((n) => ({
              label: `${MARKET_LABEL[n.group] ?? n.group}: ${NEGOTIATION_LABEL[n.status] ?? n.status}`,
              value: n.count,
            }))}
            unitLabel="negociaciones"
          />
        </ChartCard>
      </div>

      <div className="grid-2">
        <section className="card">
          <h2>Cantidades entregadas</h2>
          {r.transport.deliveredByUnit.length === 0 ? (
            <p className="muted">Sin entregas en el periodo.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Unidad</th>
                  <th>Transportado</th>
                  <th>Entregado</th>
                  <th>No recibido</th>
                </tr>
              </thead>
              <tbody>
                {r.transport.deliveredByUnit.map((d) => (
                  <tr key={d.unit}>
                    <td>{unitLabel(d.unit)}</td>
                    <td className="num">{formatQuantity(d.transported, d.unit)}</td>
                    <td className="num">{formatQuantity(d.delivered, d.unit)}</td>
                    <td className="num">{formatQuantity(d.notReceived, d.unit)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <h2 style={{ marginTop: '1rem' }}>Cantidad acordada (acuerdos vigentes)</h2>
          {r.marketplace.agreedQuantityByUnit.length === 0 ? (
            <p className="muted">Sin acuerdos en el periodo.</p>
          ) : (
            <ul>
              {r.marketplace.agreedQuantityByUnit.map((q) => (
                <li key={q.unit}>{formatQuantity(q.quantity, q.unit)}</li>
              ))}
            </ul>
          )}
        </section>
        <ChartCard
          title="Observaciones ambientales por fuente"
          subtitle="Ninguna representa la temperatura interna del producto; las estimaciones meteorológicas no son mediciones."
          table={{ headers: ['Fuente', 'Observaciones'], rows: entries(r.transport.observationsBySource, SOURCE_LABEL).map((d) => [d.label, d.value]) }}
        >
          <RankedBars data={entries(r.transport.observationsBySource, SOURCE_LABEL)} unitLabel="observaciones" />
        </ChartCard>
      </div>
    </>
  );
}
