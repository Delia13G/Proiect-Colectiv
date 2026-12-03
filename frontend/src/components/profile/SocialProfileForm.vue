<!-- frontend/src/components/profile/SocialProfileForm.vue -->
<script setup lang="ts">
import { ref, computed, nextTick, onUnmounted, useId } from 'vue';
import { Users, Smile, AlertCircle, X } from 'lucide-vue-next';
import TagChipInput from './TagChipInput.vue';
import LensVisibilityHeader from './LensVisibilityHeader.vue';
import LensAvatarPicker from './LensAvatarPicker.vue';
import ProfileLinksEditor, { type KnownLinkHost } from './ProfileLinksEditor.vue';
import { getLensTheme } from '../../utils/lensTheme';
import {
  PROFILE_LIMITS,
  type ProfileValidationErrors,
  type SocialLensProfile,
} from '../../types/profile';
import { counterClass, scrollIntoViewSafe } from './profileFormHelpers';

export type SocialFieldKey = keyof ProfileValidationErrors['SOCIAL'];

export interface SocialProfileFormProps {
  modelValue: SocialLensProfile;
  defaultAvatarUrl?: string | null;
  displayName?: string;
  errors?: ProfileValidationErrors['SOCIAL'];
  avatarError?: string | null;
  disabled?: boolean;
  idPrefix?: string;
}

const SOCIAL_INTEREST_SUGGESTIONS: readonly string[] = [
  'Specialty Coffee',
  'Calisthenics',
  'Padel',
  'Board Games',
  'Formula 1',
  'Running Club',
  'Photography',
  'Hiking',
  'Live Music',
  'Cooking',
] as const;

const VIBE_PRESETS: readonly string[] = [
  'Down for coffee',
  'At the gym',
  'Studying at campus',
  'Free this weekend',
] as const;

const KNOWN_SOCIAL_HOSTS: readonly KnownLinkHost[] = [
  { match: /(^|\.)instagram\.com$/i, label: 'Instagram' },
  { match: /(^|\.)spotify\.com$/i, label: 'Spotify' },
  { match: /(^|\.)strava\.com$/i, label: 'Strava' },
  { match: /(^|\.)letterboxd\.com$/i, label: 'Letterboxd' },
  { match: /(^|\.)tiktok\.com$/i, label: 'TikTok' },
  { match: /(^|\.)(x|twitter)\.com$/i, label: 'X' },
  { match: /(^|\.)(youtube\.com|youtu\.be)$/i, label: 'YouTube' },
  { match: /(^|\.)twitch\.tv$/i, label: 'Twitch' },
  { match: /(^|\.)(discord\.com|discord\.gg)$/i, label: 'Discord' },
];

const props = withDefaults(defineProps<SocialProfileFormProps>(), {
  defaultAvatarUrl: null,
  displayName: 'User',
  errors: () => ({}),
  avatarError: null,
  disabled: false,
  idPrefix: undefined,
});

const emit = defineEmits<{
  'update:modelValue': [value: SocialLensProfile];
  'upload-avatar': [file: File];
  'clear-avatar': [];
}>();

const generatedId = useId();
const prefix = computed(() => props.idPrefix || `social-profile-${generatedId}`);
const fieldId = (field: SocialFieldKey) => `${prefix.value}-${field}`;
const errorId = (field: SocialFieldKey) => `${prefix.value}-${field}-err`;

const lensTheme = computed(() => getLensTheme('SOCIAL'));

const vibeInputRef = ref<HTMLInputElement | null>(null);
const bioTextareaRef = ref<HTMLTextAreaElement | null>(null);
const interestsSectionRef = ref<HTMLElement | null>(null);
const interestsInputRef = ref<InstanceType<typeof TagChipInput> | null>(null);
const linksEditorRef = ref<InstanceType<typeof ProfileLinksEditor> | null>(null);
let isUnmounted = false;

const isPresetActive = (preset: string): boolean =>
  props.modelValue.vibeStatus.trim().toLowerCase() === preset.toLowerCase();

