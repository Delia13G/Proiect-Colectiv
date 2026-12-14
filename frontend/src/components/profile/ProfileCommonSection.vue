<!-- frontend/src/components/profile/ProfileCommonSection.vue -->
<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted, useId } from 'vue';
import {
  Camera,
  Trash2,
  ShieldCheck,
  ShieldAlert,
  MapPin,
  GraduationCap,
  Mail,
  AtSign,
  User,
  AlertCircle,
  Globe,
  Upload,
} from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { getLensTheme } from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import type { ChatLens } from '../../types/chat';
import {
  PRESENCE_STATUS_OPTIONS,
  PROFILE_IMAGE_ACCEPT,
  PROFILE_LIMITS,
  type CoreProfile,
  type ProfileValidationErrors,
} from '../../types/profile';
import {
  LENS_FORM_ACCENTS,
  counterClass,
  getPresenceStatusMeta,
  hasFilePayload,
  scrollIntoViewSafe,
} from './profileFormHelpers';

export type CoreFieldKey = keyof ProfileValidationErrors['core'];

export interface ProfileCommonSectionProps {
  modelValue: CoreProfile;
  activeLens?: ChatLens;
  errors?: ProfileValidationErrors['core'];
  avatarError?: string | null;
  verifiedEmail?: string | null;
  isDirty?: boolean;
  disabled?: boolean;
  idPrefix?: string;
}

const MAX_EMAIL_LENGTH = 254;

const props = withDefaults(defineProps<ProfileCommonSectionProps>(), {
  activeLens: 'PRO',
  errors: () => ({}),
  avatarError: null,
  verifiedEmail: null,
  isDirty: false,
  disabled: false,
  idPrefix: undefined,
});

const emit = defineEmits<{
  'update:modelValue': [value: CoreProfile];
  'upload-avatar': [file: File];
  'remove-avatar': [];
}>();

const generatedId = useId();
const prefix = computed(() => props.idPrefix || `profile-core-${generatedId}`);
const headingId = computed(() => `${prefix.value}-heading`);
const presenceName = computed(() => `${prefix.value}-presence`);

const fieldId = (field: CoreFieldKey) => `${prefix.value}-${field}`;
const errorId = (field: CoreFieldKey) => `${prefix.value}-${field}-err`;

const lensTheme = computed(() => getLensTheme(props.activeLens));
const accent = computed(() => LENS_FORM_ACCENTS[props.activeLens]);

const fileInputRef = ref<HTMLInputElement | null>(null);
const uploadBtnRef = ref<HTMLButtonElement | null>(null);
const avatarImgRef = ref<HTMLImageElement | null>(null);

const fullNameInputRef = ref<HTMLInputElement | null>(null);
const usernameInputRef = ref<HTMLInputElement | null>(null);
const emailInputRef = ref<HTMLInputElement | null>(null);
const locationInputRef = ref<HTMLInputElement | null>(null);
const universityInputRef = ref<HTMLInputElement | null>(null);

const avatarFailed = ref(false);
const isDraggingFile = ref(false);
let dragDepth = 0;
let isUsernameComposing = false;
let isUnmounted = false;

const hasConfiguredAvatar = computed(() => Boolean(props.modelValue.defaultAvatarUrl?.trim()));

const safeAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.modelValue.defaultAvatarUrl, {
    allowBlob: true,
    allowRelative: true,
  })
);

const isAvatarBroken = computed(
  () => hasConfiguredAvatar.value && (!safeAvatarUrl.value || avatarFailed.value)
);

const hasValidAvatar = computed(() => Boolean(safeAvatarUrl.value) && !avatarFailed.value);

const avatarTone = computed(() =>
  getAvatarTone(props.modelValue.fullName || props.modelValue.username)
);

const avatarInitials = computed(
  () => getAvatarInitials(props.modelValue.fullName || props.modelValue.username, 2) || '?'
);

const presenceMeta = computed(() => getPresenceStatusMeta(props.modelValue.presenceStatus));

