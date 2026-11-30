<!-- frontend/src/components/profile/ProProfileForm.vue -->
<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue';
import {
  Briefcase,
  Camera,
  RotateCcw,
  Plus,
  Trash2,
  Link2,
  Building2,
  AlertCircle,
  PauseCircle,
  Check,
  Upload,
} from 'lucide-vue-next';
import TagChipInput from './TagChipInput.vue';
import { createProfileItemId, normalizeExternalUrl } from '../../stores/useProfileStore';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { getLensTheme } from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import {
  PRO_AVAILABILITY_OPTIONS,
  PROFILE_IMAGE_ACCEPT,
  PROFILE_LIMITS,
  type ProLensProfile,
  type ProfileLink,
  type ProfileValidationErrors,
} from '../../types/profile';

export type ProFieldKey = keyof ProfileValidationErrors['PRO'];

export interface ProProfileFormProps {
  modelValue: ProLensProfile;
  defaultAvatarUrl?: string | null;
  displayName?: string;
  errors?: ProfileValidationErrors['PRO'];
  avatarError?: string | null;
  disabled?: boolean;
  idPrefix?: string;
}

const PRO_SKILL_SUGGESTIONS: readonly string[] = [
  'Vue 3',
  'TypeScript',
  'Java',
  'Quarkus',
  'Python',
  'PostgreSQL',
  'Docker',
  'UI/UX',
  'Machine Learning',
  'Cybersecurity',
] as const;

const KNOWN_LINK_HOSTS: ReadonlyArray<{ match: RegExp; label: string }> = [
  { match: /(^|\.)github\.com$/i, label: 'GitHub' },
  { match: /(^|\.)gitlab\.com$/i, label: 'GitLab' },
  { match: /(^|\.)linkedin\.com$/i, label: 'LinkedIn' },
  { match: /(^|\.)behance\.net$/i, label: 'Behance' },
  { match: /(^|\.)dribbble\.com$/i, label: 'Dribbble' },
  { match: /(^|\.)kaggle\.com$/i, label: 'Kaggle' },
  { match: /(^|\.)leetcode\.com$/i, label: 'LeetCode' },
];

let instanceSeq = 0;

const props = withDefaults(defineProps<ProProfileFormProps>(), {
  defaultAvatarUrl: null,
  displayName: 'User',
  errors: () => ({}),
  avatarError: null,
  disabled: false,
  idPrefix: undefined,
});

const emit = defineEmits<{
  'update:modelValue': [value: ProLensProfile];
  'upload-avatar': [file: File];
  'clear-avatar': [];
}>();

const instanceId = ++instanceSeq;
const prefix = computed(() => props.idPrefix || `pro-profile-${instanceId}`);
const availabilityName = computed(() => `${prefix.value}-availability`);

const fieldId = (field: ProFieldKey) => `${prefix.value}-${field}`;
const errorId = (field: ProFieldKey) => `${prefix.value}-${field}-err`;

const lensTheme = computed(() => getLensTheme('PRO'));

const fileInputRef = ref<HTMLInputElement | null>(null);
const uploadBtnRef = ref<HTMLButtonElement | null>(null);
const avatarImgRef = ref<HTMLImageElement | null>(null);
const headlineInputRef = ref<HTMLInputElement | null>(null);
const organizationInputRef = ref<HTMLInputElement | null>(null);
const bioTextareaRef = ref<HTMLTextAreaElement | null>(null);
const skillsInputRef = ref<InstanceType<typeof TagChipInput> | null>(null);
const addLinkBtnRef = ref<HTMLButtonElement | null>(null);
const linkLabelRefs = new Map<string, HTMLInputElement>();

const avatarFailed = ref(false);
const isDraggingFile = ref(false);
let dragDepth = 0;
let isUnmounted = false;

const hasCustomAvatar = computed(() => Boolean(props.modelValue.avatarOverrideUrl));

const safeEffectiveAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.modelValue.avatarOverrideUrl ?? props.defaultAvatarUrl, {
    allowBlob: true,
    allowRelative: true,
  })
);

const syncCachedAvatarError = async () => {
  if (!safeEffectiveAvatarUrl.value || avatarFailed.value) return;
  await nextTick();
  if (isUnmounted) return;
  const img = avatarImgRef.value;
  if (img && img.complete && img.naturalWidth === 0) {
    avatarFailed.value = true;
  }
};

