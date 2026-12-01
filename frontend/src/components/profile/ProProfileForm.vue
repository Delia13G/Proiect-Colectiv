<!-- frontend/src/components/profile/ProProfileForm.vue -->
<script setup lang="ts">
import { ref, computed, useId } from 'vue';
import { Briefcase, Building2, AlertCircle, Check } from 'lucide-vue-next';
import TagChipInput from './TagChipInput.vue';
import LensVisibilityHeader from './LensVisibilityHeader.vue';
import LensAvatarPicker from './LensAvatarPicker.vue';
import ProfileLinksEditor, { type KnownLinkHost } from './ProfileLinksEditor.vue';
import { getLensTheme } from '../../utils/lensTheme';
import {
  PRO_AVAILABILITY_OPTIONS,
  PROFILE_LIMITS,
  type ProLensProfile,
  type ProfileValidationErrors,
} from '../../types/profile';
import {
  LENS_FORM_ACCENTS,
  counterClass,
  scrollIntoViewSafe,
} from './profileFormHelpers';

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

const KNOWN_PRO_HOSTS: readonly KnownLinkHost[] = [
  { match: /(^|\.)github\.com$/i, label: 'GitHub' },
  { match: /(^|\.)gitlab\.com$/i, label: 'GitLab' },
  { match: /(^|\.)linkedin\.com$/i, label: 'LinkedIn' },
  { match: /(^|\.)behance\.net$/i, label: 'Behance' },
  { match: /(^|\.)dribbble\.com$/i, label: 'Dribbble' },
  { match: /(^|\.)kaggle\.com$/i, label: 'Kaggle' },
  { match: /(^|\.)leetcode\.com$/i, label: 'LeetCode' },
];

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

const generatedId = useId();
const prefix = computed(() => props.idPrefix || `pro-profile-${generatedId}`);
const availabilityName = computed(() => `${prefix.value}-availability`);
const fieldId = (field: ProFieldKey) => `${prefix.value}-${field}`;
const errorId = (field: ProFieldKey) => `${prefix.value}-${field}-err`;

const lensTheme = computed(() => getLensTheme('PRO'));
const accent = LENS_FORM_ACCENTS.PRO;

const headlineInputRef = ref<HTMLInputElement | null>(null);
const organizationInputRef = ref<HTMLInputElement | null>(null);
const bioTextareaRef = ref<HTMLTextAreaElement | null>(null);
const skillsSectionRef = ref<HTMLElement | null>(null);
const skillsInputRef = ref<InstanceType<typeof TagChipInput> | null>(null);
const linksEditorRef = ref<InstanceType<typeof ProfileLinksEditor> | null>(null);

const patchPro = <K extends keyof ProLensProfile>(key: K, value: ProLensProfile[K]) => {
  if (props.disabled) return;
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const focusFirstError = (): boolean => {
  if (props.errors.headline && headlineInputRef.value) {
    headlineInputRef.value.focus();
    scrollIntoViewSafe(headlineInputRef.value);
    return true;
  }
  if (props.errors.organization && organizationInputRef.value) {
    organizationInputRef.value.focus();
    scrollIntoViewSafe(organizationInputRef.value);
    return true;
  }
  if (props.errors.bio && bioTextareaRef.value) {
    bioTextareaRef.value.focus();
    scrollIntoViewSafe(bioTextareaRef.value);
    return true;
  }
  if (props.errors.skills && skillsInputRef.value) {
    skillsInputRef.value.focus();
    scrollIntoViewSafe(skillsSectionRef.value);
    return true;
  }
  if (props.errors.links && linksEditorRef.value) {
    return linksEditorRef.value.focusFirstInvalid();
  }
  return false;
};

defineExpose({ focusFirstError });
</script>

<template>
  <div class="space-y-6">
    <LensVisibilityHeader
      lens="PRO"
      title="PRO Identity"
      description="Visible to teammates, project founders, and mentors in the PRO workspace."
      :is-active="modelValue.isActive"
      :disabled="disabled"
      @update:is-active="patchPro('isActive', $event)"
    >
      <template #icon>
        <Briefcase :size="19" aria-hidden="true" />
      </template>
      <template #paused>
        Your <strong class="text-white">PRO</strong> profile is currently paused and hidden from
        discovery. You can still polish your details and turn it back on anytime.
      </template>
    </LensVisibilityHeader>

    <LensAvatarPicker
      lens="PRO"
      :avatar-override-url="modelValue.avatarOverrideUrl"
      :default-avatar-url="defaultAvatarUrl"
      :display-name="displayName"
      description="Prefer a more formal headshot for PRO? Drop an image here or upload one just for this lens."
      :avatar-error="avatarError"
      :disabled="disabled"
      @upload-avatar="emit('upload-avatar', $event)"
      @clear-avatar="emit('clear-avatar')"
    />

    <!-- Headline & Organization -->
    <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
      <div class="space-y-1.5">
        <div class="flex items-center justify-between gap-2">
          <label :for="fieldId('headline')" class="text-xs font-semibold text-slate-200">
            Headline / Role
            <span v-if="modelValue.isActive" class="text-rose-400" aria-hidden="true">*</span>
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
            :class="
              counterClass(modelValue.organization.length, PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH)
            "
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
            placeholder="e.g. Faculty of CS or Acme Labs"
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
          class="relative flex items-start gap-2.5 p-3 rounded-xl border transition-colors select-none"
          :class="[
            accent.radioFocusRing,
            modelValue.availability === option.value
              ? accent.cardSelected
              : 'bg-slate-950/50 border-white/10 text-slate-300 hover:bg-slate-800/50',
            disabled ? 'opacity-50 cursor-not-allowed' : 'cursor-pointer',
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
                ? accent.radioChecked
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
    <div ref="skillsSectionRef">
      <TagChipInput
        :id="fieldId('skills')"
        ref="skillsInputRef"
        active-lens="PRO"
        label="Skills & Tech Stack"
        placeholder="e.g. Vue 3, Quarkus, PostgreSQL..."
        :helper-text="`Press Enter or comma to add. Up to ${PROFILE_LIMITS.MAX_SKILLS} skills.`"
        :model-value="modelValue.skills"
        :max-tags="PROFILE_LIMITS.MAX_SKILLS"
        :suggestions="PRO_SKILL_SUGGESTIONS"
        :error="errors.skills"
        :disabled="disabled"
        @update:model-value="patchPro('skills', $event)"
      />
    </div>

    <!-- Portfolio & Profile Links -->
    <ProfileLinksEditor
      ref="linksEditorRef"
      lens="PRO"
      item-id-prefix="pro-link"
      :error-id="errorId('links')"
      title="Links & Portfolio"
      subtitle="GitHub, LinkedIn, personal site, or resume."
      label-placeholder="Label (e.g. GitHub)"
      url-placeholder="https://github.com/username"
      item-aria-prefix="Link"
      :known-hosts="KNOWN_PRO_HOSTS"
      :model-value="modelValue.links"
      :error="errors.links"
      :disabled="disabled"
      @update:model-value="patchPro('links', $event)"
    />
  </div>
</template>