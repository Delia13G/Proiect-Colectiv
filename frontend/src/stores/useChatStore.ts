import { defineStore } from 'pinia';
import { ref } from 'vue';
import { useChatDrafts } from '../composables/useChatDrafts';
import {
  chatService,
  type BackendChatContactDto,
  type BackendChatDetailDto,
  type BackendChatGroupDto,
  type BackendChatListItemDto,
  type BackendChatMessageDto,
  type BackendChatProfileDetailsDto,
  type SendMessageApiPayload,
} from '../services/chatService';
import { ChatSocketClient, type RealtimeEventEnvelope } from '../services/chatSocket';
import { mediaService } from '../services/mediaService';
import { normalizePresenceStatus } from '../utils/presence';
import { sanitizeSafeUrl } from '../utils/url';
import type {
  ChatCallControls,
  ChatCallMode,
  ChatConnectionStatus,
  ChatContact,
  ChatEditPayload,
  ChatEntityId,
  ChatGroupSubject,
  ChatLens,
  ChatListItem,
  ChatMediaItem,
  ChatMessage,
  ChatMessageAttachment,
  ChatMessagePreviewKind,
  ChatMessageStatus,
  ChatMessageType,
  ChatProfileDetails,
  ChatSendPayload,
  ChatSharedFileItem,
  ChatUser,
  CreateChatPayload,
} from '../types/chat';
import { useNotificationStore } from './useNotificationStore';

export type CallMode = ChatCallMode;

export interface ActiveCallRecord {
  chatKey: string;
  lens: ChatLens;
  type: CallMode;
  startedAt: number;
}

export interface SocialChatBridgeInput {
  id: number;
  name: string;
  message?: string;
  avatar?: string | null;
  active?: boolean;
  timestamp?: string | Date;
  unreadCount?: number;
  messageType?: 'text' | 'image' | 'audio' | 'file';
  isGroup?: boolean;
}

interface FailedMessageAttempt {
  lens: ChatLens;
  chatId: ChatEntityId;
  payload: ChatSendPayload;
  meta: { replyToId?: ChatEntityId };
}

const ALL_LENSES: readonly ChatLens[] = ['PRO', 'SOCIAL', 'DATE'] as const;

const toKey = (id: ChatEntityId): string => String(id);

const parseNumericId = (raw: ChatEntityId | null | undefined): number | null => {
  if (raw === null || raw === undefined) return null;
  if (typeof raw === 'number') {
    return Number.isInteger(raw) && raw > 0 ? raw : null;
  }
  const cleaned = raw.trim().replace(/^daily-q-/i, '');
  if (!/^\d+$/.test(cleaned)) return null;
  const parsed = Number(cleaned);
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null;
};

const formatDurationSeconds = (secs: number): string => {
  const safe = Number.isFinite(secs) && secs > 0 ? Math.floor(secs) : 0;
  const mins = Math.floor(safe / 60);
  const rem = safe % 60;
  return `${mins}:${rem < 10 ? '0' : ''}${rem}`;
};

const formatFileMeta = (fileName: string, fileSize?: number | string): string => {
  const ext = fileName.includes('.')
    ? (fileName.split('.').pop() ?? 'FILE').slice(0, 6).toUpperCase()
    : 'FILE';
  let sizeLabel = '';
  if (typeof fileSize === 'number' && Number.isFinite(fileSize) && fileSize >= 0) {
    sizeLabel =
      fileSize < 1024
        ? `${fileSize} B`
        : fileSize < 1024 * 1024
          ? `${(fileSize / 1024).toFixed(1)} KB`
          : `${(fileSize / (1024 * 1024)).toFixed(1)} MB`;
  } else if (typeof fileSize === 'string') {
    sizeLabel = fileSize.trim();
  }
  return sizeLabel ? `${ext} · ${sizeLabel}` : ext;
};

const normalizeMessageType = (raw?: string | null): ChatMessageType => {
  const value = raw?.trim().toLowerCase();
  if (
    value === 'text' ||
    value === 'image' ||
    value === 'audio' ||
    value === 'file' ||
    value === 'attachments'
  ) {
    return value;
  }
  return 'text';
};

const normalizeMessageStatus = (raw?: string | null): ChatMessageStatus => {
  const value = raw?.trim().toLowerCase();
  if (
    value === 'sending' ||
    value === 'sent' ||
    value === 'delivered' ||
    value === 'read' ||
    value === 'failed'
  ) {
    return value;
  }
  return 'sent';
};

const normalizePreviewKind = (raw?: string | null): ChatMessagePreviewKind => {
  const value = raw?.trim().toLowerCase();
  if (
    value === 'text' ||
    value === 'image' ||
    value === 'audio' ||
    value === 'file' ||
    value === 'video' ||
    value === 'call' ||
    value === 'missed-call'
  ) {
    return value;
  }
  return 'text';
};

const resolveMessagePreview = (
  msg: ChatMessage
): { message: string; kind: ChatMessagePreviewKind } => {
  if (msg.isDeleted) {
    return { message: 'This message was deleted', kind: 'text' };
  }

  const trimmedText = msg.text?.trim() ?? '';

  if (Array.isArray(msg.attachments) && msg.attachments.length > 0) {
    const imgCount = msg.attachments.filter((a) => a.kind === 'image').length;
    const allImages = imgCount === msg.attachments.length;
    const kind: ChatMessagePreviewKind = allImages ? 'image' : 'file';

    if (trimmedText) return { message: trimmedText, kind };
    if (msg.attachments.length === 1) {
      const first = msg.attachments[0];
      return {
        message: allImages ? 'Photo' : (first?.fileName || 'File attachment'),
        kind,
      };
    }
    return {
      message: allImages
        ? `${msg.attachments.length} photos`
        : `${msg.attachments.length} files`,
      kind,
    };
  }

  if (msg.type === 'image') {
    return { message: trimmedText || 'Photo', kind: 'image' };
  }
  if (msg.type === 'audio') {
    const dur =
      typeof msg.duration === 'number'
        ? formatDurationSeconds(msg.duration)
        : (msg.duration?.trim() || '0:00');
    return { message: `Voice message (${dur})`, kind: 'audio' };
  }
  if (msg.type === 'file') {
    return { message: trimmedText || msg.fileName || 'File attachment', kind: 'file' };
  }

  return { message: trimmedText, kind: 'text' };
};

const sanitizeUnreadCount = (value: number | undefined): number =>
  typeof value === 'number' && Number.isFinite(value) && value > 0
    ? Math.floor(value)
    : 0;

const formatShortDate = (iso: string | null | undefined): string | undefined => {
  if (!iso) return undefined;
  const parsed = new Date(iso);
  if (Number.isNaN(parsed.getTime())) return undefined;
  return parsed.toLocaleDateString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
};

const mapChatListItem = (dto: BackendChatListItemDto): ChatListItem => ({
  id: dto.id,
  name: dto.name,
  message: dto.message ?? (dto.isGroup ? 'No messages yet' : 'Start the conversation...'),
  lastMessageKind: normalizePreviewKind(dto.lastMessageKind),
  lastMessageSenderName: dto.lastMessageSenderName ?? null,
  lastMessageAt: dto.lastMessageAt ?? null,
  unread: sanitizeUnreadCount(dto.unread),
  avatarUrl: dto.avatarUrl ?? null,
  isGroup: Boolean(dto.isGroup),
  status: normalizePresenceStatus(dto.status),
  isPinned: Boolean(dto.isPinned),
  isMuted: Boolean(dto.isMuted),
  isLastMessageMine: Boolean(dto.isLastMessageMine),
  deliveryStatus: dto.deliveryStatus ? normalizeMessageStatus(dto.deliveryStatus) : undefined,
});

