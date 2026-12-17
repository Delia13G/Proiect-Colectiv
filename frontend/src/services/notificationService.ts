import api from './api';
import { normalizeLens } from '../utils/lensTheme';
import type { ChatLens } from '../types/chat';

export interface NotificationItem {
  id: number;
  lens: ChatLens;
  type: string;
  title: string;
  body: string;
  referenceId: string | null;
  isRead: boolean;
  createdAt: string;
}

export type UnreadCountsByLens = Record<ChatLens, number>;

interface RawNotificationDto {
  id: number;
  lens: string;
  type: string;
  title: string;
  body: string;
  referenceId?: string | null;
  isRead?: boolean;
  read?: boolean;
  createdAt: string;
}

interface RawUnreadResponse {
  PRO?: number;
  SOCIAL?: number;
  DATE?: number;
  pro?: number;
  social?: number;
  date?: number;
  byLens?: Partial<Record<string, number>>;
}

const toSafeCount = (value: unknown): number =>
  typeof value === 'number' && Number.isFinite(value) && value > 0
    ? Math.floor(value)
    : 0;

export const normalizeUnreadCounts = (raw?: RawUnreadResponse | null): UnreadCountsByLens => ({
  PRO: toSafeCount(raw?.PRO ?? raw?.pro ?? raw?.byLens?.PRO ?? raw?.byLens?.pro),
  SOCIAL: toSafeCount(raw?.SOCIAL ?? raw?.social ?? raw?.byLens?.SOCIAL ?? raw?.byLens?.social),
  DATE: toSafeCount(raw?.DATE ?? raw?.date ?? raw?.byLens?.DATE ?? raw?.byLens?.date),
});

export const mapNotificationDto = (raw: RawNotificationDto): NotificationItem => ({
  id: raw.id,
  lens: normalizeLens(raw.lens),
  type: raw.type ?? 'GENERAL',
  title: raw.title ?? '',
  body: raw.body ?? '',
  referenceId: raw.referenceId ?? null,
  isRead: Boolean(raw.isRead ?? raw.read),
  createdAt: raw.createdAt ?? new Date().toISOString(),
});

export const notificationService = {
  async getUnreadCounts(): Promise<UnreadCountsByLens> {
    const { data } = await api.get<RawUnreadResponse>('/api/notifications/unread');
    return normalizeUnreadCounts(data);
  },

  async list(params?: {
    lens?: ChatLens;
    unreadOnly?: boolean;
    page?: number;
    size?: number;
  }): Promise<NotificationItem[]> {
    const query: Record<string, string | number | boolean> = {
      page: params?.page ?? 0,
      size: params?.size ?? 25,
    };
    if (params?.lens) query.lens = params.lens;
    if (params?.unreadOnly !== undefined) query.unreadOnly = params.unreadOnly;

    const { data } = await api.get<{ items?: RawNotificationDto[] }>('/api/notifications', {
      params: query,
    });
    return Array.isArray(data?.items) ? data.items.map(mapNotificationDto) : [];
  },

  async markRead(id: number): Promise<NotificationItem> {
    const { data } = await api.put<RawNotificationDto>(
      `/api/notifications/${encodeURIComponent(String(id))}/read`
    );
    return mapNotificationDto(data);
  },

  async markLensRead(lens: ChatLens): Promise<UnreadCountsByLens> {
    const { data } = await api.post<RawUnreadResponse>(
      `/api/notifications/mark-read/${encodeURIComponent(lens)}`
    );
    return normalizeUnreadCounts(data);
  },
};