watch(safeEffectiveAvatarUrl, () => {
  avatarFailed.value = false;
  syncCachedAvatarError();
});

const hasValidAvatar = computed(() => Boolean(safeEffectiveAvatarUrl.value) && !avatarFailed.value);
const avatarTone = computed(() => getAvatarTone(props.displayName));
const avatarInitials = computed(() => getAvatarInitials(props.displayName, 2) || '?');

const canAddLink = computed(() => props.modelValue.links.length < PROFILE_LIMITS.MAX_LINKS);

const counterClass = (length: number, max: number): string => {
  if (length >= max) return 'text-amber-400';
  if (length >= Math.floor(max * 0.9)) return 'text-amber-300/80';
  return 'text-slate-500';
};

const setLinkLabelRef = (id: string, el: unknown) => {
  if (el instanceof HTMLInputElement) linkLabelRefs.set(id, el);
  else linkLabelRefs.delete(id);
};

const patchPro = <K extends keyof ProLensProfile>(key: K, value: ProLensProfile[K]) => {
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const openFilePicker = () => {
  if (props.disabled) return;
  fileInputRef.value?.click();
};

const handleAvatarSelect = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || props.disabled) return;
  emit('upload-avatar', file);
};

const handleClearAvatar = () => {
  if (props.disabled) return;
  emit('clear-avatar');
  nextTick(() => {
    if (!isUnmounted) uploadBtnRef.value?.focus();
  });
};

const hasFilePayload = (event: DragEvent): boolean =>
  Boolean(event.dataTransfer && Array.from(event.dataTransfer.types).includes('Files'));

const handleDragEnter = (event: DragEvent) => {
  if (props.disabled || !hasFilePayload(event)) return;
  dragDepth++;
  isDraggingFile.value = true;
};

const handleDragOver = (event: DragEvent) => {
  if (props.disabled || !hasFilePayload(event)) return;
  if (event.dataTransfer) {
    event.dataTransfer.dropEffect = 'copy';
  }
};

const handleDragLeave = () => {
  if (dragDepth === 0) return;
  dragDepth = Math.max(0, dragDepth - 1);
  if (dragDepth === 0) {
    isDraggingFile.value = false;
  }
};

const handleDrop = (event: DragEvent) => {
  dragDepth = 0;
  isDraggingFile.value = false;
  if (props.disabled) return;

  const files = event.dataTransfer?.files;
  if (!files || files.length === 0) return;
  const candidate = Array.from(files).find((f) => f.type.startsWith('image/')) ?? files[0];
  if (candidate) {
    emit('upload-avatar', candidate);
  }
};

const inferLabelFromUrl = (rawUrl: string): string | null => {
  const normalized = normalizeExternalUrl(rawUrl);
  if (!normalized) return null;
  try {
    const hostname = new URL(normalized).hostname;
    const match = KNOWN_LINK_HOSTS.find((entry) => entry.match.test(hostname));
    return match ? match.label : null;
  } catch {
    return null;
  }
};

const isLinkRowInvalid = (link: ProfileLink): boolean => {
  if (!props.errors.links) return false;
  const label = link.label.trim();
  const url = link.url.trim();
  if (!label && !url) return false;
  return !label || !url || !normalizeExternalUrl(url);
};

const addLink = () => {
  if (props.disabled || !canAddLink.value) return;
  const newId = createProfileItemId('pro-link');
  const next: ProfileLink[] = [
    ...props.modelValue.links,
    { id: newId, label: '', url: '' },
  ];
  patchPro('links', next);
  nextTick(() => {
    if (!isUnmounted) linkLabelRefs.get(newId)?.focus();
  });
};

const updateLink = (id: string, field: 'label' | 'url', value: string) => {
  const next = props.modelValue.links.map((link) => {
    if (link.id !== id) return link;
    if (field === 'url' && !link.label.trim()) {
      const inferred = inferLabelFromUrl(value);
      if (inferred) {
        return { ...link, url: value, label: inferred };
      }
    }
    return { ...link, [field]: value };
  });
  patchPro('links', next);
};

