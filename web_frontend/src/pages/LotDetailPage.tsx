import type { GenealogyNode } from '../api/types';
import { ErrorBox, Field, Loading, useApi, useAsync } from '../components/common';
import { QrCode } from '../components/QrCode';
import { eventLabel, formatDate, formatDateTime, formatQuantity } from '../lib/format';
import { Link } from '../router';
import { extractPublicToken } from '../api/endpoints';

function Tree({ node, currentId }: { node: GenealogyNode; currentId: string }) {
  return (
    <li>
      {node.id === currentId ? <strong>{node.code}</strong> : <Link to={`/admin/lotes/${node.id}`}>{node.code}</Link>} ·{' '}
      {formatQuantity(node.quantity, node.unit)} (disponible {formatQuantity(node.availableQuantity, node.unit)})
      {node.children.length > 0 && (
        <ul>
          {node.children.map((c) => (
            <Tree key={c.id} node={c} currentId={currentId} />
          ))}
        </ul>
      )}
    </li>
  );
}

export function LotDetailPage({ id }: { id: string }) {
  const api = useApi();
  const lot = useAsync(() => api.getLot(id), [api, id]);
  const genealogy = useAsync(() => api.genealogy(id), [api, id]);
  const events = useAsync(() => api.lotEvents(id, true), [api, id]);

  if (lot.loading) return <Loading />;
  if (lot.error) return <ErrorBox error={lot.error} onRetry={lot.reload} />;
  const l = lot.data!;
  const token = l.publicTraceabilityUrl ? extractPublicToken(l.publicTraceabilityUrl) : null;

  return (
    <section>
      <p>
        <Link to="/admin/lotes">← Lotes</Link>
      </p>
      <h1>
        Lote {l.code} {l.parentLotId && <span className="badge">Sublote</span>}
      </h1>
      <div className="grid-2">
        <div className="card">
          <h2>Datos del lote</h2>
          <dl>
            <Field label="Producto">
              {l.productType}
              {l.variety ? ` · ${l.variety}` : ''}
            </Field>
            <Field label="Cantidad de origen">{formatQuantity(l.quantity, l.unit)}</Field>
            <Field label="Disponible (sin dividir)">{formatQuantity(l.availableQuantity, l.unit)}</Field>
            <Field label="Comprometida en acuerdos">{formatQuantity(l.committedQuantity, l.unit)}</Field>
            <Field label="Origen">{l.productionLocation.description}</Field>
            <Field label="Productor (público)">{l.producerName}</Field>
            <Field label="Producción">{formatDate(l.productionDate)}</Field>
            <Field label="Cosecha">{formatDate(l.harvestDate)}</Field>
            <Field label="Estado de trazabilidad">{l.traceabilityStatus}</Field>
            <Field label="Registrado">{formatDateTime(l.createdAt)}</Field>
          </dl>
        </div>
        <div className="card">
          <h2>QR público</h2>
          {l.publicTraceabilityUrl ? (
            <>
              <QrCode value={l.publicTraceabilityUrl} />
              <p className="small break">
                <a href={l.publicTraceabilityUrl} target="_blank" rel="noreferrer">
                  {l.publicTraceabilityUrl}
                </a>
              </p>
              {token && (
                <p>
                  <Link to={`/lote/${token}`}>Ver la ficha pública en esta web</Link>
                </p>
              )}
            </>
          ) : (
            <p className="muted">El lote no tiene un token público activo.</p>
          )}
        </div>
      </div>

      <div className="card">
        <h2>Genealogía</h2>
        {genealogy.loading && <Loading />}
        {!!genealogy.error && <ErrorBox error={genealogy.error} onRetry={genealogy.reload} />}
        {genealogy.data && (
          <ul className="tree">
            <Tree node={genealogy.data.tree} currentId={l.id} />
          </ul>
        )}
      </div>

      <div className="card">
        <h2>Historial de trazabilidad (incluye ancestros)</h2>
        {events.loading && <Loading />}
        {!!events.error && <ErrorBox error={events.error} onRetry={events.reload} />}
        {events.data && events.data.length === 0 && <p className="muted">Sin eventos.</p>}
        {events.data && events.data.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Ocurrió</th>
                  <th>Lote</th>
                  <th>Evento</th>
                  <th>Descripción</th>
                  <th>Cantidad</th>
                  <th>Visibilidad</th>
                  <th>Origen del registro</th>
                </tr>
              </thead>
              <tbody>
                {events.data.map((e) => (
                  <tr key={e.id}>
                    <td>{formatDateTime(e.occurredAt)}</td>
                    <td>{e.lotCode}</td>
                    <td>{eventLabel(e.eventType)}</td>
                    <td>
                      {e.description}
                      {e.fromLocation && e.toLocation && (
                        <div className="small muted">
                          {e.fromLocation.description} → {e.toLocation.description}
                        </div>
                      )}
                      {e.relatedOperationId && (
                        <div className="small">
                          <Link to={`/admin/transportes/${e.relatedOperationId}`}>Ver transporte</Link>
                        </div>
                      )}
                    </td>
                    <td className="num">{formatQuantity(e.quantity, e.unit)}</td>
                    <td>{e.publicVisible ? 'Pública' : 'Privada'}</td>
                    <td>{e.source === 'SYSTEM' ? 'Sistema' : 'Usuario'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  );
}