const mapContactDto = (dto: BackendChatContactDto): ChatContact => ({
  id: dto.id,
  name: dto.name,
  username: dto.username,
  avatarUrl: dto.avatarUrl ?? null,
  role: dto.role ?? undefined,
  status: normalizePresenceStatus(dto.status),
  badge: dto.badge ?? undefined,
});

const mapMessageDto = (dto: BackendChatMessageDto): ChatMessage => {
  const mappedAttachments: ChatMessageAttachment[] = (dto.attachments ?? [])
    .filter((att) => att.kind === 'image' || att.kind === 'file')
    .map((att) => ({
      id: att.id,
      url: att.url,
      kind: att.kind === 'image' ? 'image' : 'file',
      fileName: att.fileName ?? undefined,
      fileSize: att.fileSize ?? undefined,
      mimeType: att.mimeType ?? undefined,
      width: att.width ?? undefined,
      height: att.height ?? undefined,
    }));

  const normalizedReactions: Record<string, ChatEntityId[]> | undefined = dto.reactions
    ? Object.fromEntries(
        Object.entries(dto.reactions).map(([emoji, ids]) => [
          emoji,
          ids.map((id) => String(id)),
        ])
      )
    : undefined;

  return {
    id: dto.id,
    text: dto.text ?? '',
    isMine: Boolean(dto.isMine),
    timestamp: dto.timestamp,
    status: normalizeMessageStatus(dto.status),
    type: normalizeMessageType(dto.type),
    reactions: normalizedReactions,
    attachment: dto.attachment ?? undefined,
    attachments: mappedAttachments.length > 0 ? mappedAttachments : undefined,
    fileName: dto.fileName ?? undefined,
    fileSize: dto.fileSize ?? undefined,
    duration: dto.duration ?? undefined,
    waveform: dto.waveform ?? undefined,
    replyToId: dto.replyToId ?? undefined,
    isEdited: Boolean(dto.isEdited),
    isDeleted: Boolean(dto.isDeleted),
    senderId: String(dto.senderId),
    senderName: dto.senderName,
    senderAvatar: dto.senderAvatar ?? null,
  };
};

const mapProfileDetailsDto = (
  dto: BackendChatProfileDetailsDto | null
): ChatProfileDetails | null => {
  if (!dto) return null;
  return {
    username: dto.username ?? undefined,
    bio: dto.bio ?? undefined,
    role: dto.role ?? undefined,
    organization: dto.organization ?? undefined,
    location: dto.location ?? undefined,
    verified: Boolean(dto.verified),
    tags: dto.tags ?? undefined,
    links: dto.links ?? undefined,
    mutualGroups: dto.mutualGroups ?? undefined,
    promptQuestion: dto.promptQuestion ?? undefined,
    promptAnswer: dto.promptAnswer ?? undefined,
    description: dto.description ?? undefined,
    createdAt: formatShortDate(dto.createdAt),
    adminIds: dto.adminIds ? dto.adminIds.map((id) => String(id)) : undefined,
  };
};

const mapGroupDto = (
  dto: BackendChatGroupDto | null,
  currentUserIdStr: string
): ChatGroupSubject | null => {
  if (!dto) return null;
  return {
    id: String(dto.id),
    name: dto.name,
    avatarUrl: dto.avatarUrl ?? null,
    membersCount: dto.membersCount,
    onlineCount: dto.onlineCount,
    isMuted: Boolean(dto.isMuted),
    typingUsers: [],
    members: (dto.members ?? [])
      .filter((m) => String(m.id) !== currentUserIdStr)
      .map((m) => ({
        id: String(m.id),
        name: m.name,
        avatarUrl: m.avatarUrl ?? null,
      })),
  };
};

const resolveAudioExtension = (mimeType: string): string => {
  const lower = mimeType.toLowerCase();
  if (lower.includes('ogg')) return 'ogg';
  if (lower.includes('mp4') || lower.includes('m4a')) return 'm4a';
  if (lower.includes('wav')) return 'wav';
  if (lower.includes('mpeg') || lower.includes('mp3')) return 'mp3';
  return 'webm';
};

const createEmptyLensRecord = <T>(): Record<ChatLens, T[]> => ({
  PRO: [],
  SOCIAL: [],
  DATE: [],
});

let detachNetworkListeners: (() => void) | null = null;

