import api from './api';
import type { ChatLens } from '../types/chat';

export interface BackendChatListItemDto {
  id: number;
  lens: ChatLens;
  name: string;
  message: string | null;
  lastMessageKind: string | null;
  lastMessageSenderName: string | null;
  lastMessageAt: string | null;
  unread: number;
  avatarUrl: string | null;
  isGroup: boolean;
  status: string | null;
  isPinned: boolean;
  isMuted: boolean;
  isLastMessageMine: boolean;
  deliveryStatus: string | null;
  otherUserId: number | null;
}

export interface BackendChatAttachmentDto {
  id: number;
  mediaAssetId: string | null;
  url: string;
  kind: string;
  fileName: string | null;
  fileSize: number | null;
  mimeType: string | null;
  width: number | null;
  height: number | null;
}

export interface BackendChatMessageDto {
  id: number;
  chatId: number;
  text: string | null;
  isMine: boolean;
  timestamp: string;
  status: string;
  type: string;
  reactions: Record<string, number[]> | null;
  attachment: string | null;
  attachments: BackendChatAttachmentDto[] | null;
  fileName: string | null;
  fileSize: number | null;
  duration: number | null;
  waveform: number[] | null;
  replyToId: number | null;
  isEdited: boolean;
  isDeleted: boolean;
  senderId: number;
  senderName: string;
  senderAvatar: string | null;
}

export interface BackendChatGroupMemberDto {
  id: number;
  name: string;
  username: string;
  avatarUrl: string | null;
  status: string | null;
  isAdmin: boolean;
}

export interface BackendChatGroupDto {
  id: number;
  name: string;
  avatarUrl: string | null;
  membersCount: number;
  onlineCount: number;
  members: BackendChatGroupMemberDto[];
  isMuted: boolean;
}

export interface BackendChatProfileDetailsDto {
  userId: number | null;
  username: string | null;
  bio: string | null;
  role: string | null;
  organization: string | null;
  location: string | null;
  verified: boolean;
  tags: string[] | null;
  links: Array<{ label: string; url: string }> | null;
  mutualGroups: string[] | null;
  promptQuestion: string | null;
  promptAnswer: string | null;
  description: string | null;
  createdAt: string | null;
  adminIds: number[] | null;
}

export interface BackendChatDetailDto {
  chat: BackendChatListItemDto;
  isBlocked: boolean;
  blockedByOther: boolean;
  profile: BackendChatProfileDetailsDto | null;
  group: BackendChatGroupDto | null;
}

export interface BackendChatContactDto {
  id: number;
  name: string;
  username: string;
  avatarUrl: string | null;
  role: string | null;
  status: string | null;
  badge: string | null;
}

export interface SendMessageApiPayload {
  type: 'text' | 'image' | 'audio' | 'file' | 'attachments';
  text?: string;
  replyToId?: number | null;
  duration?: number;
  waveform?: number[];
  attachments?: Array<{
    mediaAssetId?: string | null;
    url: string;
    kind: 'image' | 'audio' | 'file';
    fileName?: string;
    fileSize?: number;
    mimeType?: string;
  }>;
}

const enc = (id: string | number): string => encodeURIComponent(String(id));

