<!-- frontend/src/components/profile/TagChipInput.vue -->
<script setup lang="ts">
import { ref, computed, nextTick, onUnmounted, useId } from 'vue';
import { X, Plus, AlertCircle, Check } from 'lucide-vue-next';
import { getLensTheme } from '../../utils/lensTheme';
import { PROFILE_LIMITS } from '../../types/profile';
import type { ChatLens } from '../../types/chat';

export interface TagChipInputProps {
  modelValue: string[];
  label: string;
  activeLens?: ChatLens;
  placeholder?: string;
  helperText?: string;
  maxTags?: number;
  maxTagLength?: number;
  suggestions?: readonly string[];
  error?: string;
  disabled?: boolean;
  id?: string;
}

const props = withDefaults(defineProps<TagChipInputProps>(), {
  activeLens: 'PRO',
  placeholder: 'Type and press Enter...',
  helperText: undefined,
  maxTags: PROFILE_LIMITS.MAX_SKILLS,
  maxTagLength: PROFILE_LIMITS.MAX_TAG_LENGTH,
  suggestions: () => [],
  error: undefined,
  disabled: false,
  id: undefined,
});

const emit = defineEmits<{
  'update:modelValue': [tags: string[]];
}>();

const generatedId = useId();
const baseId = computed(() => props.id || `tag-chip-input-${generatedId}`);
const labelId = computed(() => `${baseId.value}-label`);
const inputId = computed(() => baseId.value);
const errorId = computed(() => `${baseId.value}-error`);
const helperId = computed(() => `${baseId.value}-helper`);
const noticeId = computed(() => `${baseId.value}-notice`);

const safeMaxTags = computed(() =>
  Number.isFinite(props.maxTags) && props.maxTags > 0
    ? Math.floor(props.maxTags)
    : PROFILE_LIMITS.MAX_SKILLS
);

const safeMaxTagLength = computed(() =>
  Number.isFinite(props.maxTagLength) && props.maxTagLength > 0
    ? Math.floor(props.maxTagLength)
    : PROFILE_LIMITS.MAX_TAG_LENGTH
);

const lensTheme = computed(() => getLensTheme(props.activeLens));

const rootRef = ref<HTMLElement | null>(null);
const inputRef = ref<HTMLInputElement | null>(null);
const removeBtnRefs = new Map<string, HTMLButtonElement>();
const draftTag = ref('');
const inlineNotice = ref<string | null>(null);
const highlightedTagKey = ref<string | null>(null);
const liveAnnouncement = ref('');
const isComposing = ref(false);

let noticeTimer: ReturnType<typeof setTimeout> | null = null;
let highlightTimer: ReturnType<typeof setTimeout> | null = null;
let isUnmounted = false;

const normalizeSpaces = (raw: string): string =>
  raw.normalize('NFC').trim().replace(/\s+/g, ' ');

const normalizeKey = (raw: string): string =>
  normalizeSpaces(raw).toLowerCase();

// Trunchiere sigură pe code points Unicode (evită tăierea emoji-urilor și spațiile trailing)
const cleanTag = (raw: string): string =>
  Array.from(normalizeSpaces(raw))
    .slice(0, safeMaxTagLength.value)
    .join('')
    .trimEnd();

const isAtLimit = computed(() => props.modelValue.length >= safeMaxTags.value);

const normalizedExistingSet = computed(
  () => new Set(props.modelValue.map((tag) => normalizeKey(tag)))
);

// Chei stabile în v-for (rezistente inclusiv dacă părintele ar pasa vreodată duplicate)
const renderedTags = computed(() => {
  const counts = new Map<string, number>();
  return props.modelValue.map((tag, index) => {
    const norm = normalizeKey(tag);
    const seenCount = counts.get(norm) ?? 0;
    counts.set(norm, seenCount + 1);
    return {
      value: tag,
      norm,
      index,
      key: seenCount === 0 ? norm : `${norm}__${seenCount}`,
    };
  });
});

// Sugestiile disponibile, deduplicate și filtrate live într-o singură parcurgere
const suggestionsState = computed(() => {
  if (isAtLimit.value || props.suggestions.length === 0) {
    return { items: [] as Array<{ label: string; key: string }>, isFiltering: false };
  }

  const seenSuggestions = new Set<string>();
  const unselected: Array<{ label: string; key: string }> = [];

  for (const rawItem of props.suggestions) {
    const label = normalizeSpaces(rawItem);
    const key = label.toLowerCase();
    if (!key || seenSuggestions.has(key) || normalizedExistingSet.value.has(key)) {
      continue;
    }
    seenSuggestions.add(key);
    unselected.push({ label, key });
  }

  const query = normalizeKey(draftTag.value);
  if (!query) {
    return { items: unselected, isFiltering: false };
  }

  const matched = unselected.filter((item) => item.key.includes(query));
  return matched.length > 0
    ? { items: matched, isFiltering: true }
    : { items: unselected, isFiltering: false };
});

