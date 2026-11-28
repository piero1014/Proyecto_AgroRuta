import { useMemo, useState } from 'react';
import { ApiError } from '../api/client';
import { extractPublicToken } from '../api/endpoints';
import type { PublicTraceability } from '../api/types';
import { ErrorBox, Loading, useApi, useAsync } from '../components/common';
import { GeoMap, type MapLine, type MapMarker } from '../components/GeoMap';
import { productEmoji, productLabel } from '../lib/catalog';
import { longDate, shortDateTime, timeOnly } from '../lib/dates';
import { eventLabel, formatDate, formatDateTime, formatQuantity } from '../lib/format';

const CONDITION_TONE: Record<string, string> = { RECENT: 'active', NORMAL: 'info', PROLONGED: 'warn', EXTENDED: 'danger', INSUFFICIENT_DATA: 'muted' };
const STATUS_TONE: Record<string, string> = { REGISTERED: 'muted', SCHEDULED: 'warn', IN_TRANSPORT: 'active', DELIVERED: 'completed' };
const CONFIDENCE_LABEL: Record<string, string> = { MEDIUM: 'media', LOW: 'baja' };

function days(n: number): string {
  return n === 1 ? '1 día' : `${n} días`;
}

function duration(min: number | null): string | null {
  if (min === null) return null;
  if (min < 1) return 'menos de 1 min';
  return min < 120 ? `${min} min` : `${Math.round(min / 6) / 10} h`;
}

function envLabel(e: NonNullable<PublicTraceability['environment']>[number]) {
  const what = e.variable === 'AIR_TEMPERATURE' ? 'Temperatura' : 'Humedad relativa';
  const unit = e.unit === 'CELSIUS' ? ' °C' : ' %';
  const range = e.min === e.max ? `${e.min}${unit}` : `${e.min}–${e.max}${unit}`;
  return { what, range, avg: `${e.average}${unit}` };
}

/** Recorrido público: solo puntos GPS registrados, ya reducidos por el servidor (~1 km). */
function PublicRouteMap({ route }: { route: NonNullable<PublicTraceability['route']> }) {
  const { markers, lines } = useMemo(() => {
    const markers: MapMarker[] = [];
    const lines: MapLine[] = [];
    route.legs.forEach((leg, i) => {
      const pts = leg.points;
      if (pts.length > 1) lines.push({ id: `leg-${i}`, points: pts.map((p) => [p.latitude, p.longitude]), title: `${leg.originDescription} → ${leg.destinationDescription}` });
      if (pts.length > 0) {
        const first = pts[0];
        const last = pts[pts.length - 1];
        markers.push({ id: `s-${i}`, lat: first.latitude, lng: first.longitude, title: 'Inicio del recorrido registrado', detail: `${leg.originDescription} · ${shortDateTime(first.capturedAt)}`, icon: '🚚', tone: 'transport' });
        if (pts.length > 1)
          markers.push({ id: `e-${i}`, lat: last.latitude, lng: last.longitude, title: 'Último punto registrado', detail: `Hacia ${leg.destinationDescription} · ${shortDateTime(last.capturedAt)}`, icon: '🏁', tone: 'destination' });
      }
    });
    return { markers, lines };
  }, [route]);
  if (markers.length === 0) return <p className="muted small">El transporte no registró posiciones GPS: el recorrido se describe solo con los eventos.</p>;
  return (
    <>
      <GeoMap markers={markers} lines={lines} height={280} />
      <p className="muted small">{route.precisionNote}</p>
    </>
  );
}

/**
 * Ficha pública del lote: destino del QR (`/traceability/{token}`, y `/lote/{token}` por compatibilidad). Sin
 * autenticación. Muestra solo PublicTraceability (§3, ADR-050): producto, lote, origen, tiempos, condición
 * estimada, historia, recorrido reducido y resumen ambiental. No hay precios, contactos ni actores privados.
 */