export const chatService = {
  async listChats(lens: ChatLens): Promise<BackendChatListItemDto[]> {
    const { data } = await api.get<BackendChatListItemDto[]>('/api/chats', {
      params: { lens },
    });
    return Array.isArray(data) ? data : [];
  },

  async listContacts(lens: ChatLens, q?: string, limit = 50): Promise<BackendChatContactDto[]> {
    const params: Record<string, string | number> = { lens, limit };
    if (q?.trim()) params.q = q.trim();
    const { data } = await api.get<BackendChatContactDto[]>('/api/chats/contacts', {
      params,
    });
    return Array.isArray(data) ? data : [];
  },

  async createDirectChat(payload: {
    lens: ChatLens;
    targetUserId: number;
    initialMessage?: string;
  }): Promise<BackendChatDetailDto> {
    const { data } = await api.post<BackendChatDetailDto>('/api/chats/direct', {
      lens: payload.lens,
      targetUserId: payload.targetUserId,
      initialMessage: payload.initialMessage?.trim() || null,
    });
    return data;
  },

  async createGroupChat(payload: {
    lens: ChatLens;
    name: string;
    description?: string;
    avatarUrl?: string | null;
    memberIds: number[];
    initialMessage?: string;
  }): Promise<BackendChatDetailDto> {
    const { data } = await api.post<BackendChatDetailDto>('/api/chats/groups', {
      lens: payload.lens,
      name: payload.name.trim(),
      description: payload.description?.trim() || null,
      avatarUrl: payload.avatarUrl || null,
      memberIds: payload.memberIds,
      initialMessage: payload.initialMessage?.trim() || null,
    });
    return data;
  },

  async getChatDetails(chatId: string | number): Promise<BackendChatDetailDto> {
    const { data } = await api.get<BackendChatDetailDto>(`/api/chats/${enc(chatId)}`);
    return data;
  },

  async getMessages(
    chatId: string | number,
    options?: { beforeId?: number; size?: number }
  ): Promise<BackendChatMessageDto[]> {
    const params: Record<string, number> = {};
    if (options?.beforeId) params.beforeId = options.beforeId;
    if (options?.size) params.size = options.size;
    const { data } = await api.get<BackendChatMessageDto[]>(
      `/api/chats/${enc(chatId)}/messages`,
      { params }
    );
    return Array.isArray(data) ? data : [];
  },

  async sendMessage(
    chatId: string | number,
    payload: SendMessageApiPayload
  ): Promise<BackendChatMessageDto> {
    const { data } = await api.post<BackendChatMessageDto>(
      `/api/chats/${enc(chatId)}/messages`,
      payload
    );
    return data;
  },

  async editMessage(
    chatId: string | number,
    messageId: string | number,
    text: string
  ): Promise<BackendChatMessageDto> {
    const { data } = await api.patch<BackendChatMessageDto>(
      `/api/chats/${enc(chatId)}/messages/${enc(messageId)}`,
      { text }
    );
    return data;
  },

  async deleteMessage(
    chatId: string | number,
    messageId: string | number
  ): Promise<BackendChatMessageDto> {
    const { data } = await api.delete<BackendChatMessageDto>(
      `/api/chats/${enc(chatId)}/messages/${enc(messageId)}`
    );
    return data;
  },

  async toggleReaction(
    chatId: string | number,
    messageId: string | number,
    emoji: string
  ): Promise<Record<string, number[]>> {
    const { data } = await api.post<Record<string, number[]>>(
      `/api/chats/${enc(chatId)}/messages/${enc(messageId)}/reactions`,
      { emoji }
    );
    return data ?? {};
  },

  async markRead(chatId: string | number): Promise<void> {
    await api.post(`/api/chats/${enc(chatId)}/read`);
  },

  async updateSettings(
    chatId: string | number,
    payload: { isPinned?: boolean; isMuted?: boolean; unread?: boolean }
  ): Promise<BackendChatListItemDto> {
    const { data } = await api.patch<BackendChatListItemDto>(
      `/api/chats/${enc(chatId)}/settings`,
      payload
    );
    return data;
  },

  async clearChat(chatId: string | number): Promise<void> {
    await api.post(`/api/chats/${enc(chatId)}/clear`);
  },

  async addGroupMember(
    chatId: string | number,
    userId: number
  ): Promise<BackendChatDetailDto> {
    const { data } = await api.post<BackendChatDetailDto>(
      `/api/chats/${enc(chatId)}/members`,
      { userId }
    );
    return data;
  },

  async toggleGroupAdmin(
    chatId: string | number,
    userId: number,
    admin?: boolean
  ): Promise<BackendChatDetailDto> {
    const { data } = await api.patch<BackendChatDetailDto>(
      `/api/chats/${enc(chatId)}/members/${enc(userId)}/admin`,
      admin !== undefined ? { admin } : {}
    );
    return data;
  },

  async removeGroupMember(
    chatId: string | number,
    userId: number
  ): Promise<BackendChatDetailDto> {
    const { data } = await api.delete<BackendChatDetailDto>(
      `/api/chats/${enc(chatId)}/members/${enc(userId)}`
    );
    return data;
  },

  async leaveGroup(chatId: string | number): Promise<void> {
    await api.post(`/api/chats/${enc(chatId)}/leave`);
  },

  async blockUser(chatId: string | number): Promise<void> {
    await api.post(`/api/chats/${enc(chatId)}/block`);
  },

  async unblockUser(chatId: string | number): Promise<void> {
    await api.delete(`/api/chats/${enc(chatId)}/block`);
  },
};