// Referințe strict sincronizate cu elementele prezente real în DOM
const describedBy = computed(() => {
  const ids: string[] = [];
  if (props.error) ids.push(errorId.value);
  if (inlineNotice.value) ids.push(noticeId.value);
  if (!props.error && props.helperText) ids.push(helperId.value);
  return ids.length > 0 ? ids.join(' ') : undefined;
});

const setRemoveBtnRef = (key: string, el: unknown) => {
  if (el instanceof HTMLButtonElement) removeBtnRefs.set(key, el);
  else removeBtnRefs.delete(key);
};

const clearNotice = () => {
  inlineNotice.value = null;
  if (noticeTimer) {
    clearTimeout(noticeTimer);
    noticeTimer = null;
  }
};

const clearHighlight = () => {
  highlightedTagKey.value = null;
  if (highlightTimer) {
    clearTimeout(highlightTimer);
    highlightTimer = null;
  }
};

const announce = async (message: string) => {
  liveAnnouncement.value = '';
  await nextTick();
  if (!isUnmounted) {
    liveAnnouncement.value = message;
  }
};

const showNotice = (message: string, shouldAnnounce = true) => {
  inlineNotice.value = message;
  if (shouldAnnounce) {
    announce(message);
  }
  if (noticeTimer) clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => {
    inlineNotice.value = null;
    noticeTimer = null;
  }, 2600);
};

const flashDuplicateTag = (normKey: string) => {
  highlightedTagKey.value = normKey;
  if (highlightTimer) clearTimeout(highlightTimer);
  highlightTimer = setTimeout(() => {
    highlightedTagKey.value = null;
    highlightTimer = null;
  }, 900);
};

const focusLastRemoveBtn = () => {
  const lastTag = renderedTags.value[renderedTags.value.length - 1];
  const btn = lastTag ? removeBtnRefs.get(lastTag.key) : undefined;
  btn?.focus();
};

const focusInput = () => {
  if (props.disabled) return;
  if (isAtLimit.value) {
    focusLastRemoveBtn();
  } else {
    inputRef.value?.focus();
  }
};

const restoreFocusAfterAdd = () => {
  nextTick(() => {
    if (isUnmounted || props.disabled) return;
    focusInput();
  });
};

const addTags = (rawItems: string[]): void => {
  if (props.disabled) return;

  const next = [...props.modelValue];
  const seen = new Set(normalizedExistingSet.value);
  const added: string[] = [];
  let firstDuplicateKey: string | null = null;
  let hitLimit = false;

  for (const raw of rawItems) {
    const cleaned = cleanTag(raw);
    if (!cleaned) continue;

    const lower = normalizeKey(cleaned);
    if (seen.has(lower)) {
      if (!firstDuplicateKey) firstDuplicateKey = lower;
      continue;
    }

    if (next.length >= safeMaxTags.value) {
      hitLimit = true;
      break;
    }

    seen.add(lower);
    next.push(cleaned);
    added.push(cleaned);
  }

  const addedSummary =
    added.length === 1 ? `Added ${added[0]}.` : `Added ${added.length} items.`;

  if (added.length > 0) {
    emit('update:modelValue', next);
    clearNotice();
  }

  if (hitLimit) {
    const limitMsg = `Maximum of ${safeMaxTags.value} items reached.`;
    showNotice(limitMsg, false);
    announce(added.length > 0 ? `${addedSummary} ${limitMsg}` : limitMsg);
  } else if (firstDuplicateKey && added.length === 0) {
    flashDuplicateTag(firstDuplicateKey);
    showNotice('Already added.');
  } else if (added.length > 0) {
    announce(addedSummary);
  }
};

const commitDraft = (keepFocus = false) => {
  const raw = draftTag.value.trim();
  draftTag.value = '';
  if (!raw) return;

  addTags(raw.split(/[,;\n]+/));

  if (keepFocus) {
    restoreFocusAfterAdd();
  }
};

const handleSuggestionClick = (suggestion: string) => {
  if (props.disabled) return;
  addTags([suggestion]);
  draftTag.value = '';
  restoreFocusAfterAdd();
};

