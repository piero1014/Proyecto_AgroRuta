import { useState } from 'react';
import { describeError } from '../api/client';
import { ErrorBox, Loading, Pager, StatusBadge, useApi, useAsync } from '../components/common';
import { formatDateTime } from '../lib/format';

const CAPABILITY_LABEL: Record<string, string> = {
  PRODUCER: 'Productor', INTERMEDIARY: 'Intermediario', COLLECTOR: 'Acopiador', BUYER: 'Comprador', SELLER: 'Vendedor', CARRIER: 'Transportista',
};

const TYPE_LABEL: Record<string, string> = { PRODUCER: 'Productor', INTERMEDIARY: 'Intermediario', CARRIER: 'Transportista' };

export function ParticipantsPage() {
  const api = useApi();
  const [page, setPage] = useState(0);
  const [type, setType] = useState('');
  const list = useAsync(() => api.listParticipants(page, 20, { participantType: type || undefined }), [api, page, type]);
  const [name, setName] = useState('');
  const [newType, setNewType] = useState('PRODUCER');
  const [extra, setExtra] = useState<string[]>([]);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);

  return (
    <section>
      <h1>Participantes</h1>
      <p className="muted">
        Una misma organización puede tener varias capacidades. Las cuentas de acceso de cada participante se gestionan en Usuarios.
      </p>
      <div className="card">
        <h2>Registrar participante</h2>
        <form
          className="form-grid"
          onSubmit={async (e) => {
            e.preventDefault();
            if (!name.trim()) {
              setMsg({ ok: false, text: 'Indica el nombre del participante.' });
              return;
            }
            try {
              const p = await api.createParticipant({ displayName: name.trim(), participantType: newType, capabilities: extra });
              setMsg({ ok: true, text: `Participante ${p.displayName} registrado. Crea su cuenta de operador en Usuarios.` });
              setName('');
              setExtra([]);
              list.reload();
            } catch (err) {
              setMsg({ ok: false, text: describeError(err) });
            }
          }}
        >
          <label className="field">
            Nombre (público en la ficha si es productor)
            <input value={name} maxLength={150} onChange={(e) => setName(e.target.value)} />
          </label>
          <label className="field">
            Tipo
            <select value={newType} onChange={(e) => setNewType(e.target.value)}>
              <option value="PRODUCER">Productor</option>
              <option value="INTERMEDIARY">Intermediario / acopiador</option>
              <option value="CARRIER">Transportista</option>
            </select>
          </label>
          <fieldset className="field">
            <legend>Capacidades adicionales</legend>
            {['BUYER', 'SELLER', 'CARRIER', 'COLLECTOR'].map((c) => (
              <label key={c} className="check">
                <input
                  type="checkbox"
                  checked={extra.includes(c)}
                  onChange={(e) => setExtra(e.target.checked ? [...extra, c] : extra.filter((x) => x !== c))}
                />{' '}
                {CAPABILITY_LABEL[c]}
              </label>
            ))}
          </fieldset>
          <div className="form-actions">
            <button type="submit" className="primary">
              Registrar
            </button>
            {msg && <span className={msg.ok ? 'ok-inline' : 'error-inline'}>{msg.text}</span>}
          </div>
        </form>
      </div>
      <label>
        Tipo:{' '}
        <select
          value={type}
          onChange={(e) => {
            setType(e.target.value);
            setPage(0);
          }}
        >
          <option value="">Todos</option>
          <option value="PRODUCER">Productor</option>
          <option value="INTERMEDIARY">Intermediario</option>
          <option value="CARRIER">Transportista</option>
        </select>
      </label>
      {list.loading && <Loading />}
      {!!list.error && <ErrorBox error={list.error} onRetry={list.reload} />}
      {list.data && (
        <>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>Tipo</th>
                  <th>Capacidades</th>
                  <th>Estado</th>
                  <th>Registrado</th>
                  <th>Id</th>
                </tr>
              </thead>
              <tbody>
                {list.data.content.map((p) => (
                  <tr key={p.id}>
                    <td>{p.displayName}</td>
                    <td>{TYPE_LABEL[p.participantType] ?? p.participantType}</td>
                    <td>{p.capabilities.join(', ')}</td>
                    <td>
                      <StatusBadge status={p.status} />
                    </td>
                    <td>{formatDateTime(p.registeredAt)}</td>
                    <td className="mono small">{p.id}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={list.data.page} totalPages={list.data.totalPages} totalElements={list.data.totalElements} onPage={setPage} />
        </>
      )}
    </section>
  );
}
