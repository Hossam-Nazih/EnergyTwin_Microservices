import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { API_BASE_URL, getFreshAccessToken } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { AlertDto } from '../types';

// Live alerts. The admin gets all of them, other users only their own.
// We read a new token before reconnecting, because it expires after 15 minutes.
export function useAlertSocket(onAlert: (alert: AlertDto) => void, buildingId?: string) {
  const [connected, setConnected] = useState(false);
  const callbackRef = useRef(onAlert);
  callbackRef.current = onAlert;
  const { user } = useAuth();
  const admin = !!user?.roles.includes('ADMIN');
  const loggedIn = !!user;

  useEffect(() => {
    if (!loggedIn) return;

    const wsUrl = API_BASE_URL.replace(/^http/, 'ws') + '/ws/alerts';
    const topic = admin ? (buildingId ? `/topic/alerts/${buildingId}` : '/topic/alerts') : '/user/queue/alerts';

    const client = new Client({
      brokerURL: wsUrl,
      reconnectDelay: 5000,
      beforeConnect: async () => {
        const token = await getFreshAccessToken();
        client.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
      },
      onConnect: () => {
        setConnected(true);
        client.subscribe(topic, (msg) => {
          try {
            const alert = JSON.parse(msg.body) as AlertDto;
            if (!admin && buildingId && alert.buildingId !== buildingId) return;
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
  }, [buildingId, admin, loggedIn]);

  return connected;
}