const removeTagAt = (index: number, restoreFocusTo: 'input' | 'adjacent' = 'adjacent') => {
  if (props.disabled) return;
  const removed = props.modelValue[index];
  if (removed === undefined) return;

  const next = props.modelValue.filter((_, i) => i !== index);
  emit('update:modelValue', next);
  clearNotice();
  announce(`Removed ${removed}`);

  nextTick(() => {
    if (isUnmounted || props.disabled) return;
    if (restoreFocusTo === 'input' || renderedTags.value.length === 0) {
      inputRef.value?.focus();
      return;
    }
    const targetIdx = Math.min(index, renderedTags.value.length - 1);
    const targetTag = renderedTags.value[targetIdx];
    const btn = targetTag ? removeBtnRefs.get(targetTag.key) : undefined;
    (btn ?? inputRef.value)?.focus();
  });
};

const handleKeyDown = (event: KeyboardEvent) => {
  if (
    isComposing.value ||
    event.isComposing ||
    event.key === 'Process' ||
    event.ctrlKey ||
    event.metaKey ||
    event.altKey ||
    props.disabled
  ) {
    return;
  }

  if (event.key === ',' || event.key === ';') {
    event.preventDefault();
    commitDraft(true);
    return;
  }

  if (event.key === 'Enter') {
    // Permite submit-ul nativ al formularului când input-ul este gol
    if (draftTag.value.length === 0) return;
    event.preventDefault();
    commitDraft(true);
    return;
  }

  if (event.key === 'Escape' && draftTag.value.length > 0) {
    event.preventDefault();
    draftTag.value = '';
    return;
  }

  if (
    event.key === 'Backspace' &&
    !event.repeat &&
    draftTag.value === '' &&
    props.modelValue.length > 0
  ) {
    event.preventDefault();
    removeTagAt(props.modelValue.length - 1, 'input');
  }
};

// Suport pentru tastaturi mobile (ex. Android/Gboard) unde keydown raportează 'Unidentified'
const handleInput = (event: Event) => {
  const inputEvent = event as InputEvent;
  if (isComposing.value || inputEvent.isComposing || props.disabled) return;

  const value = draftTag.value;
  if (!/[,;\n]/.test(value)) return;

  const parts = value.split(/[,;\n]/);
  const trailing = parts.pop() ?? '';
  const toCommit = parts.filter((part) => part.trim().length > 0);

  draftTag.value = trailing;
  if (toCommit.length > 0) {
    addTags(toCommit);
    restoreFocusAfterAdd();
  }
};

const handleCompositionEnd = (event: Event) => {
  isComposing.value = false;
  handleInput(event);
};

const handlePaste = (event: ClipboardEvent) => {
  if (props.disabled) return;
  const pasted = event.clipboardData?.getData('text') ?? '';
  if (!/[,;\n]/.test(pasted)) return;

  event.preventDefault();
  const input = inputRef.value;
  const start = input?.selectionStart ?? draftTag.value.length;
  const end = input?.selectionEnd ?? draftTag.value.length;
  const combined = `${draftTag.value.slice(0, start)}${pasted}${draftTag.value.slice(end)}`;

  draftTag.value = '';
  addTags(combined.split(/[,;\n]+/));
  restoreFocusAfterAdd();
};

const handleBlur = (event: FocusEvent) => {
  // Nu comite draft-ul dacă focusul se mută pe un control din interiorul componentei (Tab spre sugestii, buton Add, X)
  const nextFocused = event.relatedTarget as Node | null;
  if (nextFocused && rootRef.value?.contains(nextFocused)) {
    return;
  }
  commitDraft(false);
};

const handleContainerClick = (event: MouseEvent) => {
  if (props.disabled || isAtLimit.value) return;
  if (event.target instanceof Element && event.target.closest('button')) return;
  inputRef.value?.focus();
};

defineExpose({ focus: focusInput });

onUnmounted(() => {
  isUnmounted = true;
  removeBtnRefs.clear();
  clearNotice();
  clearHighlight();
});
</script>

