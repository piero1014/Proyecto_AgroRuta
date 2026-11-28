import { useState } from 'react';
import { describeError } from '../api/client';
import type { PurgeResult, RetentionPreview } from '../api/oversight';
import { ErrorBox, Loading, Pager, useApi, useAsync } from '../components/common';
import { Empty, PageHeader, q } from '../components/ui';
import { AUDIT_ACTION_LABEL, formatCount } from '../lib/catalog';
import { addDays, longDate, shortDateTime, todayLima } from '../lib/dates';

/**
 * Gestión de datos antiguos (prompt §30–§31, §51; ADR-049). Solo se eliminan registros sin valor de
 * trazabilidad (negociaciones terminadas sin acuerdo y publicaciones cerradas sin acuerdos). Lo protegido se
 * informa pero no se puede eliminar. Doble confirmación y auditoría.
 */
export function DataManagementPage() {
  const api = useApi();
  const [before, setBefore] = useState(addDays(todayLima(), -365));
  const [categories, setCategories] = useState<string[]>(['ENDED_NEGOTIATIONS', 'CLOSED_PRODUCT_LISTINGS', 'CLOSED_TRANSPORT_LISTINGS']);
  const [preview, setPreview] = useState<RetentionPreview | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [ack, setAck] = useState(false);
  const [result, setResult] = useState<PurgeResult | null>(null);

  const search = async () => {
    setBusy(true);
    setError(null);
    setResult(null);
    setConfirming(false);
    try {
      setPreview(await api.retentionPreview(before, categories));
    } catch (e) {
      setPreview(null);
      setError(describeError(e));
    } finally {
      setBusy(false);
    }
  };

  const purge = async () => {
    if (!preview) return;
    setBusy(true);
    setError(null);
    try {
      const r = await api.purge({ before: preview.before, categories: preview.selected, expectedTotal: preview.total, confirm: true });
      setResult(r);
      setPreview(null);
      setConfirming(false);
      setAck(false);
    } catch (e) {
      setError(describeError(e));
      setConfirming(false);
    } finally {
      setBusy(false);
    }
  };

  const toggle = (k: string) => {
    setPreview(null);
    setCategories((v) => (v.includes(k) ? v.filter((x) => x !== k) : [...v, k]));
  };

  return (
    <section>
      <PageHeader title="Gestión de datos antiguos" subtitle="Eliminar información antigua sin valor de trazabilidad. Los registros que reconstruyen la historia de un lote están protegidos." />
      <section className="card">
        <div className="form-grid">
          <label className="field">
            Eliminar información anterior a
            <input type="date" value={before} max={addDays(todayLima(), -30)} onChange={(e) => { setBefore(e.target.value); setPreview(null); }} />
          </label>
          <fieldset className="field">
            <legend>Qué buscar</legend>
            {[
              ['ENDED_NEGOTIATIONS', 'Negociaciones terminadas sin acuerdo'],
              ['CLOSED_PRODUCT_LISTINGS', 'Publicaciones de productos cerradas sin acuerdos'],
              ['CLOSED_TRANSPORT_LISTINGS', 'Publicaciones de transporte cerradas sin acuerdos'],
            ].map(([k, l]) => (
              <label key={k} className="check">
                <input type="checkbox" checked={categories.includes(k)} onChange={() => toggle(k)} /> {l}
              </label>
            ))}
          </fieldset>
          <div className="form-actions">
            <button type="button" className="primary" disabled={busy || !before || categories.length === 0} onClick={search}>
              Buscar registros
            </button>
          </div>
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </section>

      {preview && (
        <section className="card">
          <h2>Registros encontrados anteriores al {longDate(preview.before)}</h2>
          <table>
            <thead>
              <tr>
                <th>Categoría</th>
                <th className="num">Registros</th>
                <th>Motivo</th>
              </tr>
            </thead>
            <tbody>
              {preview.deletable
                .filter((c) => preview.selected.includes(c.key))
                .map((c) => (
                  <tr key={c.key}>
                    <td>🗑 {c.label}</td>
                    <td className="num">{formatCount(c.count)}</td>
                    <td className="muted small">{c.reason}</td>
                  </tr>
                ))}
              {preview.protectedData.map((c) => (
                <tr key={c.key} className="protected">
                  <td>🔒 {c.label}</td>
                  <td className="num">{formatCount(c.count)}</td>
                  <td className="muted small">{c.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {preview.total === 0 ? (
            <Empty>No hay registros eliminables anteriores a esa fecha.</Empty>
          ) : !confirming ? (
            <button type="button" className="danger" onClick={() => setConfirming(true)}>
              Eliminar {formatCount(preview.total)} registros…
            </button>
          ) : (
            <div className="confirm" role="alertdialog" aria-labelledby="confirm-title">
              <h3 id="confirm-title">⚠️ Esta acción es irreversible.</h3>
              <p>
                Se eliminarán <strong>{formatCount(preview.total)}</strong> registros anteriores al {longDate(preview.before)}. Los lotes, eventos, transportes,
                puntos GPS, entregas y acuerdos no se tocan. La operación quedará registrada en la auditoría.
              </p>
              <label className="check">
                <input type="checkbox" checked={ack} onChange={(e) => setAck(e.target.checked)} /> Entiendo que la eliminación no se puede deshacer.
              </label>
              <div className="form-actions">
                <button type="button" className="secondary" onClick={() => { setConfirming(false); setAck(false); }}>
                  Cancelar
                </button>
                <button type="button" className="danger" disabled={!ack || busy} onClick={purge}>
                  Confirmar eliminación
                </button>
              </div>
            </div>
          )}
        </section>
      )}

      {result && (
        <p className="ok-box" role="status">
          ✔ Se eliminaron {formatCount(result.total)} registros (
          {Object.entries(result.deleted)
            .map(([k, v]) => `${k === 'ENDED_NEGOTIATIONS' ? 'negociaciones' : k === 'CLOSED_PRODUCT_LISTINGS' ? 'publicaciones de productos' : 'publicaciones de transporte'}: ${v}`)
            .join(', ')}
          ). Registro de auditoría {result.auditId.slice(0, 8)}.
        </p>
      )}
    </section>
  );
}

/** Auditoría (prompt §32, §52): quién, qué, cuándo y sobre qué registro. Solo lectura. */
export function AuditPage() {
  const api = useApi();
  const [action, setAction] = useState('');
  const [page, setPage] = useState(0);
  const data = useAsync(() => api.auditLog(q({ action, page, size: 25 })), [api, action, page]);
  return (
    <section>
      <PageHeader title="Auditoría" subtitle="Acciones administrativas registradas: exportaciones, eliminaciones, cuentas y participantes. No se puede modificar ni eliminar." />
      <div className="filter-bar">
        <label className="inline-field">
          Acción{' '}
          <select value={action} onChange={(e) => { setAction(e.target.value); setPage(0); }}>
            <option value="">Todas</option>
            {Object.entries(AUDIT_ACTION_LABEL).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </label>
      </div>
      <section className="card">
        {data.loading && <Loading />}
        {!!data.error && <ErrorBox error={data.error} onRetry={data.reload} />}
        {data.data && data.data.content.length === 0 && <Empty>Sin acciones registradas.</Empty>}
        {data.data && data.data.content.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Fecha y hora</th>
                  <th>Usuario</th>
                  <th>Acción</th>
                  <th>Entidad</th>
                  <th>Identificador</th>
                  <th>Detalle</th>
                </tr>
              </thead>
              <tbody>
                {data.data.content.map((e) => (
                  <tr key={e.id}>
                    <td className="nowrap">{shortDateTime(e.occurredAt)}</td>
                    <td>
                      {e.username}
                      <div className="muted small">{e.role === 'ADMIN' ? 'Administrador' : e.role === 'REGULATOR' ? 'Fiscalizador' : e.role}</div>
                    </td>
                    <td>{AUDIT_ACTION_LABEL[e.action] ?? e.action}</td>
                    <td>{e.entityType}</td>
                    <td className="mono small break">{e.entityId ?? '—'}</td>
                    <td className="small break">{e.details ?? ''}</td>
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