export const useChatStore = defineStore('chat', () => {
  const { clearDraft } = useChatDrafts();

  const currentUserId = ref<string>('');
  const currentUserName = ref<string>('');
  const currentUsername = ref<string>('');
  const currentUserAvatarUrl = ref<string | null>(null);

  const connectionStatus = ref<ChatConnectionStatus>(
    typeof navigator !== 'undefined' && navigator.onLine === false ? 'offline' : 'offline'
  );

  const contactsByLens = ref<Record<ChatLens, ChatContact[]>>(createEmptyLensRecord());
  const chatsByLens = ref<Record<ChatLens, ChatListItem[]>>(createEmptyLensRecord());
  const chatsLoadedByLens = ref<Record<ChatLens, boolean>>({
    PRO: false,
    SOCIAL: false,
    DATE: false,
  });
  const isLoadingChatsByLens = ref<Record<ChatLens, boolean>>({
    PRO: false,
    SOCIAL: false,
    DATE: false,
  });
  const isLoadingActiveChat = ref<boolean>(false);

  const profilesByChatId = ref<Record<string, ChatProfileDetails>>({});
  const groupsById = ref<Record<string, ChatGroupSubject>>({});
  const messagesByChatId = ref<Record<string, ChatMessage[]>>({});
  const directContactIdByChatId = ref<Record<string, string>>({});
  const blockedChatIds = ref<Record<string, boolean>>({});

  const activeViewingLens = ref<ChatLens | null>(null);
  const activeViewingChatKey = ref<string | null>(null);

  const activeCall = ref<ActiveCallRecord | null>(null);
  const activeCallDuration = ref<string>('0:00');
  let callDurationTimer: ReturnType<typeof setInterval> | null = null;

  const messageBlobUrlsByChat = new Map<string, Set<string>>();
  const failedAttemptsByTempId = new Map<string, FailedMessageAttempt>();
  const typingTimersByKey = new Map<string, ReturnType<typeof setTimeout>>();

  let tempMsgSeq = 0;

  const stopCallTimer = () => {
    if (callDurationTimer !== null) {
      clearInterval(callDurationTimer);
      callDurationTimer = null;
    }
    activeCallDuration.value = '0:00';
  };

  const startCallTimer = (startedAt: number) => {
    stopCallTimer();
    const update = () => {
      activeCallDuration.value = formatDurationSeconds((Date.now() - startedAt) / 1000);
    };
    update();
    callDurationTimer = setInterval(update, 1000);
  };

  const registerMessageBlobUrl = (chatKey: string, blob: File | Blob): string => {
    if (typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') return '';
    const url = URL.createObjectURL(blob);
    let set = messageBlobUrlsByChat.get(chatKey);
    if (!set) {
      set = new Set<string>();
      messageBlobUrlsByChat.set(chatKey, set);
    }
    set.add(url);
    return url;
  };

  const revokeSingleMessageBlobUrls = (chatKey: string, msg: ChatMessage) => {
    if (typeof URL === 'undefined') return;
    const set = messageBlobUrlsByChat.get(chatKey);
    if (!set) return;

    const urls = new Set<string>();
    if (msg.attachment?.startsWith('blob:')) urls.add(msg.attachment);
    if (Array.isArray(msg.attachments)) {
      for (const att of msg.attachments) {
        if (att.url.startsWith('blob:')) urls.add(att.url);
      }
    }

    for (const url of urls) {
      if (set.has(url)) {
        URL.revokeObjectURL(url);
        set.delete(url);
      }
    }

    if (set.size === 0) {
      messageBlobUrlsByChat.delete(chatKey);
    }
  };

  const revokeMessageBlobUrls = (chatKey: string) => {
    if (typeof URL === 'undefined') return;
    const set = messageBlobUrlsByChat.get(chatKey);
    if (!set) return;
    set.forEach((url) => URL.revokeObjectURL(url));
    set.clear();
    messageBlobUrlsByChat.delete(chatKey);
  };

  const clearAllTypingTimers = () => {
    typingTimersByKey.forEach((timer) => clearTimeout(timer));
    typingTimersByKey.clear();
  };

  const findChatLocation = (
    chatId: ChatEntityId
  ): { lens: ChatLens; chat: ChatListItem } | null => {
    const key = toKey(chatId);
    for (const lens of ALL_LENSES) {
      const found = chatsByLens.value[lens].find((c) => toKey(c.id) === key);
      if (found) return { lens, chat: found };
    }
    return null;
  };

  const upsertChatInLens = (lens: ChatLens, item: ChatListItem, moveToTop = false) => {
    const key = toKey(item.id);
    const list = chatsByLens.value[lens];
    const idx = list.findIndex((c) => toKey(c.id) === key);

    if (idx === -1) {
      chatsByLens.value[lens] = [item, ...list];
      return;
    }

    const merged: ChatListItem = {
      ...list[idx],
      ...item,
    };

    if (moveToTop) {
      chatsByLens.value[lens] = [
        merged,
        ...list.slice(0, idx),
        ...list.slice(idx + 1),
      ];
    } else {
      const next = [...list];
      next[idx] = merged;
      chatsByLens.value[lens] = next;
    }
  };

  const applyChatDetail = (detail: BackendChatDetailDto): ChatListItem => {
    const mappedChat = mapChatListItem(detail.chat);
    const key = toKey(mappedChat.id);
    upsertChatInLens(detail.chat.lens, mappedChat, false);

    if (detail.chat.otherUserId) {
      directContactIdByChatId.value = {
        ...directContactIdByChatId.value,
        [key]: String(detail.chat.otherUserId),
      };
    }

    blockedChatIds.value = {
      ...blockedChatIds.value,
      [key]: Boolean(detail.isBlocked || detail.blockedByOther),
    };

    const mappedProfile = mapProfileDetailsDto(detail.profile);
    if (mappedProfile) {
      profilesByChatId.value = {
        ...profilesByChatId.value,
        [key]: mappedProfile,
      };
    }

    const mappedGroup = mapGroupDto(detail.group, currentUserId.value);
    if (mappedGroup) {
      const existingTyping = groupsById.value[key]?.typingUsers ?? [];
      groupsById.value = {
        ...groupsById.value,
        [key]: {
          ...mappedGroup,
          typingUsers: existingTyping,
        },
      };
    }

    return mappedChat;
  };

  // =========================================================================
  // WebSocket Real-Time Handling
  // =========================================================================

  const handleTypingEvent = (
    lens: ChatLens | null,
    chatId: number | null,
    payload: { userId?: number; userName?: string; isTyping?: boolean }
  ) => {
    if (!chatId) return;
    const key = toKey(chatId);
    const resolvedLens = lens ?? findChatLocation(chatId)?.lens ?? null;
    if (!resolvedLens) return;

    const chat = getChatById(resolvedLens, chatId);
    if (!chat) return;

    const senderKey = `${key}:${payload.userId ?? 'unknown'}`;
    const existingTimer = typingTimersByKey.get(senderKey);
    if (existingTimer) {
      clearTimeout(existingTimer);
      typingTimersByKey.delete(senderKey);
    }

    const firstName = payload.userName?.trim().split(/\s+/)[0] || 'Someone';

    const clearTypingState = () => {
      if (chat.isGroup) {
        const group = groupsById.value[key];
        if (group) {
          const nextUsers = (group.typingUsers ?? []).filter((u) => u !== firstName);
          groupsById.value = {
            ...groupsById.value,
            [key]: { ...group, typingUsers: nextUsers },
          };
          chat.isTyping = nextUsers.length > 0;
          chat.typingText =
            nextUsers.length > 0
              ? `${nextUsers[0]}${nextUsers.length > 1 ? ` +${nextUsers.length - 1}` : ''} typing...`
              : null;
        }
      } else {
        chat.isTyping = false;
        chat.typingText = null;
      }
    };

    if (payload.isTyping) {
      if (chat.isGroup) {
        const group = groupsById.value[key];
        if (group) {
          const existing = group.typingUsers ?? [];
          const nextUsers = existing.includes(firstName) ? existing : [...existing, firstName];
          groupsById.value = {
            ...groupsById.value,
            [key]: { ...group, typingUsers: nextUsers },
          };
          chat.isTyping = true;
          chat.typingText = `${nextUsers[0]}${nextUsers.length > 1 ? ` +${nextUsers.length - 1}` : ''} typing...`;
        }
      } else {
        chat.isTyping = true;
        chat.typingText = 'typing...';
      }

      typingTimersByKey.set(
        senderKey,
        setTimeout(() => {
          typingTimersByKey.delete(senderKey);
          clearTypingState();
        }, 4_500)
      );
    } else {
      clearTypingState();
    }
  };

  const handlePresenceChangedEvent = (payload: {
    userId?: number;
    status?: string;
  }) => {
    if (!payload.userId) return;
    const targetUserKey = String(payload.userId);
    const nextStatus = normalizePresenceStatus(payload.status) ?? 'offline';

    for (const lens of ALL_LENSES) {
      for (const chat of chatsByLens.value[lens]) {
        if (!chat.isGroup && directContactIdByChatId.value[toKey(chat.id)] === targetUserKey) {
          chat.status = nextStatus;
        }
      }

      for (const contact of contactsByLens.value[lens]) {
        if (toKey(contact.id) === targetUserKey) {
          contact.status = nextStatus;
        }
      }
    }
  };

  const handleRealtimeEvent = (envelope: RealtimeEventEnvelope) => {
    const { eventType, lens, chatId, payload } = envelope;

    switch (eventType) {
      case 'MESSAGE_CREATED': {
        const dto = payload as BackendChatMessageDto | null;
        if (!dto || !dto.chatId) return;
        const resolvedLens = lens ?? findChatLocation(dto.chatId)?.lens ?? null;
        const mapped = mapMessageDto(dto);
        const key = toKey(dto.chatId);

        if (!resolvedLens) {
          if (lens) void fetchChats(lens, true);
          return;
        }

        const existingChat = getChatById(resolvedLens, dto.chatId);
        if (!existingChat) {
          void fetchChats(resolvedLens, true);
          return;
        }

        const isViewing = activeViewingChatKey.value === key;
        receiveIncomingMessage(resolvedLens, dto.chatId, mapped, isViewing);

        if (isViewing && !mapped.isMine) {
          socketClient.sendFrame({ type: 'MARK_READ', chatId: dto.chatId });
        }
        break;
      }

      case 'MESSAGE_UPDATED':
      case 'MESSAGE_DELETED': {
        const dto = payload as BackendChatMessageDto | null;
        if (!dto || !dto.chatId) return;
        const key = toKey(dto.chatId);
        const mapped = mapMessageDto(dto);
        const list = messagesByChatId.value[key] ?? [];
        const idx = list.findIndex((m) => toKey(m.id) === toKey(mapped.id));
        if (idx !== -1) {
          const next = [...list];
          next[idx] = mapped;
          messagesByChatId.value = { ...messagesByChatId.value, [key]: next };

          const resolvedLens = lens ?? findChatLocation(dto.chatId)?.lens ?? null;
          const chat = resolvedLens ? getChatById(resolvedLens, dto.chatId) : null;
          if (chat && idx === next.length - 1) {
            const preview = resolveMessagePreview(mapped);
            chat.message = preview.message;
            chat.lastMessageKind = preview.kind;
          }
        }
        break;
      }

      case 'MESSAGE_REACTION': {
        const data = payload as {
          messageId?: number;
          reactions?: Record<string, number[]>;
        } | null;
        if (!chatId || !data?.messageId) return;
        const key = toKey(chatId);
        const list = messagesByChatId.value[key] ?? [];
        const normalized: Record<string, ChatEntityId[]> = Object.fromEntries(
          Object.entries(data.reactions ?? {}).map(([emoji, ids]) => [
            emoji,
            ids.map((id) => String(id)),
          ])
        );
        messagesByChatId.value = {
          ...messagesByChatId.value,
          [key]: list.map((m) =>
            toKey(m.id) === toKey(data.messageId!) ? { ...m, reactions: normalized } : m
          ),
        };
        break;
      }

      case 'CHAT_READ': {
        const data = payload as { userId?: number; lastReadMessageId?: number } | null;
        if (!chatId || !data?.lastReadMessageId) return;
        const key = toKey(chatId);
        const lastReadId = data.lastReadMessageId;
        const list = messagesByChatId.value[key] ?? [];
        if (list.length > 0) {
          messagesByChatId.value = {
            ...messagesByChatId.value,
            [key]: list.map((m) => {
              const numId = parseNumericId(m.id);
              if (m.isMine && numId !== null && numId <= lastReadId && m.status !== 'read') {
                return { ...m, status: 'read' as const };
              }
              return m;
            }),
          };
        }
        const resolvedLens = lens ?? findChatLocation(chatId)?.lens ?? null;
        const chat = resolvedLens ? getChatById(resolvedLens, chatId) : null;
        if (chat && chat.isLastMessageMine) {
          chat.deliveryStatus = 'read';
        }
        break;
      }

      case 'CHAT_CREATED':
      case 'CHAT_UPDATED': {
        if (lens) {
          void fetchChats(lens, true);
        }
        if (chatId && activeViewingChatKey.value === toKey(chatId)) {
          void chatService
            .getChatDetails(chatId)
            .then((detail) => applyChatDetail(detail))
            .catch(() => {});
        }
        break;
      }

      case 'TYPING_START':
      case 'TYPING_STOP': {
        const data = (payload ?? {}) as {
          userId?: number;
          userName?: string;
          isTyping?: boolean;
        };
        handleTypingEvent(lens, chatId, {
          ...data,
          isTyping: eventType === 'TYPING_START',
        });
        break;
      }

      case 'PRESENCE_CHANGED': {
        handlePresenceChangedEvent(
          (payload ?? {}) as { userId?: number; status?: string }
        );
        break;
      }

      case 'NOTIFICATION':
      case 'NOTIFICATION_CREATED': {
        useNotificationStore().handleRealtimeNotification(payload);
        break;
      }

      default:
        break;
    }
  };

  const socketClient = new ChatSocketClient({
    getToken: () =>
      typeof localStorage !== 'undefined' ? localStorage.getItem('token') : null,
    onStatusChange: (status) => {
      connectionStatus.value = status;
    },
    onEvent: handleRealtimeEvent,
  });

  if (typeof window !== 'undefined') {
    detachNetworkListeners?.();
    const handleOnline = () => {
      if (typeof localStorage !== 'undefined' && localStorage.getItem('token')) {
        socketClient.connect();
      }
    };
    const handleOffline = () => {
      connectionStatus.value = 'offline';
    };
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    detachNetworkListeners = () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }

  const connectRealtime = () => {
    socketClient.connect();
  };

  const disconnectRealtime = () => {
    socketClient.disconnect();
  };

  // =========================================================================
  // Data Fetching Actions
  // =========================================================================

  const fetchChats = async (lens: ChatLens, force = false): Promise<ChatListItem[]> => {
    if (!force && chatsLoadedByLens.value[lens]) {
      return chatsByLens.value[lens];
    }

    isLoadingChatsByLens.value[lens] = true;
    try {
      const dtos = await chatService.listChats(lens);
      const nextDirectMap = { ...directContactIdByChatId.value };
      const mapped = dtos.map((dto) => {
        if (dto.otherUserId) {
          nextDirectMap[toKey(dto.id)] = String(dto.otherUserId);
        }
        return mapChatListItem(dto);
      });
      directContactIdByChatId.value = nextDirectMap;
      chatsByLens.value[lens] = mapped;
      chatsLoadedByLens.value[lens] = true;
      return mapped;
    } catch {
      return chatsByLens.value[lens];
    } finally {
      isLoadingChatsByLens.value[lens] = false;
    }
  };

  const fetchAllLensChats = async (force = false): Promise<void> => {
    await Promise.all(ALL_LENSES.map((lens) => fetchChats(lens, force)));
  };

  const fetchContacts = async (lens: ChatLens, q?: string): Promise<ChatContact[]> => {
    try {
      const dtos = await chatService.listContacts(lens, q, 50);
      const mapped = dtos.map(mapContactDto);
      contactsByLens.value[lens] = mapped;
      return mapped;
    } catch {
      return contactsByLens.value[lens];
    }
  };

  const setActiveViewingChat = (lens: ChatLens | null, chatId: ChatEntityId | null) => {
    activeViewingLens.value = lens;
    activeViewingChatKey.value = chatId !== null ? toKey(chatId) : null;
  };

  const openChat = async (
    lens: ChatLens,
    chatId: ChatEntityId
  ): Promise<boolean> => {
    const numId = parseNumericId(chatId);
    if (numId === null) return false;

    const key = toKey(numId);
    isLoadingActiveChat.value = true;

    try {
      const [detail, messageDtos] = await Promise.all([
        chatService.getChatDetails(numId),
        chatService.getMessages(numId, { size: 60 }),
      ]);

      applyChatDetail(detail);
      messagesByChatId.value = {
        ...messagesByChatId.value,
        [key]: messageDtos.map(mapMessageDto),
      };

      const chat = getChatById(lens, numId);
      if (chat && chat.unread > 0) {
        chat.unread = 0;
        void chatService.markRead(numId).catch(() => {});
      }

      return detail.chat.lens === lens;
    } catch {
      return false;
    } finally {
      isLoadingActiveChat.value = false;
    }
  };

  // =========================================================================
  // Getters
  // =========================================================================

  const getChats = (lens: ChatLens): ChatListItem[] => chatsByLens.value[lens];

  const getContacts = (lens: ChatLens): ChatContact[] => contactsByLens.value[lens];

  const getChatById = (lens: ChatLens, chatId: ChatEntityId | null): ChatListItem | null => {
    if (chatId === null) return null;
    const key = toKey(chatId);
    return chatsByLens.value[lens].find((c) => toKey(c.id) === key) ?? null;
  };

  const getMessages = (chatId: ChatEntityId | null): ChatMessage[] => {
    if (chatId === null) return [];
    return messagesByChatId.value[toKey(chatId)] ?? [];
  };

  const getProfileDetails = (chatId: ChatEntityId | null): ChatProfileDetails | null => {
    if (chatId === null) return null;
    return profilesByChatId.value[toKey(chatId)] ?? null;
  };

  const getGroup = (chatId: ChatEntityId | null): ChatGroupSubject | null => {
    if (chatId === null) return null;
    return groupsById.value[toKey(chatId)] ?? null;
  };

  const getDirectUser = (lens: ChatLens, chatId: ChatEntityId | null): ChatUser | null => {
    const chat = getChatById(lens, chatId);
    if (!chat || chat.isGroup) return null;

    const key = toKey(chat.id);
    const contactId = directContactIdByChatId.value[key];
    const profile = profilesByChatId.value[key];

    return {
      id: contactId ?? chat.id,
      name: chat.name,
      username: profile?.username,
      avatar: chat.avatarUrl ?? null,
      status: chat.status ?? 'offline',
      isTyping: Boolean(chat.isTyping),
    };
  };

  const isChatBlocked = (chatId: ChatEntityId | null): boolean => {
    if (chatId === null) return false;
    return Boolean(blockedChatIds.value[toKey(chatId)]);
  };

  const getCallControls = (chatId: ChatEntityId | null): ChatCallControls => {
    const call = activeCall.value;
    if (!call) {
      return { activeCall: { status: 'idle' } };
    }
    const inCurrentChat = chatId !== null && call.chatKey === toKey(chatId);
    return {
      activeCall: {
        status: 'active',
        type: call.type,
        inCurrentChat,
        duration: activeCallDuration.value,
      },
    };
  };

  const getSharedMedia = (chatId: ChatEntityId | null): ChatMediaItem[] => {
    const list = getMessages(chatId);
    const items: ChatMediaItem[] = [];

    for (let i = list.length - 1; i >= 0; i--) {
      const msg = list[i];
      if (!msg || msg.isDeleted) continue;

      if (Array.isArray(msg.attachments) && msg.attachments.length > 0) {
        const imgs = msg.attachments.filter((a) => a.kind === 'image');
        for (let j = imgs.length - 1; j >= 0; j--) {
          const att = imgs[j];
          const safeUrl = sanitizeSafeUrl(att?.url, { allowBlob: true, allowRelative: true });
          if (!att || !safeUrl) continue;
          items.push({
            id: att.id ?? `${msg.id}-img-${j}`,
            src: safeUrl,
            alt: msg.text?.trim() || att.fileName || 'Shared photo',
            caption: msg.text?.trim() || null,
            fileName: att.fileName ?? null,
            senderName: msg.isMine ? currentUserName.value : (msg.senderName ?? null),
            timestamp: msg.timestamp,
            messageId: msg.id,
          });
        }
      } else if (msg.type === 'image' && msg.attachment) {
        const safeUrl = sanitizeSafeUrl(msg.attachment, { allowBlob: true, allowRelative: true });
        if (!safeUrl) continue;
        items.push({
          id: msg.id,
          src: safeUrl,
          alt: msg.text?.trim() || msg.fileName || 'Shared photo',
          caption: msg.text?.trim() || null,
          fileName: msg.fileName ?? null,
          senderName: msg.isMine ? currentUserName.value : (msg.senderName ?? null),
          timestamp: msg.timestamp,
          messageId: msg.id,
        });
      }
    }

    return items;
  };

  const getSharedFiles = (chatId: ChatEntityId | null): ChatSharedFileItem[] => {
    const list = getMessages(chatId);
    const items: ChatSharedFileItem[] = [];

    for (let i = list.length - 1; i >= 0; i--) {
      const msg = list[i];
      if (!msg || msg.isDeleted) continue;

      if (Array.isArray(msg.attachments) && msg.attachments.length > 0) {
        const files = msg.attachments.filter((a) => a.kind === 'file');
        for (let j = files.length - 1; j >= 0; j--) {
          const att = files[j];
          const safeUrl = sanitizeSafeUrl(att?.url, { allowBlob: true, allowRelative: true });
          if (!att || !safeUrl) continue;
          const fileName = att.fileName || 'Attachment';
          items.push({
            id: att.id ?? `${msg.id}-file-${j}`,
            url: safeUrl,
            fileName,
            metaLabel: formatFileMeta(fileName, att.fileSize),
            timestamp: msg.timestamp,
            messageId: msg.id,
          });
        }
      } else if (msg.type === 'file' && msg.attachment) {
        const safeUrl = sanitizeSafeUrl(msg.attachment, { allowBlob: true, allowRelative: true });
        if (!safeUrl) continue;
        const fileName = msg.fileName || 'Attachment';
        items.push({
          id: msg.id,
          url: safeUrl,
          fileName,
          metaLabel: formatFileMeta(fileName, msg.fileSize),
          timestamp: msg.timestamp,
          messageId: msg.id,
        });
      }
    }

    return items;
  };

  const getUnreadChatsCount = (lens: ChatLens): number =>
    chatsByLens.value[lens].filter((c) => sanitizeUnreadCount(c.unread) > 0).length;

  const getTotalUnreadMessages = (lens: ChatLens): number =>
    chatsByLens.value[lens].reduce((sum, c) => sum + sanitizeUnreadCount(c.unread), 0);

  const getExistingDirectChatMap = (lens: ChatLens): Record<string, ChatEntityId> => {
    const map: Record<string, ChatEntityId> = {};
    for (const chat of chatsByLens.value[lens]) {
      if (chat.isGroup) continue;
      const key = toKey(chat.id);
      const contactId = directContactIdByChatId.value[key];
      if (contactId) map[contactId] = chat.id;

      const username = profilesByChatId.value[key]?.username
        ?.trim()
        .replace(/^@+/, '')
        .toLowerCase();
      if (username) map[username] = chat.id;
    }
    return map;
  };

  const findGroupChatIdByName = (lens: ChatLens, groupName: string): ChatEntityId | null => {
    const normalized = groupName.trim().toLowerCase();
    if (!normalized) return null;
    const matched = chatsByLens.value[lens].find(
      (c) => c.isGroup && c.name.trim().toLowerCase() === normalized
    );
    return matched ? matched.id : null;
  };

  const findContactByUsername = (lens: ChatLens, username: string): ChatContact | null => {
    const normalized = username.trim().replace(/^@+/, '').toLowerCase();
    if (!normalized) return null;
    return (
      contactsByLens.value[lens].find(
        (c) => c.username.trim().replace(/^@+/, '').toLowerCase() === normalized
      ) ?? null
    );
  };

  // =========================================================================
  // Mutations & Real-Time Actions
  // =========================================================================

  const sendTyping = (chatId: ChatEntityId, isTyping: boolean) => {
    const numId = parseNumericId(chatId);
    if (numId === null) return;
    socketClient.sendFrame({
      type: isTyping ? 'TYPING_START' : 'TYPING_STOP',
      chatId: numId,
    });
  };

  const markChatAsRead = (lens: ChatLens, chatId: ChatEntityId) => {
    const target = getChatById(lens, chatId);
    if (target && sanitizeUnreadCount(target.unread) > 0) {
      target.unread = 0;
    }
    const numId = parseNumericId(chatId);
    if (numId !== null) {
      if (!socketClient.sendFrame({ type: 'MARK_READ', chatId: numId })) {
        void chatService.markRead(numId).catch(() => {});
      }
    }
  };

  const togglePin = async (lens: ChatLens, chatId: ChatEntityId) => {
    const target = getChatById(lens, chatId);
    if (!target) return;
    const nextPinned = !target.isPinned;
    target.isPinned = nextPinned;
    try {
      await chatService.updateSettings(chatId, { isPinned: nextPinned });
    } catch {
      target.isPinned = !nextPinned;
    }
  };

  const toggleMute = async (lens: ChatLens, chatId: ChatEntityId) => {
    const target = getChatById(lens, chatId);
    if (!target) return;
    await setMuted(lens, chatId, !target.isMuted);
  };

  const setMuted = async (lens: ChatLens, chatId: ChatEntityId, muted: boolean) => {
    const target = getChatById(lens, chatId);
    if (!target) return;
    const prev = Boolean(target.isMuted);
    target.isMuted = muted;
    try {
      await chatService.updateSettings(chatId, { isMuted: muted });
    } catch {
      target.isMuted = prev;
    }
  };

  const toggleRead = async (lens: ChatLens, chatId: ChatEntityId) => {
    const target = getChatById(lens, chatId);
    if (!target) return;
    const nextUnread = sanitizeUnreadCount(target.unread) === 0;
    const prevUnread = target.unread;
    target.unread = nextUnread ? 1 : 0;
    try {
      await chatService.updateSettings(chatId, { unread: nextUnread });
    } catch {
      target.unread = prevUnread;
    }
  };

  const endActiveCall = () => {
    activeCall.value = null;
    stopCallTimer();
  };

  const toggleBlock = async (lens: ChatLens, chatId: ChatEntityId) => {
    const chat = getChatById(lens, chatId);
    if (!chat || chat.isGroup) return;

    const key = toKey(chatId);
    const prevBlocked = Boolean(blockedChatIds.value[key]);
    const nextBlocked = !prevBlocked;

    blockedChatIds.value = {
      ...blockedChatIds.value,
      [key]: nextBlocked,
    };

    if (nextBlocked && activeCall.value?.chatKey === key) {
      endActiveCall();
    }

    try {
      if (nextBlocked) {
        await chatService.blockUser(chatId);
      } else {
        await chatService.unblockUser(chatId);
      }
    } catch {
      blockedChatIds.value = {
        ...blockedChatIds.value,
        [key]: prevBlocked,
      };
    }
  };

  const toggleCall = (lens: ChatLens, chatId: ChatEntityId, callType: CallMode) => {
    const key = toKey(chatId);
    if (activeCall.value?.chatKey === key && activeCall.value.type === callType) {
      endActiveCall();
      return;
    }

    if (connectionStatus.value !== 'connected') return;
    if (activeCall.value) return;

    const chat = getChatById(lens, chatId);
    if (!chat) return;
    if (!chat.isGroup && isChatBlocked(chatId)) return;

    const startedAt = Date.now();
    activeCall.value = { chatKey: key, lens, type: callType, startedAt };
    startCallTimer(startedAt);
  };

  const createChat = async (
    lens: ChatLens,
    payload: CreateChatPayload
  ): Promise<ChatEntityId | null> => {
    const trimmedInitial = payload.initialMessage?.trim() || undefined;

    if (payload.mode === 'direct') {
      const targetUserId = parseNumericId(payload.contact.id);
      if (targetUserId === null) return null;

      const detail = await chatService.createDirectChat({
        lens,
        targetUserId,
        initialMessage: trimmedInitial,
      });
      const mapped = applyChatDetail(detail);
      upsertChatInLens(lens, mapped, true);
      return mapped.id;
    }

    let uploadedAvatarUrl: string | null = null;
    if (payload.avatarFile) {
      const asset = await mediaService.upload(payload.avatarFile);
      uploadedAvatarUrl = asset.url;
    }

    const memberIds = payload.members
      .map((m) => parseNumericId(m.id))
      .filter((id): id is number => id !== null);

    const detail = await chatService.createGroupChat({
      lens,
      name: payload.name.trim() || 'New Group',
      description: `Group created in ${lens} workspace.`,
      avatarUrl: uploadedAvatarUrl,
      memberIds,
      initialMessage: trimmedInitial,
    });
    const mapped = applyChatDetail(detail);
    upsertChatInLens(lens, mapped, true);
    return mapped.id;
  };

  const openOrCreateDirectChat = async (
    lens: ChatLens,
    member: { id: ChatEntityId; name: string; avatarUrl?: string | null }
  ): Promise<ChatEntityId | null> => {
    const targetUserId = parseNumericId(member.id);
    if (targetUserId === null) return null;

    const existingMap = getExistingDirectChatMap(lens);
    const existingId = existingMap[String(targetUserId)];
    if (existingId !== undefined) {
      return existingId;
    }

    return createChat(lens, {
      mode: 'direct',
      contact: {
        id: targetUserId,
        name: member.name,
        username: '',
        avatarUrl: member.avatarUrl ?? null,
      },
    });
  };

  const addMemberToGroup = async (chatId: ChatEntityId, contact: ChatContact) => {
    const userId = parseNumericId(contact.id);
    if (userId === null) return;
    const detail = await chatService.addGroupMember(chatId, userId);
    applyChatDetail(detail);
  };

  const toggleGroupAdmin = async (chatId: ChatEntityId, memberId: string) => {
    const userId = parseNumericId(memberId);
    if (userId === null) return;
    const detail = await chatService.toggleGroupAdmin(chatId, userId);
    applyChatDetail(detail);
  };

  const removeMemberFromGroup = async (
    _lens: ChatLens,
    chatId: ChatEntityId,
    memberId: string
  ) => {
    const userId = parseNumericId(memberId);
    if (userId === null) return;
    const detail = await chatService.removeGroupMember(chatId, userId);
    applyChatDetail(detail);
  };

  const leaveGroup = async (lens: ChatLens, chatId: ChatEntityId) => {
    const key = toKey(chatId);
    await chatService.leaveGroup(chatId);

    if (activeCall.value?.chatKey === key) {
      endActiveCall();
    }

    revokeMessageBlobUrls(key);
    clearDraft(chatId);

    chatsByLens.value[lens] = chatsByLens.value[lens].filter((c) => toKey(c.id) !== key);

    const nextMsgs = { ...messagesByChatId.value };
    delete nextMsgs[key];
    messagesByChatId.value = nextMsgs;

    const nextGroups = { ...groupsById.value };
    delete nextGroups[key];
    groupsById.value = nextGroups;

    const nextProfiles = { ...profilesByChatId.value };
    delete nextProfiles[key];
    profilesByChatId.value = nextProfiles;

    const nextBlocked = { ...blockedChatIds.value };
    delete nextBlocked[key];
    blockedChatIds.value = nextBlocked;
  };

  const bumpChatToTop = (
    lens: ChatLens,
    chatId: ChatEntityId,
    patch: Partial<ChatListItem>
  ) => {
    const key = toKey(chatId);
    const list = chatsByLens.value[lens];
    const idx = list.findIndex((c) => toKey(c.id) === key);
    if (idx === -1) return;

    const current = list[idx];
    if (!current) return;

    const updated: ChatListItem = { ...current, ...patch };
    chatsByLens.value[lens] = [
      updated,
      ...list.slice(0, idx),
      ...list.slice(idx + 1),
    ];
  };

  const sendMessage = async (
    lens: ChatLens,
    chatId: ChatEntityId,
    payload: ChatSendPayload,
    meta: { replyToId?: ChatEntityId } = {}
  ): Promise<ChatMessage | null> => {
    const chat = getChatById(lens, chatId);
    if (!chat) return null;
    if (!chat.isGroup && isChatBlocked(chatId)) return null;

    const key = toKey(chatId);
    const sentAt = Date.now();
    const tempId = `temp-${sentAt}-${++tempMsgSeq}`;

    let optimisticMsg: ChatMessage;

    if (payload.type === 'text') {
      const trimmed = payload.text.trim();
      if (!trimmed) return null;

      optimisticMsg = {
        id: tempId,
        text: trimmed,
        isMine: true,
        senderId: currentUserId.value,
        senderName: currentUserName.value,
        senderAvatar: currentUserAvatarUrl.value,
        timestamp: new Date(sentAt),
        status: 'sending',
        type: 'text',
        replyToId: meta.replyToId,
      };
    } else if (payload.type === 'audio') {
      const audioUrl = registerMessageBlobUrl(key, payload.file);
      if (!audioUrl) return null;

      optimisticMsg = {
        id: tempId,
        text: '',
        isMine: true,
        senderId: currentUserId.value,
        senderName: currentUserName.value,
        senderAvatar: currentUserAvatarUrl.value,
        timestamp: new Date(sentAt),
        status: 'sending',
        type: 'audio',
        attachment: audioUrl,
        duration: payload.duration,
        waveform: payload.waveform,
        replyToId: meta.replyToId,
      };
    } else {
      if (payload.files.length === 0) return null;

      const mappedAttachments: ChatMessageAttachment[] = payload.files
        .map((item, idx) => ({
          id: `${tempId}-att-${idx}`,
          url: registerMessageBlobUrl(key, item.file),
          kind: item.kind,
          fileName: item.file.name,
          fileSize: item.file.size,
          mimeType: item.file.type || undefined,
        }))
        .filter((att) => Boolean(att.url));

      if (mappedAttachments.length === 0) return null;

      const single = mappedAttachments.length === 1 ? mappedAttachments[0] : undefined;

      optimisticMsg = {
        id: tempId,
        text: payload.text?.trim() ?? '',
        isMine: true,
        senderId: currentUserId.value,
        senderName: currentUserName.value,
        senderAvatar: currentUserAvatarUrl.value,
        timestamp: new Date(sentAt),
        status: 'sending',
        type: single ? single.kind : 'attachments',
        attachment: single?.url,
        fileName: single?.fileName,
        fileSize: single?.fileSize,
        attachments: mappedAttachments,
        replyToId: meta.replyToId,
      };
    }

    const currentList = messagesByChatId.value[key] ?? [];
    messagesByChatId.value = {
      ...messagesByChatId.value,
      [key]: [...currentList, optimisticMsg],
    };

    const preview = resolveMessagePreview(optimisticMsg);
    bumpChatToTop(lens, chatId, {
      message: preview.message,
      lastMessageKind: preview.kind,
      lastMessageSenderName: null,
      lastMessageAt: sentAt,
      isLastMessageMine: true,
      deliveryStatus: 'sending',
      unread: 0,
    });

    try {
      const replyToNum = parseNumericId(meta.replyToId);
      let apiPayload: SendMessageApiPayload;

      if (payload.type === 'text') {
        apiPayload = {
          type: 'text',
          text: payload.text.trim(),
          replyToId: replyToNum,
        };
      } else if (payload.type === 'audio') {
        const ext = resolveAudioExtension(payload.file.type || 'audio/webm');
        const asset = await mediaService.upload(payload.file, `voice-${sentAt}.${ext}`);
        apiPayload = {
          type: 'audio',
          replyToId: replyToNum,
          duration: payload.duration,
          waveform: payload.waveform,
          attachments: [
            {
              mediaAssetId: asset.id,
              url: asset.url,
              kind: 'audio',
              fileName: asset.fileName,
              fileSize: asset.fileSize,
              mimeType: asset.mimeType,
            },
          ],
        };
      } else {
        const uploaded = await Promise.all(
          payload.files.map(async (item) => {
            const asset = await mediaService.upload(item.file);
            return {
              mediaAssetId: asset.id,
              url: asset.url,
              kind: item.kind,
              fileName: asset.fileName,
              fileSize: asset.fileSize,
              mimeType: asset.mimeType,
            };
          })
        );
        const first = uploaded.length === 1 ? uploaded[0] : undefined;
        apiPayload = {
          type: first ? first.kind : 'attachments',
          text: payload.text?.trim() || undefined,
          replyToId: replyToNum,
          attachments: uploaded,
        };
      }

      const savedDto = await chatService.sendMessage(chatId, apiPayload);
      const savedMsg = mapMessageDto(savedDto);
      revokeSingleMessageBlobUrls(key, optimisticMsg);

      const latestList = messagesByChatId.value[key] ?? [];
      const alreadyAddedViaWs = latestList.some((m) => toKey(m.id) === toKey(savedMsg.id));

      messagesByChatId.value = {
        ...messagesByChatId.value,
        [key]: alreadyAddedViaWs
          ? latestList.filter((m) => toKey(m.id) !== tempId)
          : latestList.map((m) => (toKey(m.id) === tempId ? savedMsg : m)),
      };

      const savedPreview = resolveMessagePreview(savedMsg);
      bumpChatToTop(lens, chatId, {
        message: savedPreview.message,
        lastMessageKind: savedPreview.kind,
        lastMessageAt: savedMsg.timestamp,
        isLastMessageMine: true,
        deliveryStatus: savedMsg.status,
        unread: 0,
      });

      return savedMsg;
    } catch {
      failedAttemptsByTempId.set(tempId, { lens, chatId, payload, meta });
      const latestList = messagesByChatId.value[key] ?? [];
      messagesByChatId.value = {
        ...messagesByChatId.value,
        [key]: latestList.map((m) =>
          toKey(m.id) === tempId ? { ...m, status: 'failed' as const } : m
        ),
      };
      const targetChat = getChatById(lens, chatId);
      if (targetChat) {
        targetChat.deliveryStatus = 'failed';
      }
      return null;
    }
  };

  const receiveIncomingMessage = (
    lens: ChatLens,
    chatId: ChatEntityId,
    msg: ChatMessage,
    isCurrentlyViewing = false
  ) => {
    const existingChat = getChatById(lens, chatId);
    if (!existingChat) return;
    if (!existingChat.isGroup && !msg.isMine && isChatBlocked(chatId)) return;

    const key = toKey(chatId);
    const currentList = messagesByChatId.value[key] ?? [];
    if (currentList.some((m) => toKey(m.id) === toKey(msg.id))) return;

    messagesByChatId.value = {
      ...messagesByChatId.value,
      [key]: [...currentList, msg],
    };

    const preview = resolveMessagePreview(msg);

    bumpChatToTop(lens, chatId, {
      message: preview.message,
      lastMessageKind: preview.kind,
      lastMessageSenderName:
        existingChat.isGroup && !msg.isMine && msg.senderName
          ? (msg.senderName.trim().split(/\s+/)[0] ?? msg.senderName)
          : null,
      lastMessageAt: msg.timestamp,
      isLastMessageMine: msg.isMine,
      deliveryStatus: msg.isMine ? msg.status : undefined,
      unread:
        isCurrentlyViewing || msg.isMine
          ? 0
          : sanitizeUnreadCount(existingChat.unread) + 1,
    });
  };

  const editMessage = async (
    lens: ChatLens,
    chatId: ChatEntityId,
    payload: ChatEditPayload
  ) => {
    const trimmed = payload.text.trim();
    if (!trimmed) return;

    const key = toKey(chatId);
    const targetId = toKey(payload.messageId);
    const prevList = messagesByChatId.value[key] ?? [];

    let updatedMessage: ChatMessage | null = null;
    const nextList = prevList.map((m) => {
      if (toKey(m.id) !== targetId) return m;
      if (!m.isMine || m.isDeleted || m.type !== 'text') return m;
      updatedMessage = { ...m, text: trimmed, isEdited: true };
      return updatedMessage;
    });

    if (!updatedMessage) return;

    messagesByChatId.value = { ...messagesByChatId.value, [key]: nextList };

    const lastMsg = nextList[nextList.length - 1];
    const chat = getChatById(lens, chatId);
    if (chat && lastMsg && toKey(lastMsg.id) === targetId) {
      const preview = resolveMessagePreview(updatedMessage);
      chat.message = preview.message;
      chat.lastMessageKind = preview.kind;
    }

    try {
      const serverDto = await chatService.editMessage(chatId, payload.messageId, trimmed);
      const mapped = mapMessageDto(serverDto);
      messagesByChatId.value = {
        ...messagesByChatId.value,
        [key]: (messagesByChatId.value[key] ?? []).map((m) =>
          toKey(m.id) === targetId ? mapped : m
        ),
      };
    } catch {
      messagesByChatId.value = { ...messagesByChatId.value, [key]: prevList };
    }
  };

  const deleteMessage = async (
    lens: ChatLens,
    chatId: ChatEntityId,
    deleted: ChatMessage
  ) => {
    const key = toKey(chatId);
    const targetId = toKey(deleted.id);
    const prevList = messagesByChatId.value[key] ?? [];
    const target = prevList.find((m) => toKey(m.id) === targetId);
    if (!target || !target.isMine || target.isDeleted) return;

    revokeSingleMessageBlobUrls(key, target);

    const nextList = prevList.map((m) =>
      toKey(m.id) === targetId
        ? {
            ...m,
            isDeleted: true,
            text: '',
            attachment: undefined,
            attachments: undefined,
          }
        : m
    );

    messagesByChatId.value = { ...messagesByChatId.value, [key]: nextList };

    const lastMsg = nextList[nextList.length - 1];
    const chat = getChatById(lens, chatId);
    if (chat && lastMsg && toKey(lastMsg.id) === targetId) {
      chat.message = 'This message was deleted';
      chat.lastMessageKind = 'text';
    }

    if (parseNumericId(deleted.id) === null) return;

    try {
      await chatService.deleteMessage(chatId, deleted.id);
    } catch {
      messagesByChatId.value = { ...messagesByChatId.value, [key]: prevList };
    }
  };

  const reactToMessage = async (
    chatId: ChatEntityId,
    messageId: ChatEntityId,
    emoji: string
  ) => {
    const cleanEmoji = emoji.trim();
    if (!cleanEmoji) return;

    const key = toKey(chatId);
    const targetId = toKey(messageId);
    const userId = currentUserId.value;
    const prevList = messagesByChatId.value[key] ?? [];
    let changed = false;

    const nextList = prevList.map((msg) => {
      if (toKey(msg.id) !== targetId) return msg;
      if (msg.isDeleted || msg.status === 'sending' || msg.status === 'failed') return msg;

      changed = true;
      const nextReactions: Record<string, ChatEntityId | ChatEntityId[]> = {};
      const existingForEmoji = msg.reactions?.[cleanEmoji];
      const existingList = Array.isArray(existingForEmoji)
        ? existingForEmoji
        : existingForEmoji !== undefined && existingForEmoji !== null
          ? [existingForEmoji]
          : [];
      const alreadyReacted = existingList.some((id) => toKey(id) === userId);

      if (msg.reactions) {
        for (const [k, val] of Object.entries(msg.reactions)) {
          if (Array.isArray(val)) {
            const filtered = val.filter((id) => toKey(id) !== userId);
            if (filtered.length > 0) nextReactions[k] = filtered;
          } else if (val !== undefined && val !== null && toKey(val) !== userId) {
            nextReactions[k] = val;
          }
        }
      }

      if (!alreadyReacted) {
        const existing = nextReactions[cleanEmoji];
        if (Array.isArray(existing)) {
          nextReactions[cleanEmoji] = [...existing, userId];
        } else if (existing !== undefined) {
          nextReactions[cleanEmoji] = [existing, userId];
        } else {
          nextReactions[cleanEmoji] = [userId];
        }
      }

      return { ...msg, reactions: nextReactions };
    });

    if (!changed) return;
    messagesByChatId.value = { ...messagesByChatId.value, [key]: nextList };

    try {
      const serverReactions = await chatService.toggleReaction(chatId, messageId, cleanEmoji);
      const normalized: Record<string, ChatEntityId[]> = Object.fromEntries(
        Object.entries(serverReactions).map(([k, ids]) => [k, ids.map((id) => String(id))])
      );
      messagesByChatId.value = {
        ...messagesByChatId.value,
        [key]: (messagesByChatId.value[key] ?? []).map((m) =>
          toKey(m.id) === targetId ? { ...m, reactions: normalized } : m
        ),
      };
    } catch {
      messagesByChatId.value = { ...messagesByChatId.value, [key]: prevList };
    }
  };

  const retryMessage = async (
    lens: ChatLens,
    chatId: ChatEntityId,
    retried: ChatMessage
  ) => {
    const key = toKey(chatId);
    const targetId = toKey(retried.id);
    const attempt = failedAttemptsByTempId.get(targetId);
    if (!attempt) return;

    failedAttemptsByTempId.delete(targetId);
    revokeSingleMessageBlobUrls(key, retried);

    messagesByChatId.value = {
      ...messagesByChatId.value,
      [key]: (messagesByChatId.value[key] ?? []).filter((m) => toKey(m.id) !== targetId),
    };

    await sendMessage(lens, chatId, attempt.payload, attempt.meta);
  };

  const clearChat = async (lens: ChatLens, chatId: ChatEntityId) => {
    const key = toKey(chatId);
    await chatService.clearChat(chatId);
    revokeMessageBlobUrls(key);

    messagesByChatId.value = {
      ...messagesByChatId.value,
      [key]: [],
    };

    const chat = getChatById(lens, chatId);
    if (chat) {
      chat.message = 'No messages yet';
      chat.lastMessageKind = 'text';
      chat.lastMessageSenderName = null;
      chat.isLastMessageMine = false;
      chat.deliveryStatus = undefined;
    }
  };

  const openOrCreateFromSocialChat = async (
    socialChat: SocialChatBridgeInput
  ): Promise<ChatEntityId | null> => {
    const existingById = getChatById('SOCIAL', socialChat.id);
    if (existingById) {
      existingById.unread = 0;
      return existingById.id;
    }

    const normalizedName = socialChat.name.trim().toLowerCase();
    const isGroupTarget = Boolean(socialChat.isGroup);
    const existingByName = chatsByLens.value.SOCIAL.find(
      (c) =>
        Boolean(c.isGroup) === isGroupTarget &&
        c.name.trim().toLowerCase() === normalizedName
    );
    if (existingByName) {
      existingByName.unread = 0;
      return existingByName.id;
    }

    if (!isGroupTarget) {
      return openOrCreateDirectChat('SOCIAL', {
        id: socialChat.id,
        name: socialChat.name,
        avatarUrl: socialChat.avatar ?? null,
      });
    }

    return null;
  };

  const cleanupResources = () => {
    endActiveCall();
    disconnectRealtime();
    clearAllTypingTimers();
    failedAttemptsByTempId.clear();

    for (const key of Array.from(messageBlobUrlsByChat.keys())) {
      revokeMessageBlobUrls(key);
    }

    currentUserId.value = '';
    currentUserName.value = '';
    currentUsername.value = '';
    currentUserAvatarUrl.value = null;

    contactsByLens.value = createEmptyLensRecord();
    chatsByLens.value = createEmptyLensRecord();
    chatsLoadedByLens.value = { PRO: false, SOCIAL: false, DATE: false };
    isLoadingChatsByLens.value = { PRO: false, SOCIAL: false, DATE: false };
    isLoadingActiveChat.value = false;
    profilesByChatId.value = {};
    groupsById.value = {};
    messagesByChatId.value = {};
    directContactIdByChatId.value = {};
    blockedChatIds.value = {};
    activeViewingLens.value = null;
    activeViewingChatKey.value = null;
  };

  return {
    currentUserId,
    currentUserName,
    currentUsername,
    currentUserAvatarUrl,
    connectionStatus,
    contactsByLens,
    chatsByLens,
    chatsLoadedByLens,
    isLoadingChatsByLens,
    isLoadingActiveChat,
    profilesByChatId,
    groupsById,
    messagesByChatId,
    blockedChatIds,
    activeCall,
    activeCallDuration,

    connectRealtime,
    disconnectRealtime,
    fetchChats,
    fetchAllLensChats,
    fetchContacts,
    openChat,
    setActiveViewingChat,
    sendTyping,

    getChats,
    getContacts,
    getChatById,
    getMessages,
    getProfileDetails,
    getGroup,
    getDirectUser,
    isChatBlocked,
    getCallControls,
    getSharedMedia,
    getSharedFiles,
    getUnreadChatsCount,
    getTotalUnreadMessages,
    getExistingDirectChatMap,
    findGroupChatIdByName,
    findContactByUsername,

    markChatAsRead,
    togglePin,
    toggleMute,
    setMuted,
    toggleRead,
    toggleBlock,
    toggleCall,
    endActiveCall,
    createChat,
    openOrCreateDirectChat,

    addMemberToGroup,
    toggleGroupAdmin,
    removeMemberFromGroup,
    leaveGroup,

    sendMessage,
    receiveIncomingMessage,
    editMessage,
    deleteMessage,
    reactToMessage,
    retryMessage,
    clearChat,
    openOrCreateFromSocialChat,
    cleanupResources,
  };
});