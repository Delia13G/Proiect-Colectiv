import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { getApiErrorMessage } from '../services/api';
import { socialService, type BackendSocialSquadDto } from '../services/socialService';
import { useChatStore } from './useChatStore';
import { useSocialExploreStore } from './useSocialExploreStore';
import { foldText } from '../utils/text';

export interface Squad {
  id: number;
  name: string;
  image: string;
  membersCount: number;
  isJoined: boolean;
  hasActivity?: boolean;
  description?: string;
  category?: 'Academic' | 'Tech' | 'Hobbies' | 'Sports';
  tags?: string[];
  chatRoomId?: number | null;
}

export interface SocialChat {
  id: number;
  name: string;
  message: string;
  avatar: string;
  active: boolean;
  timestamp?: string | Date;
  unreadCount?: number;
  isTyping?: boolean;
  messageType?: 'text' | 'image' | 'audio' | 'file';
  hasMention?: boolean;
  isMuted?: boolean;
  isPinned?: boolean;
  isGroup?: boolean;
}

export interface CreateSquadPayload {
  name: string;
  description: string;
  category: 'Academic' | 'Tech' | 'Hobbies' | 'Sports';
  tags?: string[];
}

const MAX_SQUAD_NAME_LENGTH = 60;
const MAX_SQUAD_DESC_LENGTH = 300;
const MAX_SQUAD_TAGS = 8;

const VALID_CATEGORIES = new Set<Squad['category']>([
  'Academic',
  'Tech',
  'Hobbies',
  'Sports',
]);

const parseSafeTimestamp = (value?: string | number | Date | null): number => {
  if (value === null || value === undefined || value === '') return 0;
  const ms = value instanceof Date ? value.getTime() : new Date(value).getTime();
  return Number.isFinite(ms) ? ms : 0;
};

const sanitizeSquadTags = (tags?: readonly string[]): string[] => {
  if (!tags || tags.length === 0) return [];
  const seen = new Set<string>();
  const result: string[] = [];

  for (const raw of tags) {
    const cleaned = raw.trim().replace(/\s+/g, ' ').slice(0, 28);
    if (!cleaned) continue;
    const key = foldText(cleaned);
    if (seen.has(key)) continue;
    seen.add(key);
    result.push(cleaned);
    if (result.length >= MAX_SQUAD_TAGS) break;
  }

  return result;
};

const mapBackendSquad = (dto: BackendSocialSquadDto): Squad => {
  const normalizedCat = VALID_CATEGORIES.has(dto.category as Squad['category'])
    ? (dto.category as Squad['category'])
    : 'Hobbies';

  return {
    id: dto.id,
    name: dto.name,
    image: dto.imageUrl ?? '',
    membersCount: Number(dto.memberCount ?? 0),
    isJoined: Boolean(dto.isJoined),
    hasActivity: Boolean(dto.chatRoomId),
    description: dto.description ?? '',
    category: normalizedCat,
    tags: dto.tags ?? [],
    chatRoomId: dto.chatRoomId ?? null,
  };
};

