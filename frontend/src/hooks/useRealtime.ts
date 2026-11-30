import { useEffect, useRef, useState } from 'react';
import {
  Client,
  ReconnectionTimeMode,
  type StompSubscription,
} from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export type RealtimeStatus =
  | 'connecting'
  | 'connected'
  | 'disconnected';

export const REALTIME_URL =
  import.meta.env.VITE_REALTIME_URL ??
  'http://localhost:8085/ws';

export function useRealtime(
  token: string | null,
  selectedId: string | null,
  onUpdate: () => void,
) {

  const [status, setStatus] =
    useState<RealtimeStatus>('disconnected');

  const callback = useRef(onUpdate);
  callback.current = onUpdate;

  const asset = useRef(selectedId);
  asset.current = selectedId;

  const changeAsset = useRef<(id: string | null) => void>(
    () => {},
  );

  useEffect(() => {

    if (!token) {
      setStatus('disconnected');
      return;
    }

    let active = true;

    let refreshTimer: number | undefined;

    let subscriptions: StompSubscription[] = [];

    const refresh = () => {

      if (!active || refreshTimer !== undefined) {
        return;
      }

      refreshTimer = window.setTimeout(() => {

        refreshTimer = undefined;

        if (active) {
          callback.current();
        }

      }, 250);
    };

    const client = new Client({

      webSocketFactory: () => new SockJS(REALTIME_URL),

      connectHeaders: {
        Authorization: `Bearer ${token}`,
      },

      connectionTimeout: 10000,

      reconnectDelay: 1000,

      reconnectTimeMode:
        ReconnectionTimeMode.EXPONENTIAL,

      maxReconnectDelay: 15000,

      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,

      debug: () => {},
    });

    const subscribeAsset = (id: string | null) => {

      if (!active || !client.connected) {
        return;
      }

      subscriptions.forEach(
        subscription => subscription.unsubscribe(),
      );

      subscriptions = [];

      if (!id) return;

      subscriptions.push(
        client.subscribe(`/topic/orderbook/${id}`, refresh),
        client.subscribe(`/topic/trades/${id}`, refresh),
      );
    };

    changeAsset.current = subscribeAsset;

    client.onConnect = () => {

      if (!active) return;

      subscriptions = [];

      client.subscribe('/topic/market', refresh);

      client.subscribe('/user/queue/orders', refresh);

      client.subscribe('/user/queue/portfolio', refresh);

      subscribeAsset(asset.current);

      setStatus('connected');

      refresh();
    };

    client.onWebSocketClose = () => {

      subscriptions = [];

      if (active) {
        setStatus('disconnected');
      }
    };

    client.onWebSocketError = () => {

      if (active) {
        setStatus('disconnected');
      }
    };

    client.onStompError = () => {

      if (active) {
        setStatus('disconnected');
        client.forceDisconnect();
      }
    };

    setStatus('connecting');

    client.activate();

    return () => {

      active = false;

      changeAsset.current = () => {};

      window.clearTimeout(refreshTimer);

      void client.deactivate();
    };

  }, [token]);

  useEffect(() => {

    changeAsset.current(selectedId);

  }, [selectedId]);

  return status;
}