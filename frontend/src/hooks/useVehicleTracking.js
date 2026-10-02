import { useEffect, useRef, useState, useCallback } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

const WS_URL = 'http://localhost:8080/ws/tracking';
const TOPIC = '/topic/vehicles';

/**
 * Custom Hook kết nối WebSocket STOMP tới backend.
 * Trả về:
 *  - vehicles: Map<vehicleId, { lat, lng, speedKmh, batteryPercent, timestamp }>
 *  - isConnected: boolean
 */
export function useVehicleTracking() {
  const [vehicles, setVehicles] = useState(new Map());
  const [isConnected, setIsConnected] = useState(false);
  const clientRef = useRef(null);

  const handleMessage = useCallback((stompMessage) => {
    try {
      const data = JSON.parse(stompMessage.body);
      const { vehicleId, latitude, longitude, speedKmh, batteryPercent, timestamp } = data;

      setVehicles((prev) => {
        const next = new Map(prev);
        next.set(vehicleId, { lat: latitude, lng: longitude, speedKmh, batteryPercent, timestamp });
        return next;
      });
    } catch (e) {
      console.error('[Tracking] Lỗi parse message:', e);
    }
  }, []);

  useEffect(() => {
    const client = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 3000,
      onConnect: () => {
        setIsConnected(true);
        console.log('[Tracking] WebSocket đã kết nối');
        client.subscribe(TOPIC, handleMessage);
      },
      onDisconnect: () => {
        setIsConnected(false);
        console.log('[Tracking] WebSocket ngắt kết nối');
      },
      onStompError: (frame) => {
        console.error('[Tracking] STOMP error:', frame);
      },
    });

    client.activate();
    clientRef.current = client;

    return () => {
      client.deactivate();
    };
  }, [handleMessage]);

  return { vehicles, isConnected };
}