export function PublicLotPage({ token }: { token: string }) {
  const api = useApi();
  const valid = extractPublicToken(token) !== null;
  const data = useAsync(() => (valid ? api.publicTraceability(token) : Promise.resolve(null)), [api, token, valid]);
  const [showMethod, setShowMethod] = useState(false);
  const d = data.data;
  const notFound = data.error instanceof ApiError && data.error.code === 'PUBLIC_TRACEABILITY_NOT_FOUND';

  return (
    <main className="public">
      <header className="public-header">
        <img src="/agroruta_logo.png" alt="" width={30} height={37} />
        <span>
          <strong>AgroRuta</strong> · Trazabilidad del producto
        </span>
      </header>
      {!valid && (
        <div className="error" role="alert">
          El código QR no es válido.
        </div>
      )}
      {valid && data.loading && <Loading label="Consultando la trazabilidad…" />}
      {valid && notFound && (
        <div className="error" role="alert">
          No existe información pública para este código. Puede que el QR no sea válido o haya sido revocado.
        </div>
      )}
      {valid && !!data.error && !notFound && <ErrorBox error={data.error} onRetry={data.reload} />}
      {d && (
        <>
          <section className="pub-hero">
            <span className="pub-emoji" aria-hidden="true">
              {productEmoji(d.product.type)}
            </span>
            <div>
              <h1>
                {productLabel(d.product.type)}
                {d.product.variety ? ` · ${d.product.variety}` : ''}
              </h1>
              <p className="lot-code">Lote {d.lotCode}</p>
              {d.status && <span className={`pill pill-${STATUS_TONE[d.status.code] ?? 'muted'}`}>{d.status.label}</span>}
            </div>
          </section>

          {d.conditionEstimate && (
            <section className={`card pub-condition tone-${CONDITION_TONE[d.conditionEstimate.level]}`}>
              <p className="pub-kicker">Condición estimada (indicador de frescura)</p>
              <p className="pub-level">
                <span className={`pill pill-${CONDITION_TONE[d.conditionEstimate.level]}`}>{d.conditionEstimate.label}</span>
                {d.conditionEstimate.confidence && <span className="muted small"> Confianza {CONFIDENCE_LABEL[d.conditionEstimate.confidence]}</span>}
              </p>
              <ul className="pub-factors">
                {d.conditionEstimate.factors.map((f) => (
                  <li key={f}>{f}</li>
                ))}
              </ul>
              <p className="small">{d.conditionEstimate.disclaimer}</p>
              <button type="button" className="link-button small" aria-expanded={showMethod} onClick={() => setShowMethod((v) => !v)}>
                {showMethod ? 'Ocultar cómo se calcula' : '¿Cómo se calcula?'}
              </button>
              {showMethod && <p className="muted small">{d.conditionEstimate.method}</p>}
            </section>
          )}

          <section className="pub-stats">
            {d.harvestDate && (
              <div>
                <span className="pub-stat-label">Cosecha</span>
                <strong>{formatDate(d.harvestDate)}</strong>
              </div>
            )}
            {!d.harvestDate && d.productionDate && (
              <div>
                <span className="pub-stat-label">Producción</span>
                <strong>{formatDate(d.productionDate)}</strong>
              </div>
            )}
            {d.timeSinceRegistration && (
              <div>
                <span className="pub-stat-label">Registrado hace</span>
                <strong>{days(d.timeSinceRegistration.days)}</strong>
              </div>
            )}
            <div>
              <span className="pub-stat-label">Tiempo en mercado</span>
              <strong>{d.marketAge ? days(d.marketAge.days) : 'No publicado'}</strong>
              {d.marketAge && <span className="muted small">{d.marketAge.onMarket ? 'sigue en venta' : 'ya no está en venta'}</span>}
            </div>
            <div>
              <span className="pub-stat-label">Cantidad del lote</span>
              <strong>{formatQuantity(d.quantity.value, d.quantity.unit)}</strong>
            </div>
          </section>
          {d.marketAge && <p className="muted small">El tiempo en mercado cuenta desde la primera publicación de venta; no es la edad del producto.</p>}

          <section className="card">
            <h2>Origen</h2>
            <dl>
              <dt>Productor</dt>
              <dd>{d.origin.publicProducerName}</dd>
              <dt>Lugar</dt>
              <dd>{d.origin.locationDescription}</dd>
              {d.genealogy?.isSubLot && (
                <>
                  <dt>Procedencia</dt>
                  <dd>
                    Parte del lote original {d.genealogy.originalLotCode}
                    {d.genealogy.lineage.length > 1 ? ` (${d.genealogy.lineage.join(' → ')})` : ''}
                  </dd>
                </>
              )}
              {d.registeredAt && (
                <>
                  <dt>Registro</dt>
                  <dd>{longDate(d.registeredAt)}</dd>
                </>
              )}
            </dl>
          </section>

          {d.route && (
            <section className="card">
              <h2>Recorrido</h2>
              {d.route.legs.length === 0 ? (
                <p className="muted">Sin transportes registrados para este lote.</p>
              ) : (
                <>
                  <ul className="pub-legs">
                    {d.route.legs.map((leg, i) => (
                      <li key={i}>
                        <strong>
                          {leg.originDescription} → {leg.destinationDescription}
                        </strong>
                        <span className="muted small">
                          {leg.statusLabel}
                          {leg.startedAt ? ` · salió ${shortDateTime(leg.startedAt)}` : ''}
                          {leg.deliveredAt ? ` · entregado ${shortDateTime(leg.deliveredAt)}` : ''}
                          {duration(leg.durationMinutes) ? ` · ${duration(leg.durationMinutes)} de viaje` : ''}
                        </span>
                      </li>
                    ))}
                  </ul>
                  <PublicRouteMap route={d.route} />
                </>
              )}
            </section>
          )}

          {d.environment && d.environment.length > 0 && (
            <section className="card">
              <h2>Condiciones registradas durante el transporte</h2>
              <ul className="pub-env">
                {d.environment.map((e) => {
                  const l = envLabel(e);
                  return (
                    <li key={`${e.variable}-${e.scope}-${e.sourceType}`}>
                      <strong>
                        {l.what}: {l.range}
                      </strong>{' '}
                      <span className="muted small">
                        (promedio {l.avg}, {e.count} {e.count === 1 ? 'registro' : 'registros'})
                      </span>
                      <div className="small">{e.interpretation}</div>
                    </li>
                  );
                })}
              </ul>
            </section>
          )}

          <section className="card">
            <h2>Historia</h2>
            {d.events.length === 0 ? (
              <p className="muted">Aún no hay eventos públicos.</p>
            ) : (
              <ol className="timeline">
                {d.events.map((e, i) => (
                  <li key={`${e.occurredAt}-${i}`}>
                    <div className="timeline-date">
                      {longDate(e.occurredAt)} {timeOnly(e.occurredAt)}
                    </div>
                    <div>
                      <strong>{e.title ?? eventLabel(e.type)}</strong>
                      {e.lotCode && e.lotCode !== d.lotCode ? <span className="muted"> · lote {e.lotCode}</span> : null}
                    </div>
                    <div>{e.description}</div>
                    {e.fromLocationDescription && e.toLocationDescription ? (
                      <div className="muted small">
                        {e.fromLocationDescription} → {e.toLocationDescription}
                      </div>
                    ) : (
                      e.locationDescription && <div className="muted small">📍 {e.locationDescription}</div>
                    )}
                  </li>
                ))}
              </ol>
            )}
          </section>
          <p className="muted small">
            Información pública autorizada por AgroRuta. Última actualización: {formatDateTime(d.lastUpdatedAt)}. Ningún dato de esta ficha
            certifica la inocuidad ni la aptitud para consumo del producto.
          </p>
        </>
      )}
    </main>
  );
}