const emailVerificationState = computed<'verified' | 'pending' | 'unverified'>(() => {
  const currentEmail = props.modelValue.email.trim();
  if (!props.modelValue.emailVerified || !currentEmail) return 'unverified';
  if (
    props.verifiedEmail &&
    currentEmail.toLowerCase() !== props.verifiedEmail.trim().toLowerCase()
  ) {
    return 'pending';
  }
  return 'verified';
});

const activePresenceOption = computed(
  () =>
    PRESENCE_STATUS_OPTIONS.find((opt) => opt.value === props.modelValue.presenceStatus) ??
    PRESENCE_STATUS_OPTIONS[0]
);

const syncCachedAvatarError = async () => {
  const expectedUrl = safeAvatarUrl.value;
  if (!expectedUrl || avatarFailed.value) return;

  await nextTick();
  if (isUnmounted || safeAvatarUrl.value !== expectedUrl) return;

  const img = avatarImgRef.value;
  if (img && img.complete && img.naturalWidth === 0) {
    avatarFailed.value = true;
  }
};

watch(safeAvatarUrl, () => {
  avatarFailed.value = false;
  syncCachedAvatarError();
});

watch(
  () => props.disabled,
  (isDisabled) => {
    if (isDisabled) {
      dragDepth = 0;
      isDraggingFile.value = false;
    }
  }
);

const patchCore = <K extends keyof CoreProfile>(key: K, value: CoreProfile[K]) => {
  if (props.disabled) return;
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const sanitizeUsername = (str: string) => str.replace(/\s+/g, '').replace(/^@+/, '');

const syncUsernameInput = (input: HTMLInputElement) => {
  if (props.disabled) return;
  const raw = input.value;
  const caret = input.selectionStart ?? raw.length;
  const cleaned = sanitizeUsername(raw);

  if (cleaned !== raw) {
    const cleanedBeforeCaret = sanitizeUsername(raw.slice(0, caret));
    input.value = cleaned;
    const nextCaret = Math.min(cleanedBeforeCaret.length, cleaned.length);
    input.setSelectionRange(nextCaret, nextCaret);
  }

  if (cleaned !== props.modelValue.username) {
    patchCore('username', cleaned);
  }
};

const handleUsernameInput = (event: Event) => {
  const inputEvent = event as InputEvent;
  if (isUsernameComposing || inputEvent.isComposing) return;
  syncUsernameInput(event.target as HTMLInputElement);
};

const handleUsernameCompositionStart = () => {
  isUsernameComposing = true;
};

const handleUsernameCompositionEnd = (event: Event) => {
  isUsernameComposing = false;
  syncUsernameInput(event.target as HTMLInputElement);
};

const openFilePicker = () => {
  if (props.disabled) return;
  fileInputRef.value?.click();
};

const handleAvatarFileSelect = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || props.disabled) return;
  emit('upload-avatar', file);
};

const handleRemoveAvatar = () => {
  if (props.disabled) return;
  emit('remove-avatar');
  nextTick(() => {
    if (!isUnmounted) uploadBtnRef.value?.focus();
  });
};

const handleDragEnter = (event: DragEvent) => {
  if (props.disabled || !hasFilePayload(event)) return;
  dragDepth++;
  isDraggingFile.value = true;
};