const removeLink = (id: string, index: number) => {
  if (props.disabled) return;
  const next = props.modelValue.links.filter((link) => link.id !== id);
  patchPro('links', next);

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

const focusFirstError = (): boolean => {
  if (props.errors.headline && headlineInputRef.value) {
    headlineInputRef.value.focus();
    headlineInputRef.value.scrollIntoView({ behavior: 'smooth', block: 'center' });
    return true;
  }
  if (props.errors.organization && organizationInputRef.value) {
    organizationInputRef.value.focus();
    organizationInputRef.value.scrollIntoView({ behavior: 'smooth', block: 'center' });
    return true;
  }
  if (props.errors.bio && bioTextareaRef.value) {
    bioTextareaRef.value.focus();
    bioTextareaRef.value.scrollIntoView({ behavior: 'smooth', block: 'center' });
    return true;
  }
  if (props.errors.skills && skillsInputRef.value) {
    skillsInputRef.value.focus();
    return true;
  }
  if (props.errors.links) {
    const invalidLink = props.modelValue.links.find((l) => isLinkRowInvalid(l));
    const el = invalidLink ? linkLabelRefs.get(invalidLink.id) : addLinkBtnRef.value;
    if (el) {
      el.focus();
      el.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return true;
    }
  }
  return false;
};

defineExpose({ focusFirstError });

onMounted(syncCachedAvatarError);

onUnmounted(() => {
  isUnmounted = true;
  linkLabelRefs.clear();
});
</script>

<template>
  <div class="space-y-6">
    <!-- Header & Active/Paused Switch -->
    <div
      class="flex flex-wrap items-center justify-between gap-4 pb-4 border-b border-white/10"
    >
      <div class="flex items-center gap-3 min-w-0">
        <div
          class="w-10 h-10 rounded-xl border flex items-center justify-center shrink-0"
          :class="lensTheme.soft"
        >
          <Briefcase :size="19" aria-hidden="true" />
        </div>
        <div class="min-w-0">
          <h3 class="text-base font-bold text-white">PRO Identity</h3>
          <p class="text-xs text-slate-400">
            Visible to teammates, project founders, and mentors in the PRO workspace.
          </p>
        </div>
      </div>

      <div class="flex items-center gap-2.5 shrink-0">
        <span
          class="text-xs font-semibold"
          :class="modelValue.isActive ? 'text-indigo-300' : 'text-slate-400'"
        >
          {{ modelValue.isActive ? 'Active' : 'Paused' }}
        </span>
        <button
          type="button"
          role="switch"
          :aria-checked="modelValue.isActive"
          aria-label="Toggle PRO profile visibility"
          :disabled="disabled"
          @click="patchPro('isActive', !modelValue.isActive)"
          class="relative inline-flex h-6 w-11 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
          :class="
            modelValue.isActive
              ? 'bg-indigo-500 border-indigo-400/60'
              : 'bg-slate-800 border-white/15'
          "
        >
          <span
            aria-hidden="true"
            class="inline-block h-4 w-4 rounded-full bg-white shadow-sm transition-transform duration-200 motion-reduce:transition-none"
            :class="modelValue.isActive ? 'translate-x-5' : 'translate-x-1'"
          />
        </button>
      </div>
    </div>

    <!-- Paused Notice -->
    <div
      v-if="!modelValue.isActive"
      class="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl bg-slate-800/70 border border-white/10 text-xs text-slate-300"
    >
      <PauseCircle :size="16" class="text-slate-400 shrink-0 mt-0.5" aria-hidden="true" />
      <p>
        Your <strong class="text-white">PRO</strong> profile is currently paused and hidden from
        discovery. You can still polish your details and turn it back on anytime.
      </p>
    </div>

    <!-- Optional Dedicated PRO Avatar (Click + Drag & Drop) -->
    <div
      @dragenter.prevent="handleDragEnter"
      @dragover.prevent="handleDragOver"
      @dragleave="handleDragLeave"
      @drop.prevent="handleDrop"
      class="flex flex-col sm:flex-row sm:items-center gap-4 p-4 rounded-xl border transition-colors duration-200 motion-reduce:transition-none"
      :class="
        isDraggingFile
          ? 'bg-indigo-500/10 border-dashed border-indigo-400/60'
          : 'bg-slate-950/50 border-white/10'
      "
    >
      <button
        type="button"
        :disabled="disabled"
        @click="openFilePicker"
        :aria-label="hasCustomAvatar ? 'Replace PRO profile photo' : 'Upload custom PRO profile photo'"
        class="group relative w-16 h-16 rounded-xl overflow-hidden border shadow-md flex items-center justify-center text-base font-bold shrink-0 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
        :class="
          hasValidAvatar
            ? 'bg-slate-800 border-white/15'
            : `${avatarTone.surface} ${avatarTone.border}`
        "
      >
        <img
          v-if="hasValidAvatar"
          ref="avatarImgRef"
          :key="safeEffectiveAvatarUrl!"
          :src="safeEffectiveAvatarUrl!"
          width="64"
          height="64"
          loading="lazy"
          decoding="async"
          referrerpolicy="no-referrer"
          draggable="false"
          alt=""
          @error="avatarFailed = true"
          class="w-full h-full object-cover"
        />
        <span v-else aria-hidden="true">{{ avatarInitials }}</span>

        <span
          aria-hidden="true"
          class="absolute inset-0 bg-slate-950/60 flex items-center justify-center text-white transition-opacity duration-150 motion-reduce:transition-none"
          :class="isDraggingFile ? 'opacity-100' : 'opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100'"
        >
          <Upload v-if="isDraggingFile" :size="18" />
          <Camera v-else :size="18" />
        </span>
      </button>

      <div class="flex-1 min-w-0 space-y-2">
        <div class="flex flex-wrap items-center gap-2">
          <p class="text-xs font-semibold text-white">PRO profile photo</p>
          <span
            class="px-2 py-0.5 rounded-full text-[10px] font-medium border"
            :class="
              hasCustomAvatar
                ? lensTheme.chip
                : 'bg-slate-800/80 border-white/10 text-slate-400'
            "
          >
            {{ hasCustomAvatar ? 'Custom PRO photo' : 'Using default photo' }}
          </span>
        </div>

        <p class="text-[11px] text-slate-400">
          Prefer a more formal headshot for PRO? Drop an image here or upload one just for this lens.
        </p>

        <div class="flex flex-wrap items-center gap-2">
          <input
            ref="fileInputRef"
            type="file"
            :accept="PROFILE_IMAGE_ACCEPT"
            :disabled="disabled"
            class="hidden"
            @change="handleAvatarSelect"
          />

          <button
            ref="uploadBtnRef"
            type="button"
            :disabled="disabled"
            @click="openFilePicker"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 border border-white/10 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-50"
          >
            <Camera :size="13" aria-hidden="true" />
            <span>{{ hasCustomAvatar ? 'Replace photo' : 'Use custom photo' }}</span>
          </button>

          <button
            v-if="hasCustomAvatar"
            type="button"
            :disabled="disabled"
            @click="handleClearAvatar"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-medium text-slate-300 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50"
          >
            <RotateCcw :size="13" aria-hidden="true" />
            <span>Use default</span>
          </button>
        </div>

        <p v-if="avatarError" role="alert" class="flex items-center gap-1.5 text-xs text-rose-400">
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ avatarError }}</span>
        </p>
        <p
          v-else-if="hasCustomAvatar && avatarFailed"
          role="status"
          class="flex items-center gap-1.5 text-[11px] text-amber-300"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>Custom photo couldn't be loaded. Replace it or revert to default.</span>
        </p>
      </div>
    </div>

    <!-- Headline & Organization -->
    <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('headline')" class="text-xs font-semibold text-slate-200">
            Headline / Role <span v-if="modelValue.isActive" class="text-rose-400" aria-hidden="true">*</span>
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.headline.length, PROFILE_LIMITS.MAX_HEADLINE_LENGTH)"
          >
            {{ modelValue.headline.length }}/{{ PROFILE_LIMITS.MAX_HEADLINE_LENGTH }}
          </span>
        </div>
        <input
          :id="fieldId('headline')"
          ref="headlineInputRef"
          type="text"
          autocomplete="organization-title"
          :aria-required="modelValue.isActive ? 'true' : undefined"
          :disabled="disabled"
          :maxlength="PROFILE_LIMITS.MAX_HEADLINE_LENGTH"
          :value="modelValue.headline"
          :aria-invalid="Boolean(errors.headline)"
          :aria-describedby="errors.headline ? errorId('headline') : undefined"
          placeholder="e.g. Full-Stack CS Student · Vue 3 & Java"
          @input="patchPro('headline', ($event.target as HTMLInputElement).value)"
          class="w-full rounded-xl bg-slate-950/70 border py-2.5 px-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
          :class="
            errors.headline
              ? 'border-rose-500/50 focus:ring-rose-500/40'
              : `border-white/10 ${lensTheme.ring}`
          "
        />
        <p
          v-if="errors.headline"
          :id="errorId('headline')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.headline }}</span>
        </p>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('organization')" class="text-xs font-semibold text-slate-200">
            Company / Faculty Group
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.organization.length, PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH)"
          >
            {{ modelValue.organization.length }}/{{ PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH }}
          </span>
        </div>
        <div class="relative">
          <Building2
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('organization')"
            ref="organizationInputRef"
            type="text"
            autocomplete="organization"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH"
            :value="modelValue.organization"
            :aria-invalid="Boolean(errors.organization)"
            :aria-describedby="errors.organization ? errorId('organization') : undefined"
            placeholder="e.g. UBB · Group 832 or Acme Labs"
            @input="patchPro('organization', ($event.target as HTMLInputElement).value)"
            class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.organization
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>
        <p
          v-if="errors.organization"
          :id="errorId('organization')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.organization }}</span>
        </p>
      </div>
    </div>

    <!-- Availability Radio Cards -->
    <fieldset class="space-y-2.5" :disabled="disabled">
      <legend class="text-xs font-semibold text-slate-200">Availability status</legend>
      <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        <label
          v-for="option in PRO_AVAILABILITY_OPTIONS"
          :key="option.value"
          class="relative flex items-start gap-2.5 p-3 rounded-xl border transition-colors cursor-pointer select-none focus-within:ring-2 focus-within:ring-indigo-400"
          :class="[
            modelValue.availability === option.value
              ? 'bg-indigo-500/12 border-indigo-400/45 text-white'
              : 'bg-slate-950/50 border-white/10 text-slate-300 hover:bg-slate-800/50',
            disabled ? 'opacity-50 cursor-not-allowed' : '',
          ]"
        >
          <input
            type="radio"
            :name="availabilityName"
            class="sr-only"
            :value="option.value"
            :checked="modelValue.availability === option.value"
            @change="patchPro('availability', option.value)"
          />
          <span
            class="mt-0.5 w-4 h-4 rounded-full border flex items-center justify-center shrink-0 transition-colors"
            :class="
              modelValue.availability === option.value
                ? 'bg-indigo-500 border-indigo-400 text-white'
                : 'border-slate-600 bg-slate-900'
            "
            aria-hidden="true"
          >
            <Check v-if="modelValue.availability === option.value" :size="10" />
          </span>
          <span class="min-w-0">
            <span class="block text-xs font-semibold">{{ option.label }}</span>
            <span v-if="option.description" class="block text-[11px] text-slate-400 mt-0.5">
              {{ option.description }}
            </span>
          </span>
        </label>
      </div>
    </fieldset>

    <!-- Professional Bio -->
    <div class="space-y-1.5">
      <div class="flex items-center justify-between gap-2">
        <label :for="fieldId('bio')" class="text-xs font-semibold text-slate-200">
          Professional bio
        </label>
        <span
          class="text-[10px] font-mono tabular-nums"
          :class="counterClass(modelValue.bio.length, PROFILE_LIMITS.MAX_BIO_LENGTH)"
        >
          {{ modelValue.bio.length }}/{{ PROFILE_LIMITS.MAX_BIO_LENGTH }}
        </span>
      </div>
      <textarea
        :id="fieldId('bio')"
        ref="bioTextareaRef"
        rows="3"
        :disabled="disabled"
        :maxlength="PROFILE_LIMITS.MAX_BIO_LENGTH"
        :value="modelValue.bio"
        :aria-invalid="Boolean(errors.bio)"
        :aria-describedby="errors.bio ? errorId('bio') : undefined"
        placeholder="Summarize your technical focus, projects you're proud of, or what you want to build next..."
        @input="patchPro('bio', ($event.target as HTMLTextAreaElement).value)"
        class="w-full rounded-xl bg-slate-950/70 border p-3 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none disabled:opacity-50"
        :class="
          errors.bio
            ? 'border-rose-500/50 focus:ring-rose-500/40'
            : `border-white/10 ${lensTheme.ring}`
        "
      />
      <p
        v-if="errors.bio"
        :id="errorId('bio')"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.bio }}</span>
      </p>
    </div>

    <!-- Skills -->
    <TagChipInput
      :id="fieldId('skills')"
      ref="skillsInputRef"
      active-lens="PRO"
      label="Skills & Tech Stack"
      placeholder="e.g. Vue 3, Quarkus, PostgreSQL..."
      helper-text="Press Enter or comma to add. Up to 12 skills."
      :model-value="modelValue.skills"
      :max-tags="PROFILE_LIMITS.MAX_SKILLS"
      :suggestions="PRO_SKILL_SUGGESTIONS"
      :error="errors.skills"
      :disabled="disabled"
      @update:model-value="patchPro('skills', $event)"
    />

    <!-- Portfolio & Profile Links -->
    <div class="space-y-3">
      <div class="flex items-center justify-between gap-2">
        <div>
          <div class="flex items-center gap-2">
            <p class="text-xs font-semibold text-slate-200">Links & Portfolio</p>
            <span class="text-[10px] font-mono tabular-nums text-slate-500">
              {{ modelValue.links.length }}/{{ PROFILE_LIMITS.MAX_LINKS }}
            </span>
          </div>
          <p class="text-[11px] text-slate-400">
            GitHub, LinkedIn, personal site, or resume.
          </p>
        </div>

        <button
          ref="addLinkBtnRef"
          type="button"
          :disabled="disabled || !canAddLink"
          @click="addLink"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-indigo-500/15 hover:bg-indigo-500/25 border border-indigo-400/30 text-xs font-semibold text-indigo-300 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>Add link</span>
        </button>
      </div>

      <div v-if="modelValue.links.length > 0" class="space-y-2.5">
        <div
          v-for="(link, idx) in modelValue.links"
          :key="link.id"
          class="flex flex-col sm:flex-row items-stretch sm:items-center gap-2 p-2.5 rounded-xl bg-slate-950/60 border transition-colors"
          :class="isLinkRowInvalid(link) ? 'border-rose-500/50' : 'border-white/10'"
        >
          <input
            :ref="(el) => setLinkLabelRef(link.id, el)"
            type="text"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_LINK_LABEL_LENGTH"
            :value="link.label"
            :aria-label="`Link ${idx + 1} label`"
            :aria-invalid="isLinkRowInvalid(link)"
            placeholder="Label (e.g. GitHub)"
            @input="updateLink(link.id, 'label', ($event.target as HTMLInputElement).value)"
            class="sm:w-40 rounded-lg bg-slate-900/90 border border-white/10 px-3 py-2 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="lensTheme.ring"
          />

          <div class="relative flex-1 min-w-0">
            <Link2
              :size="14"
              class="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-500"
              aria-hidden="true"
            />
            <input
              type="url"
              inputmode="url"
              autocapitalize="none"
              spellcheck="false"
              :disabled="disabled"
              :value="link.url"
              :aria-label="`Link ${idx + 1} URL`"
              :aria-invalid="isLinkRowInvalid(link)"
              placeholder="https://github.com/username"
              @input="updateLink(link.id, 'url', ($event.target as HTMLInputElement).value)"
              class="w-full rounded-lg bg-slate-900/90 border border-white/10 py-2 pl-9 pr-3 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
              :class="lensTheme.ring"
            />
          </div>

          <button
            type="button"
            :disabled="disabled"
            @click="removeLink(link.id, idx)"
            :aria-label="`Remove link ${link.label || idx + 1}`"
            class="self-end sm:self-center min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40"
          >
            <Trash2 :size="15" aria-hidden="true" />
          </button>
        </div>
      </div>

      <p
        v-if="errors.links"
        :id="errorId('links')"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.links }}</span>
      </p>
    </div>
  </div>
</template>