const patchSocial = <K extends keyof SocialLensProfile>(
  key: K,
  value: SocialLensProfile[K]
) => {
  if (props.disabled) return;
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const clearVibeStatus = () => {
  if (props.disabled) return;
  patchSocial('vibeStatus', '');
  nextTick(() => {
    if (!isUnmounted) vibeInputRef.value?.focus();
  });
};

const toggleVibePreset = (preset: string) => {
  if (props.disabled) return;
  patchSocial('vibeStatus', isPresetActive(preset) ? '' : preset);
};

const focusFirstError = (): boolean => {
  if (props.errors.vibeStatus && vibeInputRef.value) {
    vibeInputRef.value.focus();
    scrollIntoViewSafe(vibeInputRef.value);
    return true;
  }
  if (props.errors.bio && bioTextareaRef.value) {
    bioTextareaRef.value.focus();
    scrollIntoViewSafe(bioTextareaRef.value);
    return true;
  }
  if (props.errors.interests && interestsInputRef.value) {
    interestsInputRef.value.focus();
    scrollIntoViewSafe(interestsSectionRef.value);
    return true;
  }
  if (props.errors.links && linksEditorRef.value) {
    return linksEditorRef.value.focusFirstInvalid();
  }
  return false;
};

defineExpose({ focusFirstError });

onUnmounted(() => {
  isUnmounted = true;
});
</script>

<template>
  <div class="space-y-6">
    <LensVisibilityHeader
      lens="SOCIAL"
      title="SOCIAL Identity"
      description="How friends, student clubs, and hobby groups see you on Cliq."
      :is-active="modelValue.isActive"
      :disabled="disabled"
      @update:is-active="patchSocial('isActive', $event)"
    >
      <template #icon>
        <Users :size="19" aria-hidden="true" />
      </template>
      <template #paused>
        Your <strong class="text-white">SOCIAL</strong> profile is paused and won't appear in
        community suggestions. Existing friends can still message you.
      </template>
    </LensVisibilityHeader>

    <LensAvatarPicker
      lens="SOCIAL"
      :avatar-override-url="modelValue.avatarOverrideUrl"
      :default-avatar-url="defaultAvatarUrl"
      :display-name="displayName"
      description="Pick a more casual picture for friends and clubs — drop an image here or upload one."
      :avatar-error="avatarError"
      :disabled="disabled"
      @upload-avatar="emit('upload-avatar', $event)"
      @clear-avatar="emit('clear-avatar')"
    />

    <!-- Vibe Status + Quick Presets -->
    <div class="space-y-2">
      <div class="flex items-center justify-between gap-2">
        <label :for="fieldId('vibeStatus')" class="text-xs font-semibold text-slate-200">
          Current vibe / status
        </label>
        <span
          class="text-[10px] font-mono tabular-nums"
          :class="counterClass(modelValue.vibeStatus.length, PROFILE_LIMITS.MAX_VIBE_LENGTH)"
        >
          {{ modelValue.vibeStatus.length }}/{{ PROFILE_LIMITS.MAX_VIBE_LENGTH }}
        </span>
      </div>
      <div class="relative">
        <Smile
          :size="15"
          class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500"
          aria-hidden="true"
        />
        <input
          :id="fieldId('vibeStatus')"
          ref="vibeInputRef"
          type="text"
          autocomplete="off"
          :disabled="disabled"
          :maxlength="PROFILE_LIMITS.MAX_VIBE_LENGTH"
          :value="modelValue.vibeStatus"
          :aria-invalid="Boolean(errors.vibeStatus)"
          :aria-describedby="errors.vibeStatus ? errorId('vibeStatus') : undefined"
          placeholder="What are you up to lately?"
          @input="patchSocial('vibeStatus', ($event.target as HTMLInputElement).value)"
          class="w-full rounded-xl bg-slate-950/70 border py-2.5 pl-10 pr-9 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
          :class="
            errors.vibeStatus
              ? 'border-rose-500/50 focus:ring-rose-500/40'
              : `border-white/10 ${lensTheme.ring}`
          "
        />
        <button
          v-if="modelValue.vibeStatus.length > 0 && !disabled"
          type="button"
          @click="clearVibeStatus"
          aria-label="Clear vibe status"
          class="absolute right-2.5 top-1/2 -translate-y-1/2 w-5 h-5 rounded-full flex items-center justify-center text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
        >
          <X :size="12" aria-hidden="true" />
        </button>
      </div>

      <div v-if="!disabled" class="flex flex-wrap items-center gap-1.5">
        <span class="text-[11px] text-slate-500 mr-0.5">Quick set:</span>
        <button
          v-for="preset in VIBE_PRESETS"
          :key="preset"
          type="button"
          :aria-pressed="isPresetActive(preset)"
          @click="toggleVibePreset(preset)"
          class="px-2.5 py-1 rounded-full border text-[11px] transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          :class="
            isPresetActive(preset)
              ? 'bg-emerald-500/20 border-emerald-400/50 text-emerald-200 font-semibold'
              : 'bg-slate-800/70 hover:bg-slate-800 border-white/10 text-slate-300 hover:text-white'
          "
        >
          {{ preset }}
        </button>
      </div>

      <p
        v-if="errors.vibeStatus"
        :id="errorId('vibeStatus')"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.vibeStatus }}</span>
      </p>
    </div>

    <!-- Social Bio -->
    <div class="space-y-1.5">
      <div class="flex items-center justify-between gap-2">
        <label :for="fieldId('bio')" class="text-xs font-semibold text-slate-200">
          Social bio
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
        placeholder="Share your favorite hangouts, hobbies, or clubs you'd like to join..."
        @input="patchSocial('bio', ($event.target as HTMLTextAreaElement).value)"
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

    <!-- Interests -->
    <div ref="interestsSectionRef">
      <TagChipInput
        :id="fieldId('interests')"
        ref="interestsInputRef"
        active-lens="SOCIAL"
        label="Interests & Hobbies"
        placeholder="e.g. Padel, Specialty Coffee, Board Games..."
        helper-text="Helps match you with student clubs and hangouts nearby."
        :model-value="modelValue.interests"
        :max-tags="PROFILE_LIMITS.MAX_INTERESTS"
        :suggestions="SOCIAL_INTEREST_SUGGESTIONS"
        :error="errors.interests"
        :disabled="disabled"
        @update:model-value="patchSocial('interests', $event)"
      />
    </div>

    <!-- Social Links -->
    <ProfileLinksEditor
      ref="linksEditorRef"
      lens="SOCIAL"
      item-id-prefix="social-link"
      :error-id="errorId('links')"
      title="Social handles & links"
      subtitle="Instagram, Spotify, Strava, or Letterboxd."
      label-placeholder="Platform (e.g. Instagram)"
      url-placeholder="https://instagram.com/username"
      item-aria-prefix="Social link"
      :known-hosts="KNOWN_SOCIAL_HOSTS"
      :model-value="modelValue.links"
      :error="errors.links"
      :disabled="disabled"
      @update:model-value="patchSocial('links', $event)"
    />
  </div>
</template>