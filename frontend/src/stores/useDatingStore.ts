import { defineStore } from 'pinia';
import { ref, computed } from 'vue';

export interface Match {
  id: number;
  name: string;
  image: string;
  online?: boolean;
}

export interface LikedProfile {
  id: number;
  name: string;
  age: number;
  image: string;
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
  const likedProfiles = ref<LikedProfile[]>([]);
  const matches = ref<Match[]>([]);
  const chats = ref<Chat[]>([]);
  const isLoading = ref<boolean>(false);
  const hasLoaded = ref<boolean>(false);
  const error = ref<string | null>(null);
  const deletingChatIds = ref<Set<number>>(new Set());
  const newMatchSeq = ref<number>(0);

  let fetchRequestSeq = 0;

  const likesCount = computed(() => likedProfiles.value.length);

  const sortedChats = computed(() =>
    [...chats.value].sort((a, b) => {
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
      if (a.unread !== b.unread) return a.unread ? -1 : 1;
      return parseSafeTimestamp(b.timestamp) - parseSafeTimestamp(a.timestamp);
    })
  );

  const unreadChatsCount = computed(() => chats.value.filter((c) => c.unread).length);

  const isDeletingChat = (chatId: number): boolean => deletingChatIds.value.has(chatId);

  const fetchSidebarData = async (force = false) => {
    if (!force && (isLoading.value || hasLoaded.value)) {
      return;
    }

    const seq = ++fetchRequestSeq;
    isLoading.value = true;
    error.value = null;

    try {
      await new Promise((resolve) => setTimeout(resolve, 400));
      if (seq !== fetchRequestSeq) return;

      likedProfiles.value = [
        {
          id: 301,
          name: 'Elena',
          age: 21,
          image: 'https://images.unsplash.com/photo-1531123897727-8f129e1688ce?w=300',
        },
        {
          id: 302,
          name: 'Alexandra',
          age: 23,
          image: 'https://images.unsplash.com/photo-1517841905240-472988babdf9?w=300',
        },
      ];

      matches.value = [
        { id: 101, name: 'Elena', image: 'https://i.pravatar.cc/150?img=1', online: true },
        { id: 102, name: 'Ioana', image: 'https://i.pravatar.cc/150?img=5', online: false },
        { id: 103, name: 'Maria', image: 'https://i.pravatar.cc/150?img=9', online: true },
      ];

      chats.value = [
        {
          id: 201,
          name: 'Diana',
          message: 'I will call you later.',
          image: 'https://i.pravatar.cc/150?img=12',
          unread: true,
          online: true,
          timestamp: new Date(),
          isPinned: true,
        },
        {
          id: 202,
          name: 'Andreea',
          message: "Can't wait!",
          image: 'https://i.pravatar.cc/150?img=16',
          unread: false,
          online: false,
          timestamp: new Date(Date.now() - 3_600_000),
          isMine: true,
          status: 'read',
        },
      ];

      hasLoaded.value = true;
    } catch {
      if (seq !== fetchRequestSeq) return;
      error.value = 'Could not load dating sidebar data. Please try again.';
    } finally {
      if (seq === fetchRequestSeq) {
        isLoading.value = false;
      }
    }
  };

  const markChatAsRead = (chatId: number) => {
    const target = chats.value.find((c) => c.id === chatId);
    if (target && target.unread) {
      target.unread = false;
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
    newMatchSeq.value += 1;
  };

  const likeBack = (profileId: number): Match | null => {
    const target = likedProfiles.value.find((item) => item.id === profileId);
    if (!target) return null;

    likedProfiles.value = likedProfiles.value.filter((item) => item.id !== profileId);

    const createdMatch: Match = {
      id: target.id,
      name: target.name,
      image: target.image,
      online: true,
    };
    receiveNewMatch(createdMatch);
    return createdMatch;
  };

  return {
    likedProfiles,
    likesCount,
    matches,
    chats,
    isLoading,
    hasLoaded,
    error,
    deletingChatIds,
    newMatchSeq,
    sortedChats,
    unreadChatsCount,
    isDeletingChat,
    fetchSidebarData,
    markChatAsRead,
    deleteChat,
    receiveNewMatch,
    likeBack,
  };
});