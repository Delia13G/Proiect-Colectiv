import { ref, readonly } from 'vue';

const DRAFT_NAMESPACE = 'chat_draft';
const LEGACY_DRAFT_PREFIX = 'chat_draft_';
const DRAFT_DEBOUNCE_MS = 250;
const MAX_DRAFT_LENGTH = 10_000;
const MAX_STORED_DRAFTS = 50;

interface PendingWrite {
  value: string;
  timer: ReturnType<typeof setTimeout>;
}

const draftsState = ref<Record<string, string>>({});
const pendingWrites = new Map<string, PendingWrite>();

let activeUserScope = 'default';
let isInitialized = false;

const normalizeChatKey = (chatId: string | number): string => String(chatId).trim();

const normalizeUserScope = (userId?: string | number | null): string => {
  const cleaned = String(userId ?? '')
    .trim()
    .replace(/[:\s]+/g, '_');
  return cleaned || 'default';
};

const getActivePrefix = (): string => `${DRAFT_NAMESPACE}:${activeUserScope}:`;
const toStorageKey = (id: string): string => `${getActivePrefix()}${id}`;

const clampDraftValue = (value: string): string =>
  value.length > MAX_DRAFT_LENGTH ? value.slice(0, MAX_DRAFT_LENGTH) : value;

const cancelAllPendingWrites = () => {
  for (const pending of pendingWrites.values()) {
    clearTimeout(pending.timer);
  }
  pendingWrites.clear();
};

const enforceDraftCap = (excludeKey?: string) => {
  if (typeof localStorage === 'undefined') return;
  const prefix = getActivePrefix();
  const keys: string[] = [];

  try {
    for (let i = 0; i < localStorage.length; i++) {
      const key = localStorage.key(i);
      if (key && key.startsWith(prefix)) {
        keys.push(key);
      }
    }

    if (keys.length <= MAX_STORED_DRAFTS) return;

    let excess = keys.length - MAX_STORED_DRAFTS;
    for (const key of keys) {
      if (excess <= 0) break;
      if (key === excludeKey) continue;
      localStorage.removeItem(key);
      const id = key.slice(prefix.length);
      if (id in draftsState.value) {
        const next = { ...draftsState.value };
        delete next[id];
        draftsState.value = next;
      }
      excess--;
    }
  } catch {
    // Ignore storage access errors
  }
};

const commitToStorage = (id: string, value: string) => {
  if (!id || typeof localStorage === 'undefined') return;
  const storageKey = toStorageKey(id);
  try {
    if (value.trim().length > 0) {
      localStorage.setItem(storageKey, clampDraftValue(value));
      enforceDraftCap(storageKey);
    } else {
      localStorage.removeItem(storageKey);
    }
  } catch {
    // Ignore quota or private-mode errors
  }
};

const hydrateFromStorage = () => {
  if (typeof localStorage === 'undefined') {
    draftsState.value = {};
    return;
  }

  const prefix = getActivePrefix();
  try {
    const hydrated: Record<string, string> = {};
    for (let i = 0; i < localStorage.length; i++) {
      const key = localStorage.key(i);
      if (!key || !key.startsWith(prefix)) continue;
      const id = key.slice(prefix.length).trim();
      if (!id) continue;
      const value = localStorage.getItem(key);
      if (value && value.trim().length > 0) {
        hydrated[id] = clampDraftValue(value);
      }
    }
    draftsState.value = hydrated;
  } catch {
    draftsState.value = {};
  }
};

const flushDraft = (chatId?: string | number) => {
  if (chatId !== undefined) {
    const id = normalizeChatKey(chatId);
    if (!id) return;
    const pending = pendingWrites.get(id);
    if (!pending) return;
    clearTimeout(pending.timer);
    pendingWrites.delete(id);
    commitToStorage(id, pending.value);
    return;
  }

  for (const [id, pending] of pendingWrites.entries()) {
    clearTimeout(pending.timer);
    commitToStorage(id, pending.value);
  }
  pendingWrites.clear();
};

const handleStorageEvent = (event: StorageEvent) => {
  if (
    event.storageArea &&
    typeof localStorage !== 'undefined' &&
    event.storageArea !== localStorage
  ) {
    return;
  }

  if (event.key === null) {
    cancelAllPendingWrites();
    draftsState.value = {};
    return;
  }

  const prefix = getActivePrefix();
  if (!event.key.startsWith(prefix)) return;

  const id = event.key.slice(prefix.length).trim();
  if (!id) return;

  const pending = pendingWrites.get(id);
  if (pending) {
    clearTimeout(pending.timer);
    pendingWrites.delete(id);
  }

  const next = { ...draftsState.value };
  if (event.newValue && event.newValue.trim().length > 0) {
    next[id] = clampDraftValue(event.newValue);
  } else {
    delete next[id];
  }
  draftsState.value = next;
};

