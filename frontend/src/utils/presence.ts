import type { ChatPresenceStatus } from '../types/chat';

export const PRESENCE_DOT_CLASSES: Readonly<Record<ChatPresenceStatus, string>> = {
  online: 'bg-emerald-500',
  away: 'bg-amber-400',
  busy: 'bg-rose-500',
  dnd: 'bg-rose-500',
  offline: 'bg-slate-500',
};

export const normalizePresenceStatus = (
  raw?: string | null
): ChatPresenceStatus | null => {
  const value = raw?.trim().toLowerCase();
  if (!value) return null;
  if (value === 'online') return 'online';
  if (value === 'away' || value === 'idle') return 'away';
  if (value === 'busy') return 'busy';
  if (value === 'dnd' || value.includes('disturb')) return 'dnd';
  if (value === 'offline') return 'offline';
  return null;
};

export const getPresenceDotClass = (
  status?: ChatPresenceStatus | null,
  isConnected = true,
  offlineFallback = 'bg-slate-500'
): string => {
  if (!isConnected || !status) return offlineFallback;
  return PRESENCE_DOT_CLASSES[status] ?? offlineFallback;
};