<template>
  <div ref="rootRef" class="space-y-2">
    <!-- Label + Counter -->
    <div class="flex items-center justify-between gap-2">
      <label
        :id="labelId"
        :for="isAtLimit ? undefined : inputId"
        class="text-xs font-semibold text-slate-200"
      >
        {{ label }}
      </label>
      <span
        class="text-[11px] font-mono tabular-nums"
        :class="isAtLimit ? 'text-amber-400' : 'text-slate-500'"
      >
        {{ modelValue.length }} / {{ safeMaxTags }}
      </span>
    </div>

    <!-- Chips + Input Box -->
    <div
      role="group"
      :aria-labelledby="labelId"
      @click="handleContainerClick"
      class="min-h-[46px] w-full rounded-xl bg-slate-950/70 border px-2.5 py-2 flex flex-wrap items-center gap-1.5 transition-colors"
      :class="[
        error
          ? 'border-rose-500/50 focus-within:ring-2 focus-within:ring-rose-500/40'
          : `border-white/10 focus-within:border-white/25 focus-within:ring-2 ${lensTheme.ring}`,
        disabled ? 'opacity-50 cursor-not-allowed' : isAtLimit ? 'cursor-default' : 'cursor-text',
      ]"
    >
      <TransitionGroup name="chip-pop">
        <span
          v-for="tag in renderedTags"
          :key="tag.key"
          class="inline-flex items-center gap-1 pl-2.5 pr-1 py-1 rounded-full border text-xs font-medium max-w-full transition-[transform,box-shadow] duration-150 motion-reduce:transition-none"
          :class="[
            lensTheme.chip,
            highlightedTagKey === tag.norm
              ? 'ring-2 ring-amber-400/80 scale-[1.03] motion-reduce:transform-none'
              : '',
          ]"
        >
          <span class="truncate min-w-0">{{ tag.value }}</span>
          <button
            :ref="(el) => setRemoveBtnRef(tag.key, el)"
            type="button"
            :disabled="disabled"
            @click.stop="removeTagAt(tag.index, 'adjacent')"
            :aria-label="`Remove ${tag.value}`"
            class="w-5 h-5 rounded-full flex items-center justify-center hover:bg-white/15 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-1 focus-visible:ring-white/80 disabled:cursor-not-allowed shrink-0"
          >
            <X :size="11" aria-hidden="true" />
          </button>
        </span>
      </TransitionGroup>

      <div v-if="!isAtLimit" class="flex-1 min-w-[140px] flex items-center gap-1.5">
        <input
          :id="inputId"
          ref="inputRef"
          v-model="draftTag"
          type="text"
          autocomplete="off"
          enterkeyhint="done"
          :disabled="disabled"
          :maxlength="safeMaxTagLength"
          :placeholder="modelValue.length === 0 ? placeholder : 'Add another...'"
          :aria-invalid="Boolean(error)"
          :aria-describedby="describedBy"
          @keydown="handleKeyDown"
          @input="handleInput"
          @compositionstart="isComposing = true"
          @compositionend="handleCompositionEnd"
          @paste="handlePaste"
          @blur="handleBlur"
          class="w-full bg-transparent text-xs text-white placeholder:text-slate-500 py-1 px-1 outline-none disabled:cursor-not-allowed"
        />
        <button
          v-if="draftTag.trim().length > 0 && !disabled"
          type="button"
          @mousedown.prevent
          @click="commitDraft(true)"
          class="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-semibold text-white transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
        >
          <Plus :size="12" aria-hidden="true" />
          <span>Add</span>
        </button>
      </div>

      <span
        v-else
        class="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] text-amber-300/90"
      >
        <Check :size="12" aria-hidden="true" />
        <span>Limit reached</span>
      </span>
    </div>

    <!-- Inline Notice (duplicate / limit) -->
    <p v-if="inlineNotice" :id="noticeId" class="text-[11px] text-amber-300">
      {{ inlineNotice }}
    </p>

    <!-- Validation Error -->
    <p
      v-if="error"
      :id="errorId"
      role="alert"
      class="flex items-center gap-1.5 text-xs text-rose-400"
    >
      <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
      <span>{{ error }}</span>
    </p>

    <!-- Helper Text -->
    <p v-else-if="helperText" :id="helperId" class="text-[11px] text-slate-400">
      {{ helperText }}
    </p>

    <!-- Quick Suggestions (deduplicate și filtrate live, fără blur conflict) -->
    <div
      v-if="suggestionsState.items.length > 0 && !disabled"
      class="flex flex-wrap items-center gap-1.5 pt-0.5"
    >
      <span class="text-[11px] text-slate-500 mr-0.5">
        {{ suggestionsState.isFiltering ? 'Matching:' : 'Suggestions:' }}
      </span>
      <button
        v-for="suggestion in suggestionsState.items"
        :key="suggestion.key"
        type="button"
        @mousedown.prevent
        @click="handleSuggestionClick(suggestion.label)"
        class="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-slate-800/70 hover:bg-slate-800 border border-white/10 text-[11px] text-slate-300 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
      >
        <Plus :size="11" class="text-slate-400" aria-hidden="true" />
        <span>{{ suggestion.label }}</span>
      </button>
    </div>

    <span class="sr-only" aria-live="polite" aria-atomic="true">
      {{ liveAnnouncement }}
    </span>
  </div>
</template>

<style scoped>
.chip-pop-enter-active,
.chip-pop-leave-active {
  transition: opacity 0.14s ease, transform 0.14s ease;
}
.chip-pop-enter-from,
.chip-pop-leave-to {
  opacity: 0;
  transform: scale(0.88);
}

@media (prefers-reduced-motion: reduce) {
  .chip-pop-enter-active,
  .chip-pop-leave-active {
    transition: none;
  }
  .chip-pop-enter-from,
  .chip-pop-leave-to {
    transform: none;
  }
}
</style>