const handlePageHide = () => {
  flushDraft();
};

const handleVisibilityChange = () => {
  if (typeof document !== 'undefined' && document.visibilityState === 'hidden') {
    flushDraft();
  }
};

const ensureInitialized = () => {
  if (isInitialized || typeof window === 'undefined') return;
  isInitialized = true;

  hydrateFromStorage();

  window.addEventListener('storage', handleStorageEvent);
  window.addEventListener('pagehide', handlePageHide);
  if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', handleVisibilityChange);
  }
};

const disposeDraftListeners = () => {
  if (!isInitialized) return;
  flushDraft();
  isInitialized = false;

  if (typeof window !== 'undefined') {
    window.removeEventListener('storage', handleStorageEvent);
    window.removeEventListener('pagehide', handlePageHide);
  }
  if (typeof document !== 'undefined') {
    document.removeEventListener('visibilitychange', handleVisibilityChange);
  }
};

const setDraftUserScope = (userId?: string | number | null) => {
  ensureInitialized();
  const nextScope = normalizeUserScope(userId);
  if (nextScope === activeUserScope) return;

  flushDraft();
  activeUserScope = nextScope;
  hydrateFromStorage();
};

const getDraft = (chatId: string | number): string => {
  ensureInitialized();
  const id = normalizeChatKey(chatId);
  if (!id) return '';
  return draftsState.value[id] ?? '';
};

const setDraft = (chatId: string | number, value: string) => {
  ensureInitialized();
  const id = normalizeChatKey(chatId);
  if (!id) return;

  const clamped = clampDraftValue(value);
  const hasContent = clamped.trim().length > 0;
  const normalized = hasContent ? clamped : '';
  const current = draftsState.value[id] ?? '';

  if (normalized === current && !pendingWrites.has(id)) {
    return;
  }

  if (hasContent) {
    if (draftsState.value[id] !== normalized) {
      draftsState.value = { ...draftsState.value, [id]: normalized };
    }
  } else if (id in draftsState.value) {
    const next = { ...draftsState.value };
    delete next[id];
    draftsState.value = next;
  }

  const existing = pendingWrites.get(id);
  if (existing) clearTimeout(existing.timer);

  const timer = setTimeout(() => {
    pendingWrites.delete(id);
    commitToStorage(id, normalized);
  }, DRAFT_DEBOUNCE_MS);

  pendingWrites.set(id, { value: normalized, timer });
};

const clearDraft = (chatId: string | number) => {
  ensureInitialized();
  const id = normalizeChatKey(chatId);
  if (!id) return;

  const pending = pendingWrites.get(id);
  if (pending) {
    clearTimeout(pending.timer);
    pendingWrites.delete(id);
  }

  if (id in draftsState.value) {
    const next = { ...draftsState.value };
    delete next[id];
    draftsState.value = next;
  }

  commitToStorage(id, '');
};

const clearAllDrafts = (allScopes = false) => {
  ensureInitialized();
  cancelAllPendingWrites();
  draftsState.value = {};

  if (typeof localStorage === 'undefined') return;
  const activePrefix = getActivePrefix();

  try {
    const keysToRemove: string[] = [];
    for (let i = 0; i < localStorage.length; i++) {
      const key = localStorage.key(i);
      if (!key) continue;
      if (allScopes) {
        if (key.startsWith(`${DRAFT_NAMESPACE}:`) || key.startsWith(LEGACY_DRAFT_PREFIX)) {
          keysToRemove.push(key);
        }
      } else if (key.startsWith(activePrefix) || key.startsWith(LEGACY_DRAFT_PREFIX)) {
        keysToRemove.push(key);
      }
    }
    for (const key of keysToRemove) {
      localStorage.removeItem(key);
    }
  } catch {
    // Ignore storage access errors
  }
};

export function useChatDrafts() {
  ensureInitialized();
  return {
    drafts: readonly(draftsState),
    getDraft,
    setDraft,
    clearDraft,
    clearAllDrafts,
    flushDraft,
    setDraftUserScope,
    disposeDraftListeners,
  };
}