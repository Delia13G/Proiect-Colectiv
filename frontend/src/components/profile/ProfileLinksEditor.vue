<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted } from 'vue';
import { Plus, Trash2, Link2, AlertCircle } from 'lucide-vue-next';
import { createProfileItemId, normalizeExternalUrl } from '../../stores/useProfileStore';
import { getLensTheme } from '../../utils/lensTheme';
import { PROFILE_LIMITS, type ProfileLink } from '../../types/profile';
import type { ChatLens } from '../../types/chat';
import {
  LENS_FORM_ACCENTS,
  MAX_LINK_URL_LENGTH,
  counterClass,
  scrollIntoViewSafe,
} from './profileFormHelpers';

export interface KnownLinkHost {
  match: RegExp;
  label: string;
}

export interface ProfileLinksEditorProps {
  modelValue: ProfileLink[];
  lens: ChatLens;
  itemIdPrefix: string;
  errorId: string;
  title: string;
  subtitle: string;
  labelPlaceholder: string;
  urlPlaceholder: string;
  itemAriaPrefix?: string;
  knownHosts?: readonly KnownLinkHost[];
  error?: string;
  disabled?: boolean;
}

interface LinkValidationState {
  labelInvalid: boolean;
  urlInvalid: boolean;
  rowInvalid: boolean;
}

const VALID_LINK_STATE: LinkValidationState = {
  labelInvalid: false,
  urlInvalid: false,
  rowInvalid: false,
};

const props = withDefaults(defineProps<ProfileLinksEditorProps>(), {
  itemAriaPrefix: 'Link',
  knownHosts: () => [],
  error: undefined,
  disabled: false,
});

const emit = defineEmits<{
  'update:modelValue': [links: ProfileLink[]];
}>();

const lensTheme = computed(() => getLensTheme(props.lens));
const accent = computed(() => LENS_FORM_ACCENTS[props.lens]);
const canAddLink = computed(() => props.modelValue.length < PROFILE_LIMITS.MAX_LINKS);

const rootRef = ref<HTMLElement | null>(null);
const addLinkBtnRef = ref<HTMLButtonElement | null>(null);
const linkLabelRefs = new Map<string, HTMLInputElement>();
const linkUrlRefs = new Map<string, HTMLInputElement>();
const manuallyEditedLinkLabels = new Set<string>();
let isUnmounted = false;

watch(
  () => props.modelValue,
  (links) => {
    const activeIds = new Set(links.map((link) => link.id));
    for (const id of manuallyEditedLinkLabels) {
      if (!activeIds.has(id)) {
        manuallyEditedLinkLabels.delete(id);
      }
    }
  }
);

const linkValidationMap = computed(() => {
  const map = new Map<string, LinkValidationState>();
  if (!props.error) return map;

  for (const link of props.modelValue) {
    const label = link.label.trim();
    const url = link.url.trim();
    if (!label && !url) {
      map.set(link.id, VALID_LINK_STATE);
      continue;
    }
    const labelInvalid = !label;
    const urlInvalid = !url || !normalizeExternalUrl(url);
    map.set(link.id, {
      labelInvalid,
      urlInvalid,
      rowInvalid: labelInvalid || urlInvalid,
    });
  }

  return map;
});

const getLinkValidation = (id: string): LinkValidationState =>
  linkValidationMap.value.get(id) ?? VALID_LINK_STATE;

const setLinkLabelRef = (id: string, el: unknown) => {
  if (el instanceof HTMLInputElement) linkLabelRefs.set(id, el);
  else linkLabelRefs.delete(id);
};

const setLinkUrlRef = (id: string, el: unknown) => {
  if (el instanceof HTMLInputElement) linkUrlRefs.set(id, el);
  else linkUrlRefs.delete(id);
};

const inferLabelFromUrl = (rawUrl: string): string | null => {
  if (props.knownHosts.length === 0) return null;
  const normalized = normalizeExternalUrl(rawUrl);
  if (!normalized) return null;
  try {
    const hostname = new URL(normalized).hostname;
    const match = props.knownHosts.find((entry) => entry.match.test(hostname));
    return match ? match.label : null;
  } catch {
    return null;
  }
};

const addLink = () => {
  if (props.disabled || !canAddLink.value) return;
  const newId = createProfileItemId(props.itemIdPrefix);
  const next: ProfileLink[] = [...props.modelValue, { id: newId, label: '', url: '' }];
  emit('update:modelValue', next);
  nextTick(() => {
    if (!isUnmounted) linkLabelRefs.get(newId)?.focus();
  });
};

const updateLink = (id: string, field: 'label' | 'url', value: string) => {
  if (props.disabled) return;

  if (field === 'label') {
    manuallyEditedLinkLabels.add(id);
  }

  const next = props.modelValue.map((link) => {
    if (link.id !== id) return link;
    if (field === 'url' && !link.label.trim() && !manuallyEditedLinkLabels.has(id)) {
      const inferred = inferLabelFromUrl(value);
      if (inferred) {
        return { ...link, url: value, label: inferred };
      }
    }
    return { ...link, [field]: value };
  });
  emit('update:modelValue', next);
};

