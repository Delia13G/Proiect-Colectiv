import { defineStore } from 'pinia';
import { ref, computed } from 'vue';

export interface Match {
  id: number;
  name: string;
  image: string;
  online?: boolean;
}

export interface Chat {
  id: number;
  name: string;
  message: string;
  image: string;
  unread: boolean;
  online?: boolean;
  timestamp?: string | Date;
  isTyping?: boolean;
  messageType?: 'text' | 'image' | 'audio';
  isMine?: boolean;
  status?: 'sent' | 'delivered' | 'read';
  isPinned?: boolean;
}

const parseSafeTimestamp = (value?: string | Date): number => {
  if (!value) return 0;
  const ms = value instanceof Date ? value.getTime() : Date.parse(value);
  return Number.isFinite(ms) ? ms : 0;
};

export const useDatingStore = defineStore('dating', () => {
  const likesCount = ref<number>(0);
  const matches = ref<Match[]>([]);
  const chats = ref<Chat[]>([]);
  const isLoading = ref<boolean>(false);
  const error = ref<string | null>(null);
  const deletingChatIds = ref<Set<number>>(new Set());

  let fetchRequestSeq = 0;

  const sortedChats = computed(() =>
    [...chats.value].sort((a, b) => {
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
      if (a.unread !== b.unread) return a.unread ? -1 : 1;
      return parseSafeTimestamp(b.timestamp) - parseSafeTimestamp(a.timestamp);
    })
  );

  const unreadChatsCount = computed(() => chats.value.filter((c) => c.unread).length);

  const fetchSidebarData = async (force = false) => {
    if (!force && (isLoading.value || (matches.value.length > 0 && chats.value.length > 0))) {
      return;
    }

    const seq = ++fetchRequestSeq;
    isLoading.value = true;
    error.value = null;

    try {
      await new Promise((resolve) => setTimeout(resolve, 400));
      if (seq !== fetchRequestSeq) return;

      likesCount.value = 14;
      matches.value = [
        { id: 1, name: 'Elena', image: 'https://i.pravatar.cc/150?img=1', online: true },
        { id: 2, name: 'Ioana', image: 'https://i.pravatar.cc/150?img=5', online: false },
        { id: 3, name: 'Maria', image: 'https://i.pravatar.cc/150?img=9', online: true },
      ];
      chats.value = [
        {
          id: 1,
          name: 'Diana',
          message: 'I will call you later.',
          image: 'https://i.pravatar.cc/150?img=12',
          unread: true,
          timestamp: new Date(),
          isPinned: true,
        },
        {
          id: 2,
          name: 'Andreea',
          message: "Can't wait!",
          image: 'https://i.pravatar.cc/150?img=16',
          unread: false,
          timestamp: new Date(Date.now() - 3_600_000),
          isMine: true,
          status: 'read',
        },
      ];
    } catch {
      if (seq !== fetchRequestSeq) return;
      error.value = 'Could not load dating sidebar data. Please try again.';
    } finally {
      if (seq === fetchRequestSeq) {
        isLoading.value = false;
      }
    }
  };

  const deleteChat = async (chatId: number): Promise<boolean> => {
    if (deletingChatIds.value.has(chatId)) return false;

    const existingIdx = chats.value.findIndex((c) => c.id === chatId);
    if (existingIdx === -1) return false;

    const snapshot = [...chats.value];
    const nextDeleting = new Set(deletingChatIds.value);
    nextDeleting.add(chatId);
    deletingChatIds.value = nextDeleting;
    error.value = null;

    chats.value = chats.value.filter((c) => c.id !== chatId);

    try {
      return true;
    } catch {
      chats.value = snapshot;
      error.value = 'Could not delete conversation. Please try again.';
      return false;
    } finally {
      const cleared = new Set(deletingChatIds.value);
      cleared.delete(chatId);
      deletingChatIds.value = cleared;
    }
  };

  const receiveNewMatch = (newMatch: Match) => {
    const existingIdx = matches.value.findIndex((m) => m.id === newMatch.id);
    if (existingIdx !== -1) {
      const updated = [...matches.value];
      updated[existingIdx] = newMatch;
      matches.value = updated;
      return;
    }
    matches.value = [newMatch, ...matches.value];
  };

  return {
    likesCount,
    matches,
    chats,
    isLoading,
    error,
    deletingChatIds,
    sortedChats,
    unreadChatsCount,
    fetchSidebarData,
    deleteChat,
    receiveNewMatch,
  };
});