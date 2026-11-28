import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import { ApiClient } from './api/client';
import { AgroRutaApi } from './api/endpoints';
import type { AuthUser, LoginResponse } from './api/types';
import { ApiProvider } from './components/common';

/**
 * Sesión de la web (Sprint 5, ADR-042). El token se guarda en sessionStorage: dura lo que la pestaña y no
 * se comparte con otras ventanas. Un 401 de un endpoint protegido (token vencido o cuenta deshabilitada)
 * cierra la sesión.
 */
export interface StoredSession {
  token: string;
  expiresAt: string;
  user: AuthUser;
}

const STORAGE_KEY = 'agroruta.session';

function readStored(): StoredSession | null {
  try {
    const raw = window.sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const s = JSON.parse(raw) as StoredSession;
    return Date.parse(s.expiresAt) > Date.now() ? s : null;
  } catch {
    return null;
  }
}

function writeStored(s: StoredSession | null) {
  try {
    if (s) window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(s));
    else window.sessionStorage.removeItem(STORAGE_KEY);
  } catch {
    // almacenamiento no disponible: la sesión vive solo en memoria
  }
}

interface AuthState {
  session: StoredSession | null;
  login: (username: string, password: string) => Promise<AuthUser>;
  logout: () => void;
}

const AuthContext = createContext<AuthState>({
  session: null,
  login: async () => {
    throw new Error('AuthProvider ausente');
  },
  logout: () => {},
});

export function AuthProvider({
  children,
  clientOptions,
  initialSession,
}: {
  children: ReactNode;
  clientOptions?: { baseUrl?: string; fetchImpl?: typeof fetch };
  initialSession?: StoredSession | null;
}) {
  const [session, setSession] = useState<StoredSession | null>(() => (initialSession !== undefined ? initialSession : readStored()));

  const logout = useCallback(() => {
    writeStored(null);
    setSession(null);
  }, []);

  // Un único cliente; lee el token vigente en cada petición.
  const api = useMemo(() => new AgroRutaApi(new ApiClient(clientOptions)), [clientOptions]);
  api.client.token = () => session?.token ?? null;
  api.client.onUnauthorized = logout;

  const login = useCallback(
    async (username: string, password: string) => {
      const r: LoginResponse = await api.login(username.trim(), password);
      const s = { token: r.accessToken, expiresAt: r.expiresAt, user: r.user };
      writeStored(s);
      setSession(s);
      return r.user;
    },
    [api],
  );

  return (
    <AuthContext.Provider value={{ session, login, logout }}>
      <ApiProvider api={api}>{children}</ApiProvider>
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}

export const ROLE_LABEL: Record<string, string> = {
  ADMIN: 'Administrador',
  REGULATOR: 'Fiscalizador',
  OPERATOR: 'Operador',
};