const handleDragOver = (event: DragEvent) => {
  if (!hasFilePayload(event)) return;
  if (event.dataTransfer) {
    event.dataTransfer.dropEffect = props.disabled ? 'none' : 'copy';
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

const focusField = (field: CoreFieldKey): boolean => {
  const map: Record<CoreFieldKey, HTMLInputElement | null> = {
    fullName: fullNameInputRef.value,
    username: usernameInputRef.value,
    email: emailInputRef.value,
    location: locationInputRef.value,
    university: universityInputRef.value,
  };
  const el = map[field];
  if (!el) return false;
  el.focus();
  scrollIntoViewSafe(el);
  return true;
};

const focusFirstError = (): boolean => {
  const order: readonly CoreFieldKey[] = [
    'fullName',
    'username',
    'email',
    'location',
    'university',
  ];
  for (const key of order) {
    if (props.errors[key]) {
      return focusField(key);
    }
  }
  return false;
};

defineExpose({ focusField, focusFirstError });

onMounted(syncCachedAvatarError);

onUnmounted(() => {
  isUnmounted = true;
});
</script>

<template>
  <section
    :aria-labelledby="headingId"
    class="rounded-2xl bg-slate-900/70 backdrop-blur-xl border border-white/10 p-5 sm:p-6 shadow-xl space-y-6"
  >
    <div class="flex flex-wrap items-start justify-between gap-3 pb-4 border-b border-white/10">
      <div class="flex items-center gap-3 min-w-0">
        <div
          class="w-10 h-10 rounded-xl bg-slate-800/90 border border-white/10 flex items-center justify-center text-slate-200 shrink-0"
        >
          <Globe :size="19" aria-hidden="true" />
        </div>
        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <h2 :id="headingId" class="text-base font-bold text-white">
              Shared Account Identity
            </h2>
            <span
              v-if="isDirty"
              class="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-amber-500/15 text-amber-300 border border-amber-500/30"
            >
              Unsaved
            </span>
          </div>
          <p class="text-xs text-slate-400 mt-0.5">
            Synced across PRO, SOCIAL, and DATE. You can customize lens-specific details below.
          </p>
        </div>
      </div>
    </div>

    <div
      @dragenter.prevent="handleDragEnter"
      @dragover.prevent="handleDragOver"
      @dragleave="handleDragLeave"
      @drop.prevent="handleDrop"
      class="flex flex-col sm:flex-row sm:items-center gap-4 p-3.5 -mx-1 rounded-2xl border transition-colors duration-200 motion-reduce:transition-none"
      :class="
        isDraggingFile
          ? 'bg-slate-800/80 border-dashed border-white/40'
          : 'bg-slate-950/35 border-white/5'
      "
    >
      <div class="relative w-20 h-20 shrink-0">
        <button
          type="button"
          :disabled="disabled"
          @click="openFilePicker"
          :aria-label="hasConfiguredAvatar ? 'Change default profile photo' : 'Upload default profile photo'"
          class="group relative w-20 h-20 rounded-2xl overflow-hidden border-2 shadow-lg flex items-center justify-center text-xl font-bold cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
          :class="[
            lensTheme.focusVisibleRing,
            hasValidAvatar
              ? 'bg-slate-800 border-white/15'
              : `${avatarTone.surface} ${avatarTone.border}`,
          ]"
        >
          <img
            v-if="hasValidAvatar && safeAvatarUrl"
            ref="avatarImgRef"
            :key="safeAvatarUrl"
            :src="safeAvatarUrl"
            width="80"
            height="80"
            loading="eager"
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
            <Upload v-if="isDraggingFile" :size="20" />
            <Camera v-else :size="20" />
          </span>
        </button>

        <span
          class="absolute -bottom-1 -right-1 w-4 h-4 rounded-full border-2 border-slate-900 transition-colors motion-reduce:transition-none"
          :class="presenceMeta.dotClass"
          :title="presenceMeta.label"
          aria-hidden="true"
        />
        <span class="sr-only">Presence status: {{ presenceMeta.label }}</span>
      </div>

      <div class="flex-1 min-w-0 space-y-2">
        <div>
          <p class="text-xs font-semibold text-white">Default profile photo</p>
          <p class="text-[11px] text-slate-400 mt-0.5">
            Fallback on every lens unless overridden below. Drop an image here or upload (JPG, PNG, WebP, GIF · max {{ PROFILE_LIMITS.MAX_IMAGE_SIZE_MB }} MB).
          </p>
        </div>

        <div class="flex flex-wrap items-center gap-2">
          <input
            ref="fileInputRef"
            type="file"
            :accept="PROFILE_IMAGE_ACCEPT"
            :disabled="disabled"
            class="hidden"
            @change="handleAvatarFileSelect"
          />

          <button
            ref="uploadBtnRef"
            type="button"
            :disabled="disabled"
            @click="openFilePicker"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 border border-white/10 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <Camera :size="14" aria-hidden="true" />
            <span>{{ hasConfiguredAvatar ? 'Change photo' : 'Upload photo' }}</span>
          </button>

          <button
            v-if="hasConfiguredAvatar"
            type="button"
            :disabled="disabled"
            @click="handleRemoveAvatar"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 text-xs font-semibold text-rose-300 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <Trash2 :size="14" aria-hidden="true" />
            <span>Remove</span>
          </button>
        </div>

        <p
          v-if="avatarError"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ avatarError }}</span>
        </p>
        <p
          v-else-if="isAvatarBroken"
          role="status"
          class="flex items-center gap-1.5 text-[11px] text-amber-300"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>Current photo couldn't be loaded. Upload a new one or remove it.</span>
        </p>
      </div>
    </div>

    <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('fullName')" class="text-xs font-semibold text-slate-200">
            Display name <span class="text-rose-400" aria-hidden="true">*</span>
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.fullName.length, PROFILE_LIMITS.MAX_NAME_LENGTH)"
          >
            {{ modelValue.fullName.length }}/{{ PROFILE_LIMITS.MAX_NAME_LENGTH }}
          </span>
        </div>
        <div class="relative">
          <User
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('fullName')"
            ref="fullNameInputRef"
            type="text"
            autocomplete="name"
            aria-required="true"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_NAME_LENGTH"
            :value="modelValue.fullName"
            :aria-invalid="Boolean(errors.fullName)"
            :aria-describedby="errors.fullName ? errorId('fullName') : undefined"
            placeholder="Your full name"
            @input="patchCore('fullName', ($event.target as HTMLInputElement).value)"
            class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.fullName
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>
        <p
          v-if="errors.fullName"
          :id="errorId('fullName')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.fullName }}</span>
        </p>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('username')" class="text-xs font-semibold text-slate-200">
            Username <span class="text-rose-400" aria-hidden="true">*</span>
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.username.length, PROFILE_LIMITS.MAX_USERNAME_LENGTH)"
          >
            {{ modelValue.username.length }}/{{ PROFILE_LIMITS.MAX_USERNAME_LENGTH }}
          </span>
        </div>
        <div class="relative">
          <AtSign
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('username')"
            ref="usernameInputRef"
            type="text"
            autocomplete="username"
            autocapitalize="none"
            autocorrect="off"
            spellcheck="false"
            aria-required="true"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_USERNAME_LENGTH"
            :value="modelValue.username"
            :aria-invalid="Boolean(errors.username)"
            :aria-describedby="errors.username ? errorId('username') : undefined"
            placeholder="your.handle"
            @input="handleUsernameInput"
            @compositionstart="handleUsernameCompositionStart"
            @compositionend="handleUsernameCompositionEnd"
            class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.username
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>
        <p
          v-if="errors.username"
          :id="errorId('username')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.username }}</span>
        </p>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('email')" class="text-xs font-semibold text-slate-200">
            Email address <span class="text-rose-400" aria-hidden="true">*</span>
          </label>
          <span
            v-if="emailVerificationState === 'verified'"
            class="inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-400"
          >
            <ShieldCheck :size="12" aria-hidden="true" />
            <span>Verified</span>
          </span>
          <span
            v-else-if="emailVerificationState === 'pending'"
            class="inline-flex items-center gap-1 text-[10px] font-semibold text-amber-400"
          >
            <ShieldAlert :size="12" aria-hidden="true" />
            <span>Re-verification needed</span>
          </span>
        </div>
        <div class="relative">
          <Mail
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('email')"
            ref="emailInputRef"
            type="text"
            inputmode="email"
            autocomplete="email"
            readonly
            aria-readonly="true"
            :maxlength="MAX_EMAIL_LENGTH"
            :disabled="disabled"
            :value="modelValue.email"
            :aria-invalid="Boolean(errors.email)"
            :aria-describedby="errors.email ? errorId('email') : undefined"
            placeholder="name@university.edu"
            class="w-full rounded-xl bg-slate-950/40 border py-2.5 pl-10 pr-3.5 text-xs text-slate-400 placeholder:text-slate-500 cursor-not-allowed focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.email
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : 'border-white/5 focus:ring-slate-600/40'
            "
          />
        </div>
        <p v-if="!errors.email" class="text-[11px] text-slate-500">
          Account email is linked to your login and cannot be changed here.
        </p>
        <p
          v-if="errors.email"
          :id="errorId('email')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.email }}</span>
        </p>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('location')" class="text-xs font-semibold text-slate-200">
            City / Location
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.location.length, PROFILE_LIMITS.MAX_LOCATION_LENGTH)"
          >
            {{ modelValue.location.length }}/{{ PROFILE_LIMITS.MAX_LOCATION_LENGTH }}
          </span>
        </div>
        <div class="relative">
          <MapPin
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('location')"
            ref="locationInputRef"
            type="text"
            autocomplete="address-level2"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_LOCATION_LENGTH"
            :value="modelValue.location"
            :aria-invalid="Boolean(errors.location)"
            :aria-describedby="errors.location ? errorId('location') : undefined"
            placeholder="e.g. Cluj-Napoca, Romania"
            @input="patchCore('location', ($event.target as HTMLInputElement).value)"
            class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.location
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>
        <p
          v-if="errors.location"
          :id="errorId('location')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.location }}</span>
        </p>
      </div>

      <div class="space-y-1.5 sm:col-span-2">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('university')" class="text-xs font-semibold text-slate-200">
            University / Faculty
          </label>
          <span
            class="text-[10px] font-mono tabular-nums"
            :class="counterClass(modelValue.university.length, PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH)"
          >
            {{ modelValue.university.length }}/{{ PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH }}
          </span>
        </div>
        <div class="relative">
          <GraduationCap
            :size="15"
            class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
            aria-hidden="true"
          />
          <input
            :id="fieldId('university')"
            ref="universityInputRef"
            type="text"
            autocomplete="organization"
            :disabled="disabled"
            :maxlength="PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH"
            :value="modelValue.university"
            :aria-invalid="Boolean(errors.university)"
            :aria-describedby="errors.university ? errorId('university') : undefined"
            placeholder="e.g. Babeș-Bolyai University · Computer Science"
            @input="patchCore('university', ($event.target as HTMLInputElement).value)"
            class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-3.5 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
            :class="
              errors.university
                ? 'border-rose-500/50 focus:ring-rose-500/40'
                : `border-white/10 ${lensTheme.ring}`
            "
          />
        </div>
        <p
          v-if="errors.university"
          :id="errorId('university')"
          role="alert"
          class="flex items-center gap-1.5 text-xs text-rose-400"
        >
          <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
          <span>{{ errors.university }}</span>
        </p>
      </div>
    </div>

    <fieldset class="space-y-2.5" :disabled="disabled">
      <legend class="text-xs font-semibold text-slate-200">Global presence status</legend>
      <div class="flex flex-wrap gap-2">
        <label
          v-for="option in PRESENCE_STATUS_OPTIONS"
          :key="option.value"
          :title="option.description"
          class="relative inline-flex items-center gap-2 px-3 py-2 rounded-xl border text-xs font-medium transition-colors select-none"
          :class="[
            accent.radioFocusRing,
            modelValue.presenceStatus === option.value
              ? 'bg-slate-800 border-white/25 text-white shadow-sm'
              : 'bg-slate-950/50 border-white/10 text-slate-400 hover:text-slate-200 hover:bg-slate-800/50',
            disabled ? 'opacity-50 cursor-not-allowed' : 'cursor-pointer',
          ]"
        >
          <input
            type="radio"
            :name="presenceName"
            class="sr-only"
            :value="option.value"
            :checked="modelValue.presenceStatus === option.value"
            @change="patchCore('presenceStatus', option.value)"
          />
          <span
            class="w-2.5 h-2.5 rounded-full shrink-0"
            :class="getPresenceStatusMeta(option.value).dotClass"
            aria-hidden="true"
          />
          <span>{{ option.label }}</span>
        </label>
      </div>

      <p v-if="activePresenceOption?.description" class="text-[11px] text-slate-400">
        {{ activePresenceOption.description }}
      </p>
    </fieldset>
  </section>
</template>