export const useSocialStore = defineStore('social', () => {
  const chatStore = useChatStore();
  const socialExploreStore = useSocialExploreStore();

  const squads = ref<Squad[]>([]);
  const isLoading = ref<boolean>(false);
  const hasLoaded = ref<boolean>(false);
  const error = ref<string | null>(null);

  let fetchRequestSeq = 0;
  let inFlightFetch: Promise<void> | null = null;

  const connectionStatus = computed(() =>
    chatStore.connectionStatus === 'reconnecting'
      ? ('connecting' as const)
      : chatStore.connectionStatus
  );

  const chats = computed<SocialChat[]>(() =>
    chatStore.getChats('SOCIAL').map((c) => {
      const msgType =
        c.lastMessageKind === 'image' ||
        c.lastMessageKind === 'audio' ||
        c.lastMessageKind === 'file'
          ? c.lastMessageKind
          : 'text';

      return {
        id: Number(c.id),
        name: c.name,
        message: c.message ?? '',
        avatar: c.avatarUrl ?? '',
        active: c.status === 'online',
        timestamp: c.lastMessageAt ? new Date(c.lastMessageAt) : undefined,
        unreadCount: c.unread,
        isTyping: Boolean(c.isTyping),
        messageType: msgType,
        isMuted: Boolean(c.isMuted),
        isPinned: Boolean(c.isPinned),
        isGroup: Boolean(c.isGroup),
      };
    })
  );

  const sortedChats = computed(() =>
    [...chats.value].sort((a, b) => {
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
      if (a.hasMention !== b.hasMention) return a.hasMention ? -1 : 1;

      const aHasUnread = (a.unreadCount ?? 0) > 0 && !a.isMuted;
      const bHasUnread = (b.unreadCount ?? 0) > 0 && !b.isMuted;
      if (aHasUnread !== bHasUnread) return aHasUnread ? -1 : 1;

      if (a.active !== b.active) return a.active ? -1 : 1;

      return parseSafeTimestamp(b.timestamp) - parseSafeTimestamp(a.timestamp);
    })
  );

  const activeFriendsCount = computed(() => chats.value.filter((c) => c.active).length);

  const fetchSocialData = async (force = false): Promise<void> => {
    if (!force && hasLoaded.value) return;
    if (!force && inFlightFetch) return inFlightFetch;

    const seq = ++fetchRequestSeq;
    isLoading.value = true;
    error.value = null;

    const run = (async () => {
      try {
        const [squadDtos] = await Promise.all([
          socialService.getSquads(),
          chatStore.fetchChats('SOCIAL', force),
          socialExploreStore.fetchProfiles(force),
        ]);
        if (seq !== fetchRequestSeq) return;

        squads.value = squadDtos.map(mapBackendSquad);
        hasLoaded.value = true;
      } catch (err) {
        if (seq !== fetchRequestSeq) return;
        error.value = getApiErrorMessage(
          err,
          'Could not load social data. Please try again.'
        );
      } finally {
        if (seq === fetchRequestSeq) {
          isLoading.value = false;
          inFlightFetch = null;
        }
      }
    })();

    inFlightFetch = run;
    return run;
  };

  const toggleMute = (chatId: number) => {
    void chatStore.toggleMute('SOCIAL', chatId);
  };

  const joinSquad = async (squadId: number) => {
    const squad = squads.value.find((s) => s.id === squadId);
    if (!squad || squad.isJoined) return;

    squad.isJoined = true;
    squad.membersCount = Math.max(1, squad.membersCount + 1);
    try {
      await socialService.joinSquad(squadId);
      void chatStore.fetchChats('SOCIAL', true);
    } catch (err) {
      squad.isJoined = false;
      squad.membersCount = Math.max(0, squad.membersCount - 1);
      error.value = getApiErrorMessage(err, 'Could not join group.');
    }
  };

  const leaveSquad = async (squadId: number) => {
    const squad = squads.value.find((s) => s.id === squadId);
    if (!squad || !squad.isJoined) return;

    squad.isJoined = false;
    squad.membersCount = Math.max(0, squad.membersCount - 1);
    try {
      await socialService.leaveSquad(squadId);
      void chatStore.fetchChats('SOCIAL', true);
    } catch (err) {
      squad.isJoined = true;
      squad.membersCount = Math.max(1, squad.membersCount + 1);
      error.value = getApiErrorMessage(err, 'Could not leave group.');
    }
  };

  const createSquad = async (payload: CreateSquadPayload): Promise<Squad | null> => {
    const cleanName = payload.name
      .trim()
      .replace(/\s+/g, ' ')
      .slice(0, MAX_SQUAD_NAME_LENGTH);
    if (!cleanName) {
      throw new Error('Squad name is required.');
    }

    const cleanDescription = payload.description.trim().slice(0, MAX_SQUAD_DESC_LENGTH);
    const sanitizedTags = sanitizeSquadTags(payload.tags);

    const createdDto = await socialService.createSquad({
      name: cleanName,
      description: cleanDescription,
      category: payload.category,
      tags: sanitizedTags.length > 0 ? sanitizedTags : [payload.category, 'Cluj'],
    });

    const mapped = mapBackendSquad(createdDto);
    squads.value = [mapped, ...squads.value];
    void chatStore.fetchChats('SOCIAL', true);
    return mapped;
  };

  const resetState = () => {
    fetchRequestSeq += 1;
    inFlightFetch = null;
    squads.value = [];
    isLoading.value = false;
    hasLoaded.value = false;
    error.value = null;
  };

  return {
    squads,
    chats,
    isLoading,
    hasLoaded,
    error,
    connectionStatus,
    sortedChats,
    activeFriendsCount,
    fetchSocialData,
    toggleMute,
    joinSquad,
    leaveSquad,
    createSquad,
    resetState,
  };
});