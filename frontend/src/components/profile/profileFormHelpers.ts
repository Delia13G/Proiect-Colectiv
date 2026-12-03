import type { ChatLens, ChatPresenceStatus } from '../../types/chat';

export interface LensFormAccent {
  activeText: string;
  switchOn: string;
  focusRing: string;
  radioFocusRing: string;
  dragZone: string;
  addBtn: string;
  cardSelected: string;
  radioChecked: string;
  pausedBanner: string;
  pausedIcon: string;
}

export interface PresenceStatusMeta {
  dotClass: string;
  label: string;
}

export const LENS_FORM_ACCENTS: Record<ChatLens, LensFormAccent> = {
  PRO: {
    activeText: 'text-indigo-300',
    switchOn: 'bg-indigo-500 border-indigo-400/60',
    focusRing: 'focus-visible:ring-indigo-400',
    radioFocusRing: 'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-indigo-400',
    dragZone: 'bg-indigo-500/10 border-dashed border-indigo-400/60',
    addBtn:
      'bg-indigo-500/15 hover:bg-indigo-500/25 border-indigo-400/30 text-indigo-300 focus-visible:ring-indigo-400',
    cardSelected: 'bg-indigo-500/15 border-indigo-400/50 text-white',
    radioChecked: 'bg-indigo-500 border-indigo-400 text-white',
    pausedBanner: 'bg-slate-800/70 border-white/10 text-slate-300',
    pausedIcon: 'text-slate-400',
  },
  SOCIAL: {
    activeText: 'text-emerald-300',
    switchOn: 'bg-emerald-500 border-emerald-400/60',
    focusRing: 'focus-visible:ring-emerald-400',
    radioFocusRing: 'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-emerald-400',
    dragZone: 'bg-emerald-500/10 border-dashed border-emerald-400/60',
    addBtn:
      'bg-emerald-500/15 hover:bg-emerald-500/25 border-emerald-400/30 text-emerald-300 focus-visible:ring-emerald-400',
    cardSelected: 'bg-emerald-500/15 border-emerald-400/50 text-white',
    radioChecked: 'bg-emerald-500 border-emerald-400 text-white',
    pausedBanner: 'bg-slate-800/70 border-white/10 text-slate-300',
    pausedIcon: 'text-slate-400',
  },
  DATE: {
    activeText: 'text-rose-300',
    switchOn: 'bg-rose-500 border-rose-400/60',
    focusRing: 'focus-visible:ring-rose-400',
    radioFocusRing: 'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-rose-400',
    dragZone: 'bg-rose-500/10 border-dashed border-rose-400/60',
    addBtn:
      'bg-rose-500/15 hover:bg-rose-500/25 border-rose-400/30 text-rose-300 focus-visible:ring-rose-400',
    cardSelected: 'bg-rose-500/15 border-rose-400/50 text-white',
    radioChecked: 'bg-rose-500 border-rose-400 text-white',
    pausedBanner: 'bg-rose-500/10 border-rose-500/20 text-rose-100',
    pausedIcon: 'text-rose-400',
  },
};

export const MAX_LINK_URL_LENGTH = 2048;
export const MAX_PHOTO_CAPTION_LENGTH = 60;

export const getPresenceStatusMeta = (status: ChatPresenceStatus): PresenceStatusMeta => {
  switch (status) {
    case 'online':
      return { dotClass: 'bg-emerald-500', label: 'Online' };
    case 'away':
      return { dotClass: 'bg-amber-400', label: 'Away' };
    case 'busy':
      return { dotClass: 'bg-rose-500', label: 'Busy' };
    case 'dnd':
      return { dotClass: 'bg-rose-500', label: 'Do not disturb' };
    default:
      return { dotClass: 'bg-slate-500', label: 'Offline' };
  }
};

export const counterClass = (length: number, max: number): string => {
  if (length >= max) return 'text-amber-400';
  if (length >= Math.floor(max * 0.9)) return 'text-amber-300/80';
  return 'text-slate-500';
};

export const scrollIntoViewSafe = (el: Element | null | undefined): void => {
  if (!el) return;
  const prefersReducedMotion =
    typeof window !== 'undefined' &&
    window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  el.scrollIntoView({
    behavior: prefersReducedMotion ? 'auto' : 'smooth',
    block: 'center',
  });
};

export const hasFilePayload = (event: DragEvent): boolean =>
  Boolean(event.dataTransfer && Array.from(event.dataTransfer.types).includes('Files'));