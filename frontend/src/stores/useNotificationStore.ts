import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import {
  mapNotificationDto,
  notificationService,
  type NotificationItem,
  type UnreadCountsByLens,
} from '../services/notificationService';
import type { ChatLens } from '../types/chat';

const ALL_LENSES: readonly ChatLens[] = ['PRO', 'SOCIAL', 'DATE'] as const;

const createZeroCounts = (): UnreadCountsByLens => ({
  PRO: 0,
  SOCIAL: 0,
  DATE: 0,
});

export const useNotificationStore = defineStore('notification', () => {
  const unreadByLens = ref<UnreadCountsByLens>(createZeroCounts());
  const items = ref<NotificationItem[]>([]);
  const isLoadingList = ref(false);
  const hasLoadedList = ref(false);

  const totalUnread = computed(
    () =>
      unreadByLens.value.PRO +
      unreadByLens.value.SOCIAL +
      unreadByLens.value.DATE
  );

  const fetchUnreadCounts = async (): Promise<void> => {
    if (typeof localStorage === 'undefined' || !localStorage.getItem('token')) return;
    try {
      unreadByLens.value = await notificationService.getUnreadCounts();
    } catch {
      // Ignore transient network errors
    }
  };

  const fetchNotifications = async (size = 25): Promise<void> => {
    if (typeof localStorage === 'undefined' || !localStorage.getItem('token')) return;
    isLoadingList.value = true;
    try {
      items.value = await notificationService.list({ page: 0, size });
      hasLoadedList.value = true;
    } catch {
      // Keep previous list on transient failure
    } finally {
      isLoadingList.value = false;
    }
  };

  const markAsRead = async (notificationId: number): Promise<void> => {
    const target = items.value.find((n) => n.id === notificationId);
    if (target && target.isRead) return;

    if (target) {
      target.isRead = true;
      if (unreadByLens.value[target.lens] > 0) {
        unreadByLens.value[target.lens] -= 1;
      }
    }

    try {
      await notificationService.markRead(notificationId);
    } catch {
      void fetchUnreadCounts();
    }
  };

  const markAllRead = async (): Promise<void> => {
    const lensesWithUnread = ALL_LENSES.filter((lens) => unreadByLens.value[lens] > 0);
    if (lensesWithUnread.length === 0) return;

    const prevCounts = { ...unreadByLens.value };
    unreadByLens.value = createZeroCounts();
    items.value.forEach((n) => {
      n.isRead = true;
    });

    try {
      await Promise.all(lensesWithUnread.map((lens) => notificationService.markLensRead(lens)));
    } catch {
      unreadByLens.value = prevCounts;
      void fetchUnreadCounts();
    }
  };

  const handleRealtimeNotification = (payload: unknown): void => {
    if (payload && typeof payload === 'object' && 'id' in payload && 'title' in payload) {
      const mapped = mapNotificationDto(payload as Parameters<typeof mapNotificationDto>[0]);
      if (!items.value.some((existing) => existing.id === mapped.id)) {
        items.value = [mapped, ...items.value].slice(0, 50);
      }
      if (!mapped.isRead) {
        unreadByLens.value[mapped.lens] = (unreadByLens.value[mapped.lens] ?? 0) + 1;
      }
      return;
    }
    void fetchUnreadCounts();
  };

  const resetState = (): void => {
    unreadByLens.value = createZeroCounts();
    items.value = [];
    isLoadingList.value = false;
    hasLoadedList.value = false;
  };

  return {
    unreadByLens,
    items,
    isLoadingList,
    hasLoadedList,
    totalUnread,
    fetchUnreadCounts,
    fetchNotifications,
    markAsRead,
    markAllRead,
    handleRealtimeNotification,
    resetState,
  };
});