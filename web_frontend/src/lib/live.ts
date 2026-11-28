import { Client, type IMessage } from '@stomp/stompjs';
import { useEffect, useRef, useState } from 'react';
import { useAuth } from '../auth';
import { useApi } from '../components/common';

/**
 * Avisos en vivo para los paneles (ADR-048): STOMP en /ws con el mismo token, suscripción a
 * /topic/oversight/activity. El aviso no trae datos de negocio: solo indica que algo cambió y la página
 * vuelve a pedir sus agregados por REST (con una espera para agrupar ráfagas). Si no hay conexión, la página
 * funciona igual con el botón de actualizar.
 */
export type LiveState = 'connecting' | 'live' | 'offline';

export interface LiveEvent {
  eventId: string;
  eventType: string;
  entityId: string;
  occurredAt: string;
}

export function wsUrl(base: string): string {
  return `${base.replace(/^http/, 'ws')}/ws`;
}

/** Hook: se conecta mientras la página está montada; onChange se llama (agrupado) tras cada aviso. */
export function useLiveRefresh(onChange: (events: LiveEvent[]) => void, debounceMs = 1500): LiveState {
  const api = useApi();
  const { session } = useAuth();
  const [state, setState] = useState<LiveState>('connecting');
  const cb = useRef(onChange);
  cb.current = onChange;

  useEffect(() => {
    const token = session?.token;
    if (!token || typeof WebSocket === 'undefined') {
      setState('offline');
      return;
    }
    let pending: LiveEvent[] = [];
    let timer: ReturnType<typeof setTimeout> | undefined;
    const client = new Client({
      brokerURL: wsUrl(api.client.base),
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 20000,
      heartbeatOutgoing: 20000,
      onConnect: () => {
        setState('live');
        client.subscribe('/topic/oversight/activity', (m: IMessage) => {
          try {
            pending.push(JSON.parse(m.body) as LiveEvent);
          } catch {
            return;
          }
          clearTimeout(timer);
          timer = setTimeout(() => {
            const batch = pending;
            pending = [];
            cb.current(batch);
          }, debounceMs);
        });
      },
      onWebSocketClose: () => setState('offline'),
      onStompError: () => setState('offline'),
    });
    client.activate();
    return () => {
      clearTimeout(timer);
      void client.deactivate();
    };
  }, [api, session?.token, debounceMs]);

  return state;
}