const removeLink = (id: string, index: number) => {
  if (props.disabled) return;
  manuallyEditedLinkLabels.delete(id);

  const next = props.modelValue.filter((link) => link.id !== id);
  emit('update:modelValue', next);

  nextTick(() => {
    if (isUnmounted) return;
    if (next.length === 0) {
      addLinkBtnRef.value?.focus();
      return;
    }
    const target = next[Math.min(index, next.length - 1)];
    if (target) {
      linkLabelRefs.get(target.id)?.focus();
    }
  });
};

const focusFirstInvalid = (): boolean => {
  const invalidLink = props.modelValue.find(
    (link) => getLinkValidation(link.id).rowInvalid
  );

  let targetEl: HTMLElement | null | undefined;
  if (invalidLink) {
    const state = getLinkValidation(invalidLink.id);
    targetEl = state.labelInvalid
      ? linkLabelRefs.get(invalidLink.id)
      : (linkUrlRefs.get(invalidLink.id) ?? linkLabelRefs.get(invalidLink.id));
  } else if (canAddLink.value && !props.disabled) {
    targetEl = addLinkBtnRef.value;
  } else if (props.modelValue[0]) {
    targetEl = linkLabelRefs.get(props.modelValue[0].id);
  } else {
    targetEl = rootRef.value;
  }

  if (!targetEl) return false;
  targetEl.focus();
  scrollIntoViewSafe(targetEl);
  return true;
};

defineExpose({ focusFirstInvalid });

onUnmounted(() => {
  isUnmounted = true;
  linkLabelRefs.clear();
  linkUrlRefs.clear();
  manuallyEditedLinkLabels.clear();
});
</script>

<template>
  <div ref="rootRef" tabindex="-1" class="space-y-3 outline-none">
    <div class="flex items-center justify-between gap-2">
      <div>
        <div class="flex items-center gap-2">
          <p class="text-xs font-semibold text-slate-200">{{ title }}</p>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.length, PROFILE_LIMITS.MAX_LINKS)"
          >
            {{ modelValue.length }}/{{ PROFILE_LIMITS.MAX_LINKS }}
          </span>
        </div>
        <p class="text-[11px] text-slate-400">{{ subtitle }}</p>
      </div>

      <button
        ref="addLinkBtnRef"
        type="button"
        :disabled="disabled || !canAddLink"
        @click="addLink"
        class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs font-semibold transition-colors cursor-pointer outline-none focus-visible:ring-2 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
        :class="accent.addBtn"
      >
        <Plus :size="14" aria-hidden="true" />
        <span>Add link</span>
      </button>
    </div>

    <div v-if="modelValue.length > 0" class="space-y-2.5">
      <div
        v-for="(link, idx) in modelValue"
        :key="link.id"
        class="flex flex-col sm:flex-row items-stretch sm:items-center gap-2 p-2.5 rounded-xl bg-slate-950/60 border transition-colors"
        :class="getLinkValidation(link.id).rowInvalid ? 'border-rose-500/50' : 'border-white/10'"
      >
        <input
          :ref="(el) => setLinkLabelRef(link.id, el)"
          type="text"
          autocomplete="off"
          :disabled="disabled"
          :maxlength="PROFILE_LIMITS.MAX_LINK_LABEL_LENGTH"
          :value="link.label"
          :aria-label="`${itemAriaPrefix} ${idx + 1} label`"
          :aria-invalid="getLinkValidation(link.id).labelInvalid"
          :aria-describedby="
            error && getLinkValidation(link.id).labelInvalid ? errorId : undefined
          "
          :placeholder="labelPlaceholder"
          @input="updateLink(link.id, 'label', ($event.target as HTMLInputElement).value)"
          class="sm:w-40 rounded-lg bg-slate-900/90 border px-3 py-2 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          :class="
            getLinkValidation(link.id).labelInvalid
              ? 'border-rose-500/50 focus:ring-rose-500/40'
              : `border-white/10 ${lensTheme.ring}`
          "
        />

        <div class="relative flex-1 min-w-0">
          <Link2
            :size="14"
            class="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :ref="(el) => setLinkUrlRef(link.id, el)"
            type="text"
            inputmode="url"
            autocomplete="off"
            autocapitalize="none"
            spellcheck="false"
            :disabled="disabled"
            :maxlength="MAX_LINK_URL_LENGTH"
            :value="link.url"
            :aria-label="`${itemAriaPrefix} ${idx + 1} URL`"
            :aria-invalid="getLinkValidation(link.id).urlInvalid"
            :aria-describedby="
              error && getLinkValidation(link.id).urlInvalid ? errorId : undefined
            "
            :placeholder="urlPlaceholder"
            @input="updateLink(link.id, 'url', ($event.target as HTMLInputElement).value)"
            class="w-full rounded-lg bg-slate-900/90 border py-2 pl-9 pr-3 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
            :class="
              getLinkValidation(link.id).urlInvalid
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>

        <button
          type="button"
          :disabled="disabled"
          @click="removeLink(link.id, idx)"
          :aria-label="`Remove link ${link.label.trim() || idx + 1}`"
          class="self-end sm:self-center min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
        >
          <Trash2 :size="15" aria-hidden="true" />
        </button>
      </div>
    </div>

    <p
      v-if="error"
      :id="errorId"
      role="alert"
      class="flex items-center gap-1.5 text-xs text-rose-400"
    >
      <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
      <span>{{ error }}</span>
    </p>
  </div>
</template>