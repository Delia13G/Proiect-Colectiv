import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { getApiErrorMessage } from '../services/api';
import {
  datingService,
  type BackendDatingMatchDto,
  type BackendDatingPreferencesDto,
  type BackendDatingProfileDto,
  type BackendSwipeResultDto,
  type DatingExploreParams,
  type SwipeDirection,
} from '../services/datingService';
import { useChatStore } from './useChatStore';
import type { DatingProfile } from '../components/dating/ProfileCard.vue';

export interface Match {
  id: number;
  userId: number;
  name: string;
  image: string;
  online?: boolean;
  chatRoomId?: number | null;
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

const parseSafeTimestamp = (value?: string | number | Date | null): number => {
  if (value === null || value === undefined || value === '') return 0;
  const ms = value instanceof Date ? value.getTime() : new Date(value).getTime();
  return Number.isFinite(ms) ? ms : 0;
};

const resolveProfileDisplayName = (dto: BackendDatingProfileDto): string => {
  const full = [dto.firstName, dto.lastName]
    .filter((p): p is string => Boolean(p && p.trim()))
    .join(' ')
    .trim();
  return full || dto.username;
};

const resolveCoverPhoto = (dto: BackendDatingProfileDto): string =>
  dto.photos?.[0]?.url || dto.avatarUrl || '';

const mapToDiscoveryProfile = (dto: BackendDatingProfileDto): DatingProfile => {
  const photoUrls =
    dto.photos && dto.photos.length > 0
      ? dto.photos.map((p) => p.url)
      : dto.avatarUrl
        ? [dto.avatarUrl]
        : [];

  return {
    id: dto.id,
    name: resolveProfileDisplayName(dto),
    age: dto.age ?? 22,
    university: dto.university ?? '',
    occupation: dto.vibe ?? dto.city ?? '',
    distance: Math.round(dto.distanceKm ?? 0),
    bio: dto.bio ?? '',
    interests: dto.interests ?? [],
    photos: photoUrls,
    verifiedStudent: Boolean(dto.isVerifiedStudent),
    recentlyActive: (dto.presenceStatus ?? '').toUpperCase() === 'ONLINE',
  };
};

const mapToMatch = (dto: BackendDatingMatchDto): Match => ({
  id: dto.id,
  userId: dto.profile.id,
  name: resolveProfileDisplayName(dto.profile),
  image: resolveCoverPhoto(dto.profile),
  online: (dto.profile.presenceStatus ?? '').toUpperCase() === 'ONLINE',
  chatRoomId: dto.chatRoomId ?? null,
});

const mapToLikedProfile = (dto: BackendDatingProfileDto): LikedProfile => ({
  id: dto.id,
  name: resolveProfileDisplayName(dto),
  age: dto.age ?? 22,
  image: resolveCoverPhoto(dto),
});

export const useDatingStore = defineStore('dating', () => {
  const chatStore = useChatStore();

  const discoveryProfiles = ref<DatingProfile[]>([]);
  const preferences = ref<BackendDatingPreferencesDto | null>(null);
  const likedProfiles = ref<LikedProfile[]>([]);
  const matches = ref<Match[]>([]);

  const isLoading = ref<boolean>(false);
  const isLoadingDiscovery = ref<boolean>(false);
  const hasLoaded = ref<boolean>(false);
  const error = ref<string | null>(null);
  const discoveryError = ref<string | null>(null);
  const deletingChatIds = ref<Set<number>>(new Set());
  const newMatchSeq = ref<number>(0);

  let fetchRequestSeq = 0;
  let discoverySeq = 0;

  const likesCount = computed(() => likedProfiles.value.length);

  const chats = computed<Chat[]>(() =>
    chatStore.getChats('DATE').map((c) => {
      const msgType =
        c.lastMessageKind === 'image' || c.lastMessageKind === 'audio'
          ? c.lastMessageKind
          : 'text';
      const status =
        c.deliveryStatus === 'sent' ||
        c.deliveryStatus === 'delivered' ||
        c.deliveryStatus === 'read'
          ? c.deliveryStatus
          : undefined;

      return {
        id: Number(c.id),
        name: c.name,
        message: c.message ?? '',
        image: c.avatarUrl ?? '',
        unread: c.unread > 0,
        online: c.status === 'online',
        timestamp: c.lastMessageAt ? new Date(c.lastMessageAt) : undefined,
        isTyping: Boolean(c.isTyping),
        messageType: msgType,
        isMine: Boolean(c.isLastMessageMine),
        status,
        isPinned: Boolean(c.isPinned),
      };
    })
  );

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
      const [likesDtos, matchDtos] = await Promise.all([
        datingService.getLikesReceived(),
        datingService.getMatches(),
        chatStore.fetchChats('DATE', force),
      ]);
      if (seq !== fetchRequestSeq) return;

      likedProfiles.value = likesDtos.map(mapToLikedProfile);
      matches.value = matchDtos.map(mapToMatch);
      hasLoaded.value = true;
    } catch (err) {
      if (seq !== fetchRequestSeq) return;
      error.value = getApiErrorMessage(
        err,
        'Could not load dating sidebar data. Please try again.'
      );
    } finally {
      if (seq === fetchRequestSeq) {
        isLoading.value = false;
      }
    }
  };

