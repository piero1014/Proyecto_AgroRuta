import { ErrorBox, Field, Loading, StatusBadge, useApi, useAsync } from '../components/common';
import { RouteMap } from '../components/RouteMap';
import { formatDateTime, formatQuantity, SCOPE_LABEL, SOURCE_LABEL, TRANSPORT_STATUS_LABEL } from '../lib/format';
import { captureGaps, routeDistanceKm } from '../lib/route';
import { Link } from '../router';

const RECEPTION_LABEL: Record<string, string> = {
  ACCEPTED: 'Aceptada (todo recibido)',
  ACCEPTED_WITH_OBSERVATIONS: 'Aceptada con observaciones',
  PARTIAL: 'Parcial',
  REJECTED: 'Rechazada',
};

export function TransportDetailPage({ id }: { id: string }) {
  const api = useApi();
  const op = useAsync(() => api.getTransportOperation(id), [api, id]);
  const points = useAsync(() => api.allTrackingPoints(id), [api, id]);
  const latest = useAsync(() => api.latestTrackingPoint(id), [api, id]);
  const obs = useAsync(() => api.observations(id), [api, id]);
  const delivery = useAsync(() => api.delivery(id), [api, id]);

  if (op.loading) return <Loading />;
  if (op.error) return <ErrorBox error={op.error} onRetry={op.reload} />;
  const o = op.data!;
  const pts = points.data?.items ?? [];
  const gaps = captureGaps(pts, o.trackingIntervalMinutes);

  const milestones: [string, string | null][] = [
    ['Creada', o.createdAt],
    ['Recojo planificado', o.plannedPickupAt],
    ['Entrega planificada', o.plannedDeliveryAt],
    ['Asignada', o.assignedAt],
    ['Lista', o.readyAt],
    ['Iniciada', o.startedAt],
    ['Llegada', o.arrivedAt],
    ['Entregada', o.deliveredAt],
    ['Completada', o.completedAt],
    ['Cancelada', o.cancelledAt],
  ];

  return (
    <section>
      <p>
        <Link to="/admin/transportes">← Transportes</Link>
      </p>
      <h1>
        {o.cargoDescription} <StatusBadge status={o.status} label={TRANSPORT_STATUS_LABEL[o.status]} />
      </h1>
      <p>
        {o.origin} → {o.destination} · {formatQuantity(o.quantity, o.unit)}
      </p>
      <p className="muted small">Acciones permitidas por el backend: {o.allowedActions.join(', ') || 'ninguna (estado terminal)'}. La web solo consulta.</p>

      <div className="grid-2">
        <div className="card">
          <h2>Operación</h2>
          <dl>
            <Field label="Vehículo">{o.vehicle ? `${o.vehicle.plate} (${o.vehicle.vehicleType})` : '—'}</Field>
            <Field label="Conductor (privado)">{o.driverName ?? '—'}</Field>
            <Field label="Intervalo GPS">{o.trackingIntervalMinutes} min</Field>
            <Field label="Acuerdo logístico">
              <span className="mono small">{o.logisticsAgreementId}</span>
            </Field>
            <Field label="Acuerdo comercial vinculado">
              <span className="mono small">{o.relatedCommercialAgreementId ?? '—'}</span>
            </Field>
            {o.cancelReason && <Field label="Motivo de cancelación">{o.cancelReason}</Field>}
          </dl>
        </div>
        <div className="card">
          <h2>Hitos</h2>
          <dl>
            {milestones
              .filter(([, v]) => v)
              .map(([k, v]) => (
                <Field key={k} label={k}>
                  {formatDateTime(v)}
                </Field>
              ))}
          </dl>
        </div>
      </div>

      <div className="card">
        <h2>Carga (lotes y genealogía)</h2>
        <ul>
          {o.lots.map((l) => (
            <li key={l.lotId}>
              <Link to={`/admin/lotes/${l.lotId}`}>{l.lotCode}</Link> · {formatQuantity(l.quantity, l.unit)}
              {l.subLot && <span className="muted"> — sublote del lote original {l.rootLotCode}</span>}
            </li>
          ))}
        </ul>
      </div>

      <div className="card">
        <h2>Recorrido GPS</h2>
        {points.loading && <Loading label="Cargando puntos GPS…" />}
        {!!points.error && <ErrorBox error={points.error} onRetry={points.reload} />}
        {points.data && (
          <>
            <p>
              {pts.length} puntos{points.data.truncated ? ' (se muestran los primeros 5000)' : ''} · distancia aproximada{' '}
              {routeDistanceKm(pts).toFixed(2)} km
              {latest.data && (
                <>
                  {' '}
                  · última posición por hora de captura: {latest.data.latitude.toFixed(5)}, {latest.data.longitude.toFixed(5)} (
                  {formatDateTime(latest.data.capturedAt)})
                </>
              )}
            </p>
            <RouteMap points={pts} />
            {gaps.length > 0 && (
              <div className="warning">
                <strong>Tramos sin capturas</strong> (más del doble del intervalo de {o.trackingIntervalMinutes} min):
                <ul>
                  {gaps.map((g) => (
                    <li key={g.from}>
                      {formatDateTime(g.from)} → {formatDateTime(g.to)} ({g.minutes} min)
                    </li>
                  ))}
                </ul>
              </div>
            )}
            {pts.length > 0 && (
              <details>
                <summary>Ver puntos ({pts.length})</summary>
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>Capturado (dispositivo)</th>
                        <th>Recibido (servidor)</th>
                        <th>Latitud</th>
                        <th>Longitud</th>
                        <th>Precisión</th>
                        <th>Velocidad</th>
                        <th>Fuente</th>
                      </tr>
                    </thead>
                    <tbody>
                      {pts.map((p) => (
                        <tr key={p.id}>
                          <td>{formatDateTime(p.capturedAt)}</td>
                          <td>{formatDateTime(p.receivedAt)}</td>
                          <td className="num">{p.latitude.toFixed(6)}</td>
                          <td className="num">{p.longitude.toFixed(6)}</td>
                          <td className="num">{p.gpsAccuracyMeters !== null ? `±${p.gpsAccuracyMeters.toFixed(1)} m` : '—'}</td>
                          <td className="num">{p.speed !== null ? `${p.speed.toFixed(1)} m/s` : '—'}</td>
                          <td>{p.source}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </details>
            )}
          </>
        )}
      </div>

      <div className="card">
        <h2>Observaciones ambientales</h2>
        <p className="muted small">Ninguna observación representa la temperatura interna del producto.</p>
        {obs.loading && <Loading />}
        {!!obs.error && <ErrorBox error={obs.error} onRetry={obs.reload} />}
        {obs.data && obs.data.content.length === 0 && <p className="muted">Sin observaciones.</p>}
        {obs.data && obs.data.content.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Capturado</th>
                  <th>Valor</th>
                  <th>Ámbito</th>
                  <th>Fuente</th>
                  <th>Interpretación</th>
                </tr>
              </thead>
              <tbody>
                {obs.data.content.map((x) => (
                  <tr key={x.id}>
                    <td>{formatDateTime(x.capturedAt)}</td>
                    <td className="num">
                      {x.value} {x.unit === 'CELSIUS' ? '°C' : '%'}
                    </td>
                    <td>{SCOPE_LABEL[x.scope] ?? x.scope}</td>
                    <td>
                      {SOURCE_LABEL[x.sourceType] ?? x.sourceType}
                      {x.sensorReference ? ` (${x.sensorReference})` : ''}
                      {x.provider ? ` (${x.provider})` : ''}
                      {!x.measured && <span className="badge">Estimado</span>}
                    </td>
                    <td>{x.interpretation}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="card">
        <h2>Entrega</h2>
        {delivery.loading && <Loading />}
        {!!delivery.error && <ErrorBox error={delivery.error} onRetry={delivery.reload} />}
        {!delivery.loading && !delivery.error && !delivery.data && <p className="muted">Aún no hay entrega registrada.</p>}
        {delivery.data && (
          <>
            <dl>
              <Field label="Estado de recepción">{RECEPTION_LABEL[delivery.data.receptionStatus] ?? delivery.data.receptionStatus}</Field>
              <Field label="Receptor">
                <span className="mono small">{delivery.data.receiver.participantId}</span> ({delivery.data.receiver.capability})
              </Field>
              <Field label="Entregada">{formatDateTime(delivery.data.deliveredAt)}</Field>
              <Field label="Observaciones">{delivery.data.observations ?? '—'}</Field>
            </dl>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Lote</th>
                    <th>Transportado</th>
                    <th>Entregado</th>
                    <th>No recibido</th>
                  </tr>
                </thead>
                <tbody>
                  {delivery.data.lots.map((l) => (
                    <tr key={l.lotId}>
                      <td>{l.lotCode}</td>
                      <td className="num">{formatQuantity(l.transportedQuantity, l.unit)}</td>
                      <td className="num">{formatQuantity(l.deliveredQuantity, l.unit)}</td>
                      <td className="num">{formatQuantity(l.rejectedQuantity, l.unit)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </div>
    </section>
  );
}
