export type ChatEntityId = string | number;
export type ChatLens = 'PRO' | 'SOCIAL' | 'DATE';
export type ChatPresenceStatus = 'online' | 'away' | 'busy' | 'dnd' | 'offline';
export type ChatConnectionStatus = 'connected' | 'reconnecting' | 'offline';
export type ChatMessageStatus = 'sending' | 'sent' | 'delivered' | 'read' | 'failed';
export type ChatMessageType = 'text' | 'image' | 'audio' | 'file' | 'attachments';
export type ChatAttachmentKind = 'image' | 'file';
export type ChatCallMode = 'voice' | 'video';
export type ChatMessagePreviewKind =
  | 'text'
  | 'image'
  | 'audio'
  | 'file'
  | 'video'
  | 'call'
  | 'missed-call';

export interface ChatMessageAttachment {
  id?: ChatEntityId;
  url: string;
  kind: ChatAttachmentKind;
  fileName?: string;
  fileSize?: number | string;
  mimeType?: string;
  width?: number;
  height?: number;
}

export interface ChatMessage {
  id: ChatEntityId;
  text?: string;
  isMine: boolean;
  timestamp: Date | string | number;
  status: ChatMessageStatus;
  type: ChatMessageType;
  reactions?: Record<string, ChatEntityId | ChatEntityId[]>;
  attachment?: string;
  attachments?: ChatMessageAttachment[];
  fileName?: string;
  fileSize?: number | string;
  duration?: number | string;
  waveform?: number[];
  replyToId?: ChatEntityId;
  isEdited?: boolean;
  isDeleted?: boolean;
  senderId?: ChatEntityId;
  senderName?: string;
  senderAvatar?: string | null;
}

export interface ChatTheme {
  text: string;
  bg: string;
  bgLight: string;
  border: string;
  hover: string;
  mark?: string;
}

export interface ChatUser {
  id?: ChatEntityId;
  name: string;
  username?: string;
  avatar?: string | null;
  status?: ChatPresenceStatus | string;
  isTyping?: boolean;
  lastSeenAt?: Date | string | number | null;
}

export interface ChatListItem {
  id: ChatEntityId;
  name: string;
  message?: string | null;
  lastMessageKind?: ChatMessagePreviewKind;
  lastMessageSenderName?: string | null;
  lastMessageAt?: string | number | Date | null;
  timestamp?: string;
  unread: number;
  avatarUrl?: string | null;
  isGroup?: boolean;
  status?: ChatPresenceStatus | null;
  isTyping?: boolean;
  typingText?: string | null;
  isPinned?: boolean;
  isMuted?: boolean;
  isLastMessageMine?: boolean;
  deliveryStatus?: ChatMessageStatus;
  draft?: string | null;
}

export type ChatCallCapability =
  | { status: 'available' }
  | { status: 'disabled'; reason?: string }
  | { status: 'hidden' };

export type ChatActiveCallState =
  | { status: 'idle' }
  | {
      status: 'active';
      type: ChatCallMode;
      inCurrentChat: boolean;
      duration?: string;
    };

export interface ChatCallControls {
  voice?: ChatCallCapability;
  video?: ChatCallCapability;
  activeCall?: ChatActiveCallState;
}

export interface ChatAttachmentItem {
  file: File;
  kind: ChatAttachmentKind;
}

export type ChatSendPayload =
  | { type: 'text'; text: string }
  | { type: 'attachments'; files: ChatAttachmentItem[]; text?: string }
  | { type: 'audio'; file: Blob; duration: number; waveform: number[] };

export interface ChatEditPayload {
  messageId: ChatEntityId;
  text: string;
}

export interface ChatGroupMember {
  id: string;
  name: string;
  avatarUrl?: string | null;
}

export interface ChatGroupSubject {
  id: string;
  name?: string | null;
  avatarUrl?: string | null;
  membersCount?: number;
  onlineCount?: number;
  members?: ChatGroupMember[];
  typingUsers?: string[];
  isMuted?: boolean;
}

export interface ChatContact {
  id: ChatEntityId;
  name: string;
  username: string;
  avatarUrl?: string | null;
  role?: string;
  status?: ChatPresenceStatus | null;
  badge?: string;
}

export interface CreateDirectChatPayload {
  mode: 'direct';
  contact: ChatContact;
  initialMessage?: string;
}

export interface CreateGroupChatPayload {
  mode: 'group';
  name: string;
  members: ChatContact[];
  avatarFile?: File | null;
  initialMessage?: string;
}

export type CreateChatPayload = CreateDirectChatPayload | CreateGroupChatPayload;

export interface ChatProfileLink {
  label: string;
  url: string;
}

export interface ChatProfileDetails {
  username?: string;
  bio?: string;
  role?: string;
  organization?: string;
  location?: string;
  verified?: boolean;
  tags?: string[];
  links?: ChatProfileLink[];
  mutualGroups?: string[];
  promptQuestion?: string;
  promptAnswer?: string;
  description?: string;
  createdAt?: string;
  adminIds?: string[];
}

export interface ChatSharedFileItem {
  id: ChatEntityId;
  url: string;
  fileName: string;
  metaLabel: string;
  timestamp: Date | string | number;
  messageId?: ChatEntityId;
}

export interface ChatMediaItem {
  id: ChatEntityId;
  src: string;
  alt?: string;
  caption?: string | null;
  fileName?: string | null;
  senderName?: string | null;
  timestamp?: Date | string | number | null;
  messageId?: ChatEntityId;
}