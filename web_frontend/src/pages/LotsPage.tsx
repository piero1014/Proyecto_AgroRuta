import { useState } from 'react';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { formatDate, formatDateTime, formatQuantity } from '../lib/format';
import { Link } from '../router';

export function LotsPage() {
  const api = useApi();
  const [page, setPage] = useState(0);
  const lots = useAsync(() => api.listLots(page, 20), [api, page]);

  return (
    <section>
      <h1>Lotes registrados</h1>
      <p className="muted">Fuente: GET /api/v1/lots (orden del backend: registro más reciente primero).</p>
      {lots.loading && <Loading />}
      {!!lots.error && <ErrorBox error={lots.error} onRetry={lots.reload} />}
      {lots.data && (
        <>
          {lots.data.content.length === 0 ? (
            <p className="muted">No hay lotes registrados.</p>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Código</th>
                    <th>Producto</th>
                    <th>Cantidad</th>
                    <th>Disponible</th>
                    <th>Origen</th>
                    <th>Productor (público)</th>
                    <th>Cosecha</th>
                    <th>Tipo</th>
                    <th>Registrado</th>
                  </tr>
                </thead>
                <tbody>
                  {lots.data.content.map((l) => (
                    <tr key={l.id}>
                      <td>
                        <Link to={`/admin/lotes/${l.id}`}>{l.code}</Link>
                      </td>
                      <td>
                        {l.productType}
                        {l.variety ? ` · ${l.variety}` : ''}
                      </td>
                      <td className="num">{formatQuantity(l.quantity, l.unit)}</td>
                      <td className="num">{formatQuantity(l.availableQuantity, l.unit)}</td>
                      <td>{l.locationDescription}</td>
                      <td>{l.producerName}</td>
                      <td>{formatDate(l.harvestDate ?? l.productionDate)}</td>
                      <td>{l.parentLotId ? 'Sublote' : 'Original'}</td>
                      <td>{formatDateTime(l.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <Pager page={lots.data.page} totalPages={lots.data.totalPages} totalElements={lots.data.totalElements} onPage={setPage} />
        </>
      )}
    </section>
  );
}
