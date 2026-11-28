import { useMemo, useState } from 'react';
import type { LotTraceability, Place, TimelineEntry, TransportTrace } from '../api/oversight';
import { useAuth } from '../auth';
import { ErrorBox, Loading, useApi, useAsync } from '../components/common';
import { GeoMap, type MapLine, type MapMarker } from '../components/GeoMap';
import { Badge, ExportButton, PageHeader, ProductName } from '../components/ui';
import { CAPABILITY_LABEL, RECEPTION_LABEL, ROLE_LABEL, STAGE_LABEL, STAGE_TONE, TIMELINE_STAGE, formatMoney } from '../lib/catalog';
import { limaDay, longDate, shortDateTime, timeOnly } from '../lib/dates';
import { eventLabel, formatDate, formatQuantity, TRANSPORT_STATUS_LABEL } from '../lib/format';
import { Link } from '../router';

function placeText(p: Place | null | undefined): string | null {
  return p?.description ?? null;
}

function hasCoords(p: Place | null | undefined): p is Place & { latitude: number; longitude: number } {
  return !!p && typeof p.latitude === 'number' && typeof p.longitude === 'number';
}

/** Cadena origen → salida → transporte → seguimiento → destino → receptor (prompt §22–§23), solo con datos registrados. */
function RouteChain({ t }: { t: LotTraceability }) {
  const first = t.transports.find((x) => x.startedAt) ?? t.transports[0];
  const delivered = [...t.transports].reverse().find((x) => x.delivery);
  const dispatch = t.timeline.find((e) => e.eventType === 'DISPATCHED');
  const points = t.transports.reduce((a, x) => a + x.trackingPointCount, 0);
  const step = (icon: string, title: string, lines: (string | null | undefined)[], missing?: string) => (
    <li className={`chain-step${lines.some(Boolean) ? '' : ' chain-missing'}`}>
      <span className="chain-icon" aria-hidden="true">
        {icon}
      </span>
      <strong>{title}</strong>
      {lines.some(Boolean) ? lines.filter(Boolean).map((l, i) => <span key={i}>{l}</span>) : <span className="muted">{missing ?? 'Información no registrada'}</span>}
    </li>
  );
  return (
    <ol className="chain" aria-label="Recorrido del lote">
      {step('🌱', 'Origen', [t.origin.producerName, placeText(t.origin.location), t.origin.harvestDate ? `Cosecha ${formatDate(t.origin.harvestDate)}` : `Registro ${longDate(t.origin.registeredAt)}`])}
      {step('📤', 'Salida', [dispatch ? `${longDate(dispatch.occurredAt)} ${timeOnly(dispatch.occurredAt)}` : first?.startedAt ? shortDateTime(first.startedAt) : null, first?.origin], 'Sin salida registrada')}
      {step('🚚', 'Transportista', t.transports.length ? t.transports.map((x) => `${x.carrierName}${x.vehiclePlate ? ` · ${x.vehiclePlate}` : ''}`) : [], 'Sin transporte registrado')}
      {step('📍', 'Seguimiento', points ? [`${points} punto(s) GPS`] : [], 'Sin puntos GPS')}
      {step('🏁', 'Destino', [delivered ? delivered.destination : (t.transports[t.transports.length - 1]?.destination ?? null), delivered?.delivery ? `${longDate(delivered.delivery.deliveredAt)} ${timeOnly(delivered.delivery.deliveredAt)}` : null], 'Sin destino registrado')}
      {step('🏪', 'Recibió', delivered?.delivery ? [delivered.delivery.receiverName, `${CAPABILITY_LABEL[delivered.delivery.receiverCapability] ?? ''} · ${RECEPTION_LABEL[delivered.delivery.receptionStatus] ?? delivered.delivery.receptionStatus}`] : [], 'Sin entrega registrada')}
    </ol>
  );
}

