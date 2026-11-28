import { useState } from 'react';
import { TRANSPORT_STATUSES } from '../api/types';
import { ErrorBox, Loading, Pager, StatusBadge, useApi, useAsync } from '../components/common';
import { formatDateTime, formatQuantity, TRANSPORT_STATUS_LABEL } from '../lib/format';
import { Link } from '../router';

export function TransportsPage() {
  const api = useApi();
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState('');
  const list = useAsync(() => api.listTransportOperations(page, 20, { status: status || undefined }), [api, page, status]);

  return (
    <section>
      <h1>Operaciones de transporte</h1>
      <label>
        Estado:{' '}
        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value);
            setPage(0);
          }}
        >
          <option value="">Todos</option>
          {TRANSPORT_STATUSES.map((s) => (
            <option key={s} value={s}>
              {TRANSPORT_STATUS_LABEL[s]}
            </option>
          ))}
        </select>
      </label>
      {list.loading && <Loading />}
      {!!list.error && <ErrorBox error={list.error} onRetry={list.reload} />}
      {list.data && (
        <>
          {list.data.content.length === 0 ? (
            <p className="muted">No hay operaciones con ese filtro.</p>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Estado</th>
                    <th>Carga</th>
                    <th>Ruta</th>
                    <th>Lotes</th>
                    <th>Vehículo</th>
                    <th>Intervalo GPS</th>
                    <th>Inicio</th>
                    <th>Actualizado</th>
                  </tr>
                </thead>
                <tbody>
                  {list.data.content.map((op) => (
                    <tr key={op.id}>
                      <td>
                        <Link to={`/admin/transportes/${op.id}`}>
                          <StatusBadge status={op.status} label={TRANSPORT_STATUS_LABEL[op.status]} />
                        </Link>
                      </td>
                      <td>
                        <Link to={`/admin/transportes/${op.id}`}>{op.cargoDescription}</Link>
                        <div className="small muted">{formatQuantity(op.quantity, op.unit)}</div>
                      </td>
                      <td>
                        {op.origin} → {op.destination}
                      </td>
                      <td>{op.lots.map((l) => l.lotCode).join(', ') || '—'}</td>
                      <td>{op.vehicle?.plate ?? '—'}</td>
                      <td className="num">{op.trackingIntervalMinutes} min</td>
                      <td>{formatDateTime(op.startedAt)}</td>
                      <td>{formatDateTime(op.updatedAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <Pager page={list.data.page} totalPages={list.data.totalPages} totalElements={list.data.totalElements} onPage={setPage} />
        </>
      )}
    </section>
  );
}
