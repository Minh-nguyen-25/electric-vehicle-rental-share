import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { refreshIfExpiringSoon } from './api';

const BASE_WS_URL = import.meta.env.VITE_WS_URL || 'http://localhost:8080';

let client = null;
let connecting = false;
const subscriptions = {};
const userSubscriptions = {};
// Danh sách callbacks chờ connect xong sẽ chạy
const pendingCallbacks = [];

const getToken = () => localStorage.getItem('evrent_token') || '';

// Gọi tất cả callbacks đang chờ khi connected
function flushPendingCallbacks() {
  while (pendingCallbacks.length > 0) {
    const cb = pendingCallbacks.shift();
    try { cb(); } catch (e) { console.error('[STOMP] Pending callback error', e); }
  }
}

export const stompService = {
  connect(onConnected, onError) {
    // Nếu đã kết nối, gọi callback ngay lập tức
    if (client && client.connected) {
      onConnected?.();
      return;
    }

    // Nếu đang trong quá trình kết nối, đưa callback vào hàng chờ
    if (connecting) {
      if (onConnected) pendingCallbacks.push(onConnected);
      return;
    }

    connecting = true;
    if (onConnected) pendingCallbacks.push(onConnected);

    client = new Client({
      webSocketFactory: () => new SockJS(`${BASE_WS_URL}/ws/chat`),
      connectHeaders: {
        Authorization: `Bearer ${getToken()}`,
      },
      // Access token sống 30 phút: làm mới và gắn token hiện tại trước mỗi lần (re)connect
      beforeConnect: async () => {
        await refreshIfExpiringSoon();
        client.connectHeaders = { Authorization: `Bearer ${getToken()}` };
      },
      reconnectDelay: 5000,
      onConnect: () => {
        console.log('[STOMP] Connected to /ws/chat');
        connecting = false;
        flushPendingCallbacks();
      },
      onStompError: (frame) => {
        console.error('[STOMP] Error:', frame);
        connecting = false;
        onError?.(frame);
      },
      onDisconnect: () => {
        console.log('[STOMP] Disconnected');
        connecting = false;
      },
    });

    client.activate();
  },

  subscribe(conversationId, callback) {
    if (subscriptions[conversationId]) return; // Đã subscribe rồi

    // Nếu chưa connected, xếp vào hàng chờ
    if (!client || !client.connected) {
      pendingCallbacks.push(() => this.subscribe(conversationId, callback));
      return;
    }

    const sub = client.subscribe(`/topic/chat/${conversationId}`, (message) => {
      try {
        const data = JSON.parse(message.body);
        callback(data);
      } catch (e) {
        console.error('[STOMP] Failed to parse message:', e);
      }
    });

    subscriptions[conversationId] = sub;
    console.log(`[STOMP] Subscribed to /topic/chat/${conversationId}`);
  },

  subscribeUserInbox(userId, callback) {
    if (userSubscriptions[userId]) return; // Đã subscribe rồi, bỏ qua

    // Nếu chưa connected, đưa vào hàng chờ
    if (!client || !client.connected) {
      pendingCallbacks.push(() => this.subscribeUserInbox(userId, callback));
      return;
    }

    const sub = client.subscribe(`/topic/user/${userId}/chat`, (message) => {
      try {
        const data = JSON.parse(message.body);
        callback(data);
      } catch (e) { console.warn("Ignoring malformed STOMP frame", e); }
    });

    userSubscriptions[userId] = sub;
    console.log(`[STOMP] Subscribed to inbox for user ${userId}`);
  },

  unsubscribe(conversationId) {
    if (subscriptions[conversationId]) {
      subscriptions[conversationId].unsubscribe();
      delete subscriptions[conversationId];
    }
  },

  unsubscribeUserInbox(userId) {
    if (userSubscriptions[userId]) {
      userSubscriptions[userId].unsubscribe();
      delete userSubscriptions[userId];
    }
  },

  disconnect() {
    Object.values(subscriptions).forEach(sub => sub.unsubscribe());
    Object.values(userSubscriptions).forEach(sub => sub.unsubscribe());
    Object.keys(subscriptions).forEach(key => delete subscriptions[key]);
    Object.keys(userSubscriptions).forEach(key => delete userSubscriptions[key]);
    if (client) {
      client.deactivate();
      client = null;
    }
  },

  isConnected() {
    return client?.connected ?? false;
  },
};