  const loadPreferences = async (): Promise<BackendDatingPreferencesDto | null> => {
    try {
      const prefs = await datingService.getPreferences();
      preferences.value = prefs;
      return prefs;
    } catch {
      return preferences.value;
    }
  };

  const savePreferences = async (
    next: BackendDatingPreferencesDto
  ): Promise<BackendDatingPreferencesDto | null> => {
    try {
      const saved = await datingService.updatePreferences(next);
      preferences.value = saved;
      return saved;
    } catch (err) {
      discoveryError.value = getApiErrorMessage(err, 'Could not update dating preferences.');
      return null;
    }
  };

  const fetchDiscovery = async (params?: DatingExploreParams): Promise<DatingProfile[]> => {
    const seq = ++discoverySeq;
    isLoadingDiscovery.value = true;
    discoveryError.value = null;

    try {
      const dtos = await datingService.explore(params);
      if (seq !== discoverySeq) return discoveryProfiles.value;
      const mapped = dtos.map(mapToDiscoveryProfile);
      discoveryProfiles.value = mapped;
      return mapped;
    } catch (err) {
      if (seq !== discoverySeq) return discoveryProfiles.value;
      discoveryError.value = getApiErrorMessage(
        err,
        'Could not load dating profiles right now.'
      );
      return discoveryProfiles.value;
    } finally {
      if (seq === discoverySeq) {
        isLoadingDiscovery.value = false;
      }
    }
  };

  const swipe = async (
    targetUserId: number,
    direction: SwipeDirection
  ): Promise<BackendSwipeResultDto> => {
    const result = await datingService.swipe(targetUserId, direction);
    if (result.matched) {
      void fetchSidebarData(true);
      newMatchSeq.value += 1;
    }
    return result;
  };

  const markChatAsRead = (chatId: number) => {
    chatStore.markChatAsRead('DATE', chatId);
  };

  const deleteChat = async (chatId: number): Promise<boolean> => {
    if (deletingChatIds.value.has(chatId)) return false;

    const nextDeleting = new Set(deletingChatIds.value);
    nextDeleting.add(chatId);
    deletingChatIds.value = nextDeleting;
    error.value = null;

    try {
      const matched = matches.value.find((m) => m.chatRoomId === chatId);
      if (matched) {
        await datingService.unmatch(matched.id);
        matches.value = matches.value.filter((m) => m.id !== matched.id);
      }
      await chatStore.clearChat('DATE', chatId);
      return true;
    } catch (err) {
      error.value = getApiErrorMessage(
        err,
        'Could not remove conversation. Please try again.'
      );
      return false;
    } finally {
      const cleared = new Set(deletingChatIds.value);
      cleared.delete(chatId);
      deletingChatIds.value = cleared;
    }
  };

  const receiveNewMatch = (newMatch: Match) => {
    const existingIdx = matches.value.findIndex(
      (m) => m.id === newMatch.id || m.userId === newMatch.userId
    );
    if (existingIdx !== -1) {
      const updated = [...matches.value];
      updated[existingIdx] = newMatch;
      matches.value = updated;
      return;
    }
    matches.value = [newMatch, ...matches.value];
    newMatchSeq.value += 1;
  };

  const likeBack = async (profileId: number): Promise<Match | null> => {
    const target = likedProfiles.value.find((item) => item.id === profileId);
    if (!target) return null;

    try {
      const result = await datingService.swipe(profileId, 'LIKE');
      likedProfiles.value = likedProfiles.value.filter((item) => item.id !== profileId);

      const createdMatch: Match = {
        id: result.matchId ?? target.id,
        userId: target.id,
        name: target.name,
        image: target.image,
        online: true,
        chatRoomId: result.chatId ?? null,
      };
      receiveNewMatch(createdMatch);
      void chatStore.fetchChats('DATE', true);
      return createdMatch;
    } catch (err) {
      error.value = getApiErrorMessage(err, 'Could not complete like back.');
      return null;
    }
  };

  const resetState = () => {
    fetchRequestSeq += 1;
    discoverySeq += 1;
    discoveryProfiles.value = [];
    preferences.value = null;
    likedProfiles.value = [];
    matches.value = [];
    isLoading.value = false;
    isLoadingDiscovery.value = false;
    hasLoaded.value = false;
    error.value = null;
    discoveryError.value = null;
    deletingChatIds.value = new Set();
  };

  return {
    discoveryProfiles,
    preferences,
    likedProfiles,
    likesCount,
    matches,
    chats,
    isLoading,
    isLoadingDiscovery,
    hasLoaded,
    error,
    discoveryError,
    deletingChatIds,
    newMatchSeq,
    sortedChats,
    unreadChatsCount,
    isDeletingChat,
    fetchSidebarData,
    loadPreferences,
    savePreferences,
    fetchDiscovery,
    swipe,
    markChatAsRead,
    deleteChat,
    receiveNewMatch,
    likeBack,
    resetState,
  };
});