// frontend/src/utils/avatar.ts
export interface AvatarTone {
  readonly surface: string;
  readonly border: string;
}

const AVATAR_PALETTE: readonly AvatarTone[] = [
  { surface: 'bg-indigo-500/20 text-indigo-300', border: 'border-indigo-400/25' },
  { surface: 'bg-emerald-500/20 text-emerald-300', border: 'border-emerald-400/25' },
  { surface: 'bg-amber-500/20 text-amber-300', border: 'border-amber-400/25' },
  { surface: 'bg-rose-500/20 text-rose-300', border: 'border-rose-400/25' },
  { surface: 'bg-cyan-500/20 text-cyan-300', border: 'border-cyan-400/25' },
  { surface: 'bg-violet-500/20 text-violet-300', border: 'border-violet-400/25' },
  { surface: 'bg-sky-500/20 text-sky-300', border: 'border-sky-400/25' },
  { surface: 'bg-fuchsia-500/20 text-fuchsia-300', border: 'border-fuchsia-400/25' },
] as const;

const FALLBACK_TONE: AvatarTone = {
  surface: 'bg-slate-800 text-slate-200',
  border: 'border-slate-700/60',
};

const EDGE_NON_ALNUM_RE = /^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu;

interface GraphemeSegmenter {
  segment(input: string): Iterable<{ segment: string }>;
}

// Singleton la nivel de modul (compatibil cu orice target tsconfig, fără alocări repetate în v-for)
const graphemeSegmenter: GraphemeSegmenter | null = (() => {
  if (typeof Intl === 'undefined') return null;
  const SegmenterCtor = (
    Intl as typeof Intl & {
      Segmenter?: new (
        locale?: string,
        options?: { granularity: 'grapheme' }
      ) => GraphemeSegmenter;
    }
  ).Segmenter;
  return SegmenterCtor ? new SegmenterCtor(undefined, { granularity: 'grapheme' }) : null;
})();

const toGraphemes = (input: string): string[] => {
  if (!input) return [];
  if (graphemeSegmenter) {
    const result: string[] = [];
    for (const { segment } of graphemeSegmenter.segment(input)) {
      result.push(segment);
    }
    return result;
  }
  return Array.from(input);
};

const firstUpperGrapheme = (word: string): string => {
  const first = toGraphemes(word)[0];
  if (!first) return '';
  return toGraphemes(first.toUpperCase())[0] ?? first;
};

/**
 * Extrage 1 sau 2 inițiale curate (ignoră paranteze, simboluri, @),
 * fără a rupe diacritice compuse sau emoji-uri multi-codepoint.
 */
export function getAvatarInitials(name?: string | null, maxChars: 1 | 2 = 2): string {
  const trimmed = name?.trim();
  if (!trimmed) return '';

  const normalized = trimmed.normalize('NFC');
  const limit = maxChars === 1 ? 1 : 2;

  const cleanedParts = normalized
    .split(/\s+/)
    .map((token) => token.replace(EDGE_NON_ALNUM_RE, ''))
    .filter((token) => token.length > 0);

  // Fallback pentru nume formate exclusiv din emoji/simboluri (ex. "🚀")
  if (cleanedParts.length === 0) {
    return toGraphemes(normalized).slice(0, limit).join('').toUpperCase();
  }

  const firstPart = cleanedParts[0]!;
  if (limit === 1 || cleanedParts.length === 1) {
    return toGraphemes(firstPart.toUpperCase()).slice(0, limit).join('');
  }

  const lastPart = cleanedParts[cleanedParts.length - 1]!;
  return `${firstUpperGrapheme(firstPart)}${firstUpperGrapheme(lastPart)}`;
}

/**
 * Returnează o culoare deterministă (insensibilă la casing, spații și NFC/NFD).
 * Acceptă nume sau ID (ChatEntityId) ca seed.
 */
export function getAvatarTone(seed?: string | number | null): AvatarTone {
  if (seed === null || seed === undefined) return FALLBACK_TONE;

  const normalized = String(seed)
    .trim()
    .normalize('NFC')
    .replace(/\s+/g, ' ')
    .toLowerCase();

  if (!normalized) return FALLBACK_TONE;

  // FNV-1a 32-bit: zero alocări de iterator, aritmetică strictă pe int32
  let hash = 0x811c9dc5;
  for (let i = 0; i < normalized.length; i++) {
    hash ^= normalized.charCodeAt(i);
    hash = Math.imul(hash, 0x01000193);
  }

  return AVATAR_PALETTE[(hash >>> 0) % AVATAR_PALETTE.length] ?? FALLBACK_TONE;
}