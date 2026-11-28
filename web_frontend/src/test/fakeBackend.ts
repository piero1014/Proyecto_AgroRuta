import type { StoredSession } from '../auth';

type Handler = (url: URL, init?: RequestInit) => { status: number; body: unknown } | undefined;

/** fetch simulado: responde por ruta y registra cada petición (URL, método y cabeceras). Sin red. */
export function fakeFetch(handler: Handler) {
  const calls: { url: URL; method: string; headers: Headers; body?: unknown }[] = [];
  const fetchImpl = (async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = new URL(String(input));
    calls.push({ url, method: init?.method ?? 'GET', headers: new Headers(init?.headers), body: init?.body ? JSON.parse(String(init.body)) : undefined });
    const r = handler(url, init) ?? { status: 404, body: { status: 404, code: 'NOT_FOUND', message: 'Ruta inexistente', details: [] } };
    return new Response(JSON.stringify(r.body), { status: r.status, headers: { 'Content-Type': 'application/json' } });
  }) as typeof fetch;
  return { fetchImpl, calls, options: { baseUrl: 'http://backend.test', fetchImpl } };
}

export function page<T>(content: T[], pageNo = 0, size = 20, totalElements = content.length) {
  return { content, page: pageNo, size, totalElements, totalPages: Math.ceil(totalElements / size) };
}

export function sessionFor(role: 'ADMIN' | 'REGULATOR' | 'OPERATOR'): StoredSession {
  return {
    token: `tok-${role}`,
    expiresAt: new Date(Date.now() + 3600_000).toISOString(),
    user: { id: `u-${role}`, username: role.toLowerCase(), role, participantId: role === 'OPERATOR' ? 'p1' : null,
      participantDisplayName: null, status: 'ACTIVE', createdAt: '2026-11-09T00:00:00Z', lastLoginAt: null },
  };
}
