import { useState } from 'react';
import { ApiError, describeError } from '../api/client';
import { apiBaseUrl } from '../api/client';
import { useAuth } from '../auth';

/** Inicio de sesión de administración y regulación (Sprint 5). Los operadores usan la app móvil. */
export function LoginPage() {
  const { login } = useAuth();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  return (
    <main className="login">
      <form
        className="card login-card"
        onSubmit={async (e) => {
          e.preventDefault();
          if (!username.trim() || !password) {
            setError('Ingresa usuario y contraseña.');
            return;
          }
          setBusy(true);
          setError(null);
          try {
            await login(username, password);
          } catch (err) {
            setError(err instanceof ApiError && err.code === 'INVALID_CREDENTIALS' ? 'Usuario o contraseña incorrectos.' : describeError(err));
          } finally {
            setBusy(false);
          }
        }}
      >
        <img src="/agroruta_logo.png" alt="" className="login-logo" width={64} height={78} />
        <h1>
          <span className="brand-text">AgroRuta</span> · Ingreso
        </h1>
        <p className="muted small">Centro de administración, monitoreo y trazabilidad. Para administradores y fiscalizadores.</p>
        <label className="field">
          Usuario
          <input autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} />
        </label>
        <label className="field">
          Contraseña
          <input type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />
        </label>
        {error && (
          <div className="error" role="alert">
            {error}
          </div>
        )}
        <button type="submit" className="primary" disabled={busy}>
          {busy ? 'Ingresando…' : 'Ingresar'}
        </button>
        <p className="muted small">Servidor: {apiBaseUrl()}</p>
      </form>
    </main>
  );
}
