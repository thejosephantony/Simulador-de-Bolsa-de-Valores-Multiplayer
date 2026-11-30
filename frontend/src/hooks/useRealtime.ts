import { useEffect, useRef, useState } from 'react';

type Status = 'connecting' | 'online' | 'offline';

const URL = import.meta.env.VITE_REALTIME_WS_URL ?? 'ws://localhost:8085/ws-native';

// Subconjunto STOMP 1.2: somente conexão, inscrição e notificações JSON.
// O estado autoritativo permanece no REST; o conteúdo dos eventos não é aplicado localmente.
export function useRealtime(token: string | null, invalidate: () => void) {
  const [status, setStatus] = useState<Status>('offline');
  const callback = useRef(invalidate);
  callback.current = invalidate;

  useEffect(() => {
    if (!token) {
      setStatus('offline');
      return;
    }
    let stopped = false;
    let socket: WebSocket | null = null;
    let retry: number | undefined;
    let deadline: number | undefined;
    let pending: number | undefined;
    let attempts = 0;

    const refresh = () => {
      if (pending !== undefined) return;
      pending = window.setTimeout(() => {
        pending = undefined;
        if (!stopped) callback.current();
      }, 150);
    };

    const reconnect = () => {
      if (stopped || retry !== undefined) return;
      setStatus('offline');
      const delay = Math.min(1000 * 2 ** attempts++, 15000);
      retry = window.setTimeout(() => {
        retry = undefined;
        connect();
      }, delay);
    };

    function connect() {
      if (stopped) return;
      setStatus('connecting');
      let ws: WebSocket;
      try {
        ws = new WebSocket(URL, ['v12.stomp']);
      } catch {
        reconnect();
        return;
      }
      socket = ws;
      let buffer = '';
      let connected = false;
      const send = (command: string, headers: string[]) => {
        ws.send(command + '\n' + headers.join('\n') + '\n\n\0');
      };
      deadline = window.setTimeout(() => ws.close(), 10000);
      ws.onopen = () => {
        if (stopped || ws !== socket) return;
        send('CONNECT', ['accept-version:1.2', 'host:localhost', 'heart-beat:0,0', 'Authorization:Bearer ' + token]);
      };
      ws.onmessage = event => {
        if (stopped || ws !== socket || typeof event.data !== 'string') return;
        buffer += event.data;
        if (buffer.length > 1024 * 1024) { ws.close(); return; }
        let end: number;
        while ((end = buffer.indexOf('\0')) !== -1) {
          const frame = buffer.slice(0, end).trimStart();
          buffer = buffer.slice(end + 1);
          const command = frame.split(/\r?\n/, 1)[0];
          if (command === 'CONNECTED' && !connected) {
            connected = true;
            window.clearTimeout(deadline);
            attempts = 0;
            ['/topic/market', '/user/queue/orders', '/user/queue/portfolio'].forEach((destination, index) => {
              send('SUBSCRIBE', ['id:sub-' + index, 'destination:' + destination, 'ack:auto']);
            });
            setStatus('online');
            refresh();
          } else if (command === 'MESSAGE' && connected) {
            refresh();
          } else if (command === 'ERROR') {
            ws.close();
          }
        }
        // Heartbeats são linhas vazias e não terminam com NUL.
        if (/^[\r\n]*$/.test(buffer)) buffer = '';
      };
      ws.onerror = () => ws.close();
      ws.onclose = () => {
        if (ws !== socket) return;
        window.clearTimeout(deadline);
        socket = null;
        reconnect();
      };
    }

    connect();
    return () => {
      stopped = true;
      window.clearTimeout(retry);
      window.clearTimeout(deadline);
      window.clearTimeout(pending);
      socket?.close();
      socket = null;
    };
  }, [token]);

  return status;
}
