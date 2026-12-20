import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { API_BASE_URL, getAccessToken } from '../api/client';
import type { AlertDto } from '../types';

export function useAlertSocket(onAlert: (alert: AlertDto) => void, buildingId?: string) {
  const [connected, setConnected] = useState(false);
  const callbackRef = useRef(onAlert);
  callbackRef.current = onAlert;

  useEffect(() => {
    const token = getAccessToken();
    if (!token) return;

    const wsUrl = API_BASE_URL.replace(/^http/, 'ws') + '/ws/alerts';
    const topic = buildingId ? `/topic/alerts/${buildingId}` : '/topic/alerts';

    const client = new Client({
      brokerURL: wsUrl,
      connectHeaders: {
        Authorization: `Bearer ${token}`,
      },
      reconnectDelay: 5000,
      onConnect: () => {
        setConnected(true);
        client.subscribe(topic, (msg) => {
          try {
            const alert = JSON.parse(msg.body) as AlertDto;
            callbackRef.current(alert);
          } catch {
            // ignore malformed message
          }
        });
      },
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
      onStompError: () => setConnected(false),
    });

    client.activate();
    return () => {
      setConnected(false);
      void client.deactivate();
    };
  }, [buildingId]);

  return connected;
}

