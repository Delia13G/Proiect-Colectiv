import { resolveWsUrl } from './api';
import type { ChatConnectionStatus, ChatLens } from '../types/chat';

export interface RealtimeEventEnvelope<T = unknown> {
  eventType: string;
  lens: ChatLens | null;
  chatId: number | null;
  timestamp: string;
  payload: T;
}

export interface ChatSocketHandlers {
  getToken: () => string | null | undefined;
  onStatusChange: (status: ChatConnectionStatus) => void;
  onEvent: (envelope: RealtimeEventEnvelope) => void;
}

const HEARTBEAT_INTERVAL_MS = 25_000;
const BASE_RECONNECT_DELAY_MS = 1_500;
const MAX_RECONNECT_DELAY_MS = 20_000;

export class ChatSocketClient {
  private socket: WebSocket | null = null;
  private handlers: ChatSocketHandlers;
  private shouldReconnect = false;
  private reconnectAttempts = 0;
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private heartbeatTimer: ReturnType<typeof setInterval> | null = null;

  constructor(handlers: ChatSocketHandlers) {
    this.handlers = handlers;
  }

  connect(): void {
    if (typeof WebSocket === 'undefined') return;
    const token = this.handlers.getToken()?.trim();
    if (!token) return;

    if (
      this.socket &&
      (this.socket.readyState === WebSocket.OPEN ||
        this.socket.readyState === WebSocket.CONNECTING)
    ) {
      return;
    }

    this.shouldReconnect = true;
    this.clearReconnectTimer();

    const url = `${resolveWsUrl('/ws/chat')}?token=${encodeURIComponent(token)}`;
    const ws = new WebSocket(url);
    this.socket = ws;

    ws.onopen = () => {
      if (this.socket !== ws) return;
      this.reconnectAttempts = 0;
      this.handlers.onStatusChange('connected');
      this.startHeartbeat();
    };

    ws.onmessage = (event: MessageEvent) => {
      if (typeof event.data !== 'string' || !event.data.trim()) return;
      try {
        const parsed = JSON.parse(event.data) as RealtimeEventEnvelope;
        if (parsed && typeof parsed.eventType === 'string') {
          this.handlers.onEvent(parsed);
        }
      } catch {
        // Ignore malformed frames
      }
    };

    ws.onerror = () => {
      // onclose handles status update and reconnect
    };

    ws.onclose = (event: CloseEvent) => {
      if (this.socket !== ws) return;
      this.stopHeartbeat();
      this.socket = null;

      // 4401 = token invalid/expirat din ChatWebSocket.java
      if (event.code === 4401) {
        this.shouldReconnect = false;
        this.handlers.onStatusChange('offline');
        return;
      }

      if (!this.shouldReconnect) {
        this.handlers.onStatusChange('offline');
        return;
      }

      if (typeof navigator !== 'undefined' && navigator.onLine === false) {
        this.handlers.onStatusChange('offline');
        return;
      }

      this.handlers.onStatusChange('reconnecting');
      this.scheduleReconnect();
    };
  }

  disconnect(): void {
    this.shouldReconnect = false;
    this.clearReconnectTimer();
    this.stopHeartbeat();

    if (this.socket) {
      const ws = this.socket;
      this.socket = null;
      ws.onopen = null;
      ws.onmessage = null;
      ws.onerror = null;
      ws.onclose = null;
      if (
        ws.readyState === WebSocket.OPEN ||
        ws.readyState === WebSocket.CONNECTING
      ) {
        ws.close(1000, 'Client disconnected');
      }
    }

    this.handlers.onStatusChange('offline');
  }

  sendFrame(payload: Record<string, unknown>): boolean {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) {
      return false;
    }
    try {
      this.socket.send(JSON.stringify(payload));
      return true;
    } catch {
      return false;
    }
  }

  private startHeartbeat(): void {
    this.stopHeartbeat();
    this.heartbeatTimer = setInterval(() => {
      this.sendFrame({ type: 'PING' });
    }, HEARTBEAT_INTERVAL_MS);
  }

  private stopHeartbeat(): void {
    if (this.heartbeatTimer !== null) {
      clearInterval(this.heartbeatTimer);
      this.heartbeatTimer = null;
    }
  }

  private clearReconnectTimer(): void {
    if (this.reconnectTimer !== null) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
  }

  private scheduleReconnect(): void {
    this.clearReconnectTimer();
    const delay = Math.min(
      MAX_RECONNECT_DELAY_MS,
      BASE_RECONNECT_DELAY_MS * Math.pow(2, this.reconnectAttempts)
    );
    this.reconnectAttempts += 1;
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      if (this.shouldReconnect) {
        this.connect();
      }
    }, delay);
  }
}