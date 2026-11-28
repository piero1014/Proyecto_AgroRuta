import { useState } from 'react';
import { describeError } from '../api/client';
import type { Role } from '../api/types';
import { ErrorBox, Loading, Pager, StatusBadge, useApi, useAsync } from '../components/common';
import { ROLE_LABEL, useAuth } from '../auth';
import { formatDateTime } from '../lib/format';

/** Cuentas de acceso (solo ADMIN). Un OPERATOR representa exactamente un participante. */
export function UsersPage() {
  const api = useApi();
  const { session } = useAuth();
  const [page, setPage] = useState(0);
  const users = useAsync(() => api.listUsers(page, 20), [api, page]);
  const participants = useAsync(() => api.listParticipants(0, 100), [api]);
  const [form, setForm] = useState<{ username: string; password: string; role: Role; participantId: string }>({
    username: '',
    password: '',
    role: 'OPERATOR',
    participantId: '',
  });
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const localError =
    form.username.trim().length < 3
      ? 'El usuario debe tener al menos 3 caracteres.'
      : !/^[a-zA-Z0-9._-]+$/.test(form.username.trim())
        ? 'Usuario: solo letras, números, punto, guion o guion bajo.'
        : form.password.length < 8
          ? 'La contraseña debe tener al menos 8 caracteres.'
          : form.role === 'OPERATOR' && !form.participantId
            ? 'Un operador debe representar a un participante.'
            : null;

  return (
    <section>
      <h1>Cuentas de usuario</h1>
      <div className="card">
        <h2>Nueva cuenta</h2>
        <form
          className="form-grid"
          onSubmit={async (e) => {
            e.preventDefault();
            if (localError) {
              setMsg({ ok: false, text: localError });
              return;
            }
            setBusy(true);
            try {
              const u = await api.createUser({
                username: form.username.trim(),
                password: form.password,
                role: form.role,
                participantId: form.role === 'OPERATOR' ? form.participantId : null,
              });
              setMsg({ ok: true, text: `Cuenta ${u.username} creada (${ROLE_LABEL[u.role]}).` });
              setForm({ username: '', password: '', role: form.role, participantId: '' });
              users.reload();
            } catch (err) {
              setMsg({ ok: false, text: describeError(err) });
            } finally {
              setBusy(false);
            }
          }}
        >
          <label className="field">
            Usuario
            <input value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} autoComplete="off" />
          </label>
          <label className="field">
            Contraseña inicial
            <input type="password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} autoComplete="new-password" />
          </label>
          <label className="field">
            Rol
            <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value as Role })}>
              <option value="OPERATOR">Operador (app móvil, actúa como un participante)</option>
              <option value="REGULATOR">Regulador (solo reportes agregados)</option>
              <option value="ADMIN">Administrador</option>
            </select>
          </label>
          {form.role === 'OPERATOR' && (
            <label className="field">
              Participante
              <select value={form.participantId} onChange={(e) => setForm({ ...form, participantId: e.target.value })}>
                <option value="">— elegir —</option>
                {participants.data?.content.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.displayName} ({p.capabilities.join(', ')})
                  </option>
                ))}
              </select>
            </label>
          )}
          <div className="form-actions">
            <button type="submit" className="primary" disabled={busy}>
              Crear cuenta
            </button>
            {msg && <span className={msg.ok ? 'ok-inline' : 'error-inline'}>{msg.text}</span>}
          </div>
        </form>
      </div>

      {users.loading && <Loading />}
      {!!users.error && <ErrorBox error={users.error} onRetry={users.reload} />}
      {users.data && (
        <>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Usuario</th>
                  <th>Rol</th>
                  <th>Participante</th>
                  <th>Estado</th>
                  <th>Último ingreso</th>
                  <th>Acción</th>
                </tr>
              </thead>
              <tbody>
                {users.data.content.map((u) => (
                  <tr key={u.id}>
                    <td>{u.username}</td>
                    <td>{ROLE_LABEL[u.role]}</td>
                    <td>{u.participantDisplayName ?? '—'}</td>
                    <td>
                      <StatusBadge status={u.status} label={u.status === 'ACTIVE' ? 'Activa' : 'Deshabilitada'} />
                    </td>
                    <td>{formatDateTime(u.lastLoginAt)}</td>
                    <td>
                      {u.id !== session?.user.id && (
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              await api.changeUserStatus(u.id, u.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE');
                              users.reload();
                            } catch (err) {
                              setMsg({ ok: false, text: describeError(err) });
                            }
                          }}
                        >
                          {u.status === 'ACTIVE' ? 'Deshabilitar' : 'Habilitar'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={users.data.page} totalPages={users.data.totalPages} totalElements={users.data.totalElements} onPage={setPage} />
        </>
      )}
    </section>
  );
}