function TraceMap({ t }: { t: LotTraceability }) {
  const { markers, lines } = useMemo(() => {
    const markers: MapMarker[] = [];
    const lines: MapLine[] = [];
    if (hasCoords(t.origin.location)) {
      markers.push({ id: 'origin', lat: t.origin.location.latitude, lng: t.origin.location.longitude, title: `Origen: ${t.origin.producerName}`, detail: t.origin.location.description ?? undefined, icon: '🌱', tone: 'origin' });
    }
    t.transports.forEach((x, i) => {
      const pts = x.trackingPoints.map((p) => [p.latitude, p.longitude] as [number, number]);
      if (pts.length > 1) lines.push({ id: `route-${x.id}`, points: pts, title: `Recorrido GPS ${i + 1}: ${x.carrierName}` });
      x.trackingPoints.forEach((p, k) =>
        markers.push({ id: `${x.id}-${k}`, lat: p.latitude, lng: p.longitude, title: `${x.carrierName} · ${shortDateTime(p.capturedAt)}`, detail: p.gpsAccuracyMeters !== null ? `Precisión ±${p.gpsAccuracyMeters} m` : 'Precisión no registrada', tone: 'point' }),
      );
      const last = x.trackingPoints[x.trackingPoints.length - 1];
      if (last && x.status !== 'COMPLETED' && x.status !== 'DELIVERED' && x.status !== 'ARRIVED') {
        markers.push({ id: `${x.id}-now`, lat: last.latitude, lng: last.longitude, title: `Última posición: ${x.carrierName}`, detail: shortDateTime(last.capturedAt), icon: '🚚', tone: 'transport' });
      }
    });
    for (const e of t.timeline) {
      for (const [p, kind] of [[e.location, 'location'], [e.to, 'to']] as const) {
        if (hasCoords(p) && !(hasCoords(t.origin.location) && p.latitude === t.origin.location.latitude && p.longitude === t.origin.location.longitude)) {
          const stage = TIMELINE_STAGE[e.stage] ?? TIMELINE_STAGE.OTHER;
          markers.push({ id: `${e.eventId}-${kind}`, lat: p.latitude, lng: p.longitude, title: `${eventLabel(e.eventType)} · ${shortDateTime(e.occurredAt)}`, detail: p.description ?? undefined, icon: e.stage === 'DELIVERY' || e.stage === 'RECEPTION' ? '🏪' : stage.icon, tone: e.stage === 'DELIVERY' || e.stage === 'RECEPTION' ? 'destination' : 'point' });
        }
      }
    }
    return { markers, lines };
  }, [t]);
  const anyCoords = markers.length > 0;
  return (
    <>
      <GeoMap markers={markers} lines={lines} height={380} emptyText="Sin datos de ubicación: este lote no tiene coordenadas registradas." />
      <p className="muted small">
        {anyCoords
          ? '🌱 origen registrado · línea: puntos GPS en orden de captura · 🚚 última posición de un transporte en curso · 🏪 lugar de entrega/recepción con coordenadas. No se interpolan posiciones.'
          : 'Solo se muestran coordenadas registradas; las ubicaciones descritas en texto aparecen en la línea temporal.'}
      </p>
    </>
  );
}

function TimelineView({ entries, currentCode }: { entries: TimelineEntry[]; currentCode: string }) {
  if (entries.length === 0) return <p className="muted">Sin eventos registrados.</p>;
  let lastDay = '';
  return (
    <ol className="trace-timeline">
      {entries.map((e) => {
        const day = limaDay(e.occurredAt);
        const showDay = day !== lastDay;
        lastDay = day;
        const st = TIMELINE_STAGE[e.stage] ?? TIMELINE_STAGE.OTHER;
        const where = placeText(e.location) ?? (e.from || e.to ? `${placeText(e.from) ?? '—'} → ${placeText(e.to) ?? '—'}` : null);
        return (
          <li key={e.eventId} className={`trace-step stage-${e.stage.toLowerCase()}`}>
            <span className="trace-dot" aria-hidden="true">
              {st.icon}
            </span>
            <div className="trace-body">
              <span className="trace-stage">{st.label}</span>
              <strong>{eventLabel(e.eventType)}</strong>
              <span className="trace-when">
                {showDay ? longDate(e.occurredAt) : ''} {timeOnly(e.occurredAt)}
                {e.lotCode !== currentCode && <span className="tag mono">{e.lotCode}</span>}
              </span>
              {e.description && <span>{e.description}</span>}
              {where && <span>📍 {where}</span>}
              {e.actorName && <span>👤 {e.actorName}</span>}
              {e.counterpartName && <span>{e.operationKind === 'TRANSPORT' ? '🚚 Transportista: ' : '🤝 Comprador: '}{e.counterpartName}</span>}
              {e.quantity !== null && <span>{formatQuantity(e.quantity, e.unit)}</span>}
            </div>
          </li>
        );
      })}
    </ol>
  );
}

function MovementTable({ entries }: { entries: TimelineEntry[] }) {
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th>Fecha</th>
            <th>Hora</th>
            <th>Ubicación</th>
            <th>Actor</th>
            <th>Evento</th>
            <th>Lote</th>
          </tr>
        </thead>
        <tbody>
          {entries.map((e) => (
            <tr key={e.eventId}>
              <td className="nowrap">{longDate(e.occurredAt)}</td>
              <td>{timeOnly(e.occurredAt)}</td>
              <td>{placeText(e.location) ?? (e.from || e.to ? `${placeText(e.from) ?? '—'} → ${placeText(e.to) ?? '—'}` : <span className="muted">Sin datos de ubicación</span>)}</td>
              <td>{e.actorName ?? e.counterpartName ?? <span className="muted">No registrado</span>}</td>
              <td>{eventLabel(e.eventType)}</td>
              <td className="mono small">{e.lotCode}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function TransportCard({ x, n }: { x: TransportTrace; n: number }) {
  return (
    <article className="transport-card">
      <h3>
        Transporte {n} <Badge tone={x.status === 'COMPLETED' ? 'completed' : x.status === 'CANCELLED' ? 'danger' : 'active'}>{TRANSPORT_STATUS_LABEL[x.status] ?? x.status}</Badge>
      </h3>
      <dl>
        <dt>Transportista</dt>
        <dd>
          <Link to={`/actores/${x.carrierParticipantId}`}>{x.carrierName}</Link>
        </dd>
        <dt>Contratante</dt>
        <dd>
          <Link to={`/actores/${x.shipperParticipantId}`}>{x.shipperName}</Link>
        </dd>
        <dt>Ruta</dt>
        <dd>
          {x.origin} → {x.destination}
        </dd>
        <dt>Vehículo</dt>
        <dd>{x.vehiclePlate ? `${x.vehiclePlate}${x.vehicleType ? ` · ${x.vehicleType}` : ''}` : <span className="muted">No registrado</span>}</dd>
        <dt>Carga</dt>
        <dd>{x.lots.map((l) => `${l.lotCode} (${formatQuantity(l.quantity, l.unit)})`).join(', ')}</dd>
        <dt>Salida</dt>
        <dd>{x.startedAt ? shortDateTime(x.startedAt) : <span className="muted">No registrada</span>}</dd>
        <dt>Llegada</dt>
        <dd>{x.arrivedAt ? shortDateTime(x.arrivedAt) : <span className="muted">No registrada</span>}</dd>
        <dt>GPS</dt>
        <dd>
          {x.trackingPointCount} punto(s){x.trackingTruncated ? ' (se muestran los primeros 2000)' : ''}
        </dd>
        <dt>Entrega</dt>
        <dd>
          {x.delivery ? (
            <>
              <Link to={`/actores/${x.delivery.receiverParticipantId}`}>{x.delivery.receiverName}</Link> · {RECEPTION_LABEL[x.delivery.receptionStatus] ?? x.delivery.receptionStatus} ·{' '}
              {shortDateTime(x.delivery.deliveredAt)}
              {x.delivery.deliveredQuantity !== null && ` · recibido ${formatQuantity(x.delivery.deliveredQuantity, x.delivery.unit)}`}
              {!!x.delivery.rejectedQuantity && ` · no recibido ${formatQuantity(x.delivery.rejectedQuantity, x.delivery.unit)}`}
              {x.lots.length > 1 && <span className="muted small"> (totales de toda la carga, {x.lots.length} lotes)</span>}
              {x.delivery.observations && <div className="muted small">{x.delivery.observations}</div>}
            </>
          ) : (
            <span className="muted">Sin entrega registrada</span>
          )}
        </dd>
      </dl>
    </article>
  );
}

/**
 * Trazabilidad de lote (prompt §18–§24, §47): origen, línea temporal, mapa, movimientos, transportistas,
 * acuerdos, destino y genealogía. Todo proviene de registros del backend; lo que falta se indica.
 */
export function LotTracePage({ id }: { id: string }) {
  const api = useApi();
  const { session } = useAuth();
  const admin = session?.user.role === 'ADMIN';
  const data = useAsync(() => api.traceability(id), [api, id]);
  const [view, setView] = useState<'timeline' | 'table'>('timeline');
  if (data.loading) return <Loading label="Reconstruyendo la trazabilidad…" />;
  if (data.error || !data.data) return <ErrorBox error={data.error} onRetry={data.reload} />;
  const t = data.data;
  const lot = t.lot;
  return (
    <section>
      <PageHeader
        title={`Trazabilidad del lote ${lot.code}`}
        subtitle={
          <>
            <ProductName code={lot.productType} /> {lot.variety ? `· ${lot.variety} ` : ''}· {formatQuantity(lot.quantity, lot.unit)} ·{' '}
            <Badge tone={STAGE_TONE[lot.stage]}>{STAGE_LABEL[lot.stage]}</Badge>
            {!lot.original && <span className="tag">Sublote de {lot.rootLotCode}</span>}
          </>
        }
        actions={
          <>
            <ExportButton lotId={lot.id} label="Exportar historial CSV" />
            {admin && <Link to={`/admin/lotes/${lot.id}`}>Ficha técnica y QR</Link>}
            {t.publicTraceabilityUrl && (
              <a href={t.publicTraceabilityUrl} target="_blank" rel="noreferrer">
                Ficha pública (QR) ↗
              </a>
            )}
          </>
        }
      />
      <p className="notice small">
        Información registrada para investigación y fiscalización. La trazabilidad identifica origen, actores y recorrido; por sí sola no establece la causa de un
        problema sanitario.
      </p>

      <div className="grid-2">
        <section className="card">
          <h2>Identificación del origen</h2>
          <dl>
            <dt>Lote</dt>
            <dd className="mono">{lot.code}</dd>
            <dt>Producto</dt>
            <dd>
              <ProductName code={lot.productType} /> {lot.variety ?? ''}
            </dd>
            <dt>Productor</dt>
            <dd>{t.origin.producerName}</dd>
            <dt>Registrado por</dt>
            <dd>
              {t.origin.registrantParticipantId ? (
                <Link to={`/actores/${t.origin.registrantParticipantId}`}>
                  {t.origin.registrantName} {t.origin.registrantRole ? `(${ROLE_LABEL[t.origin.registrantRole] ?? t.origin.registrantRole})` : ''}
                </Link>
              ) : (
                <span className="muted">Información no registrada</span>
              )}
            </dd>
            <dt>Ubicación de origen</dt>
            <dd>
              {t.origin.location.description}
              {!hasCoords(t.origin.location) && <div className="muted small">Sin coordenadas</div>}
            </dd>
            <dt>Producción</dt>
            <dd>{t.origin.productionDate ? formatDate(t.origin.productionDate) : <span className="muted">No registrada</span>}</dd>
            <dt>Cosecha</dt>
            <dd>{t.origin.harvestDate ? formatDate(t.origin.harvestDate) : <span className="muted">No registrada</span>}</dd>
            <dt>Registro</dt>
            <dd>{shortDateTime(t.origin.registeredAt)}</dd>
            <dt>Disponible</dt>
            <dd>{formatQuantity(lot.availableQuantity, lot.unit)}</dd>
          </dl>
        </section>
        <section className="card">
          <h2>Recorrido</h2>
          <RouteChain t={t} />
          {t.missingData.length > 0 && (
            <ul className="missing">
              {t.missingData.map((m) => (
                <li key={m}>ℹ {m}</li>
              ))}
            </ul>
          )}
        </section>
      </div>

      <section className="card">
        <h2>Mapa de trazabilidad</h2>
        <TraceMap t={t} />
      </section>

      <section className="card">
        <div className="card-head">
          <h2>Historial del lote</h2>
          <div className="segmented" role="group" aria-label="Vista del historial">
            <button type="button" className={view === 'timeline' ? 'on' : undefined} onClick={() => setView('timeline')}>
              Línea temporal
            </button>
            <button type="button" className={view === 'table' ? 'on' : undefined} onClick={() => setView('table')}>
              Movimientos
            </button>
          </div>
        </div>
        <p className="muted small">Incluye la historia del lote padre hasta la división (si es sublote) y los eventos de todas sus fracciones.</p>
        {view === 'timeline' ? <TimelineView entries={t.timeline} currentCode={lot.code} /> : <MovementTable entries={t.timeline} />}
      </section>

      <section className="card">
        <h2>Transportes ({t.transports.length})</h2>
        {t.transports.length === 0 ? <p className="muted">Sin operaciones de transporte registradas.</p> : <div className="transport-grid">{t.transports.map((x, i) => <TransportCard key={x.id} x={x} n={i + 1} />)}</div>}
      </section>

      <div className="grid-2">
        <section className="card">
          <h2>Acuerdos comerciales ({t.agreements.length})</h2>
          {t.agreements.length === 0 ? (
            <p className="muted">Sin acuerdos registrados para este lote.</p>
          ) : (
            <ul className="plain-list">
              {t.agreements.map((a) => (
                <li key={a.id}>
                  <strong>{longDate(a.acceptedAt)}</strong> · <Link to={`/actores/${a.sellerParticipantId}`}>{a.sellerName}</Link> ({CAPABILITY_LABEL[a.sellerCapability] ?? a.sellerCapability}) →{' '}
                  <Link to={`/actores/${a.buyerParticipantId}`}>{a.buyerName}</Link> ({CAPABILITY_LABEL[a.buyerCapability] ?? a.buyerCapability}) ·{' '}
                  {a.lots.map((l) => `${l.lotCode}: ${formatQuantity(l.quantity, l.unit)}`).join(', ')} · {a.status === 'ACTIVE' ? 'Vigente' : a.status === 'CANCELLED' ? 'Cancelado' : a.status}
                  {admin && a.totalAmount !== null && <span className="muted"> · {formatMoney(a.totalAmount, a.currency)}</span>}
                </li>
              ))}
            </ul>
          )}
          <p className="muted small">La propiedad comercial (acuerdos) es distinta de la custodia física (transportes).</p>
        </section>
        <section className="card">
          <h2>Genealogía</h2>
          {t.lineage.length === 0 && t.descendants.length === 0 && <p className="muted">Lote original sin divisiones.</p>}
          {t.lineage.length > 0 && (
            <p>
              Proviene de:{' '}
              {t.lineage.map((l) => (
                <Link key={l.id} to={`/trazabilidad/lotes/${l.id}`} className="mono tag">
                  {l.code}
                </Link>
              ))}
            </p>
          )}
          {t.descendants.length > 0 && (
            <>
              <p>Fracciones (sublotes):</p>
              <ul className="plain-list">
                {t.descendants.map((d) => (
                  <li key={d.id} style={{ paddingLeft: `${(d.depth - (t.lineage.length + 1)) * 16}px` }}>
                    <Link to={`/trazabilidad/lotes/${d.id}`} className="mono">
                      {d.code}
                    </Link>{' '}
                    · {formatQuantity(d.quantity, d.unit)} · {longDate(d.createdAt)}
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      </div>
    </section>
  );
}
