<!-- frontend/src/components/profile/DateProfileForm.vue -->
<script setup lang="ts">
import { ref, computed } from 'vue';
import {
  Flame,
  ImagePlus,
  Trash2,
  ArrowLeft,
  ArrowRight,
  Star,
  Plus,
  Quote,
  GraduationCap,
  AlertCircle,
  PauseCircle,
  Check,
} from 'lucide-vue-next';
import { createProfileItemId } from '../../stores/useProfileStore';
import { getLensTheme } from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import {
  DATE_LOOKING_FOR_OPTIONS,
  DATE_PROMPT_SUGGESTIONS,
  PROFILE_IMAGE_ACCEPT,
  PROFILE_LIMITS,
  type DateLensProfile,
  type DatePrompt,
  type ProfileValidationErrors,
} from '../../types/profile';

export interface DateProfileFormProps {
  modelValue: DateLensProfile;
  university?: string;
  errors?: ProfileValidationErrors['DATE'];
  photoError?: string | null;
  disabled?: boolean;
}

const props = withDefaults(defineProps<DateProfileFormProps>(), {
  university: '',
  errors: () => ({}),
  photoError: null,
  disabled: false,
});

const emit = defineEmits<{
  'update:modelValue': [value: DateLensProfile];
  'upload-photos': [files: File[]];
}>();

const lensTheme = computed(() => getLensTheme('DATE'));

const photoInputRef = ref<HTMLInputElement | null>(null);
const failedPhotoIds = ref<Record<string, boolean>>({});

const remainingPhotoSlots = computed(() =>
  Math.max(0, PROFILE_LIMITS.MAX_DATE_PHOTOS - props.modelValue.photos.length)
);
const canAddPhotos = computed(() => remainingPhotoSlots.value > 0);
const canAddPrompt = computed(
  () => props.modelValue.prompts.length < PROFILE_LIMITS.MAX_DATE_PROMPTS
);

const usedPromptQuestions = computed(
  () => new Set(props.modelValue.prompts.map((p) => p.question.trim().toLowerCase()))
);

const availablePromptSuggestions = computed(() =>
  DATE_PROMPT_SUGGESTIONS.filter(
    (q) => !usedPromptQuestions.value.has(q.trim().toLowerCase())
  )
);

const patchDate = <K extends keyof DateLensProfile>(key: K, value: DateLensProfile[K]) => {
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const getSafePhotoUrl = (rawUrl: string): string | null =>
  sanitizeSafeUrl(rawUrl, { allowBlob: true, allowRelative: true });

const markPhotoFailed = (id: string) => {
  failedPhotoIds.value = { ...failedPhotoIds.value, [id]: true };
};

const handlePhotosSelected = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const files = input.files ? Array.from(input.files) : [];
  input.value = '';
  if (files.length === 0 || props.disabled || !canAddPhotos.value) return;
  emit('upload-photos', files.slice(0, remainingPhotoSlots.value));
};

const removePhoto = (id: string) => {
  if (props.disabled) return;
  patchDate(
    'photos',
    props.modelValue.photos.filter((photo) => photo.id !== id)
  );
};

const movePhoto = (index: number, delta: -1 | 1) => {
  if (props.disabled) return;
  const targetIdx = index + delta;
  if (targetIdx < 0 || targetIdx >= props.modelValue.photos.length) return;

  const next = [...props.modelValue.photos];
  const current = next[index];
  const swapped = next[targetIdx];
  if (!current || !swapped) return;

  next[index] = swapped;
  next[targetIdx] = current;
  patchDate('photos', next);
};

const updatePhotoCaption = (id: string, caption: string) => {
  const next = props.modelValue.photos.map((photo) =>
    photo.id === id ? { ...photo, caption } : photo
  );
  patchDate('photos', next);
};

const addPrompt = (presetQuestion = '') => {
  if (props.disabled || !canAddPrompt.value) return;
  const next: DatePrompt[] = [
    ...props.modelValue.prompts,
    {
      id: createProfileItemId('date-prompt'),
      question: presetQuestion,
      answer: '',
    },
  ];
  patchDate('prompts', next);
};

const updatePrompt = (id: string, field: 'question' | 'answer', value: string) => {
  const next = props.modelValue.prompts.map((prompt) =>
    prompt.id === id ? { ...prompt, [field]: value } : prompt
  );
  patchDate('prompts', next);
};

const removePrompt = (id: string) => {
  if (props.disabled) return;
  patchDate(
    'prompts',
    props.modelValue.prompts.filter((prompt) => prompt.id !== id)
  );
};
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
          <Flame :size="19" aria-hidden="true" />
        </div>
        <div class="min-w-0">
          <h3 class="text-base font-bold text-white">DATE Identity</h3>
          <p class="text-xs text-slate-400">
            Completely separate from PRO and SOCIAL — control your photos, prompts, and visibility.
          </p>
        </div>
      </div>

      <div class="flex items-center gap-2.5 shrink-0">
        <span
          class="text-xs font-semibold"
          :class="modelValue.isActive ? 'text-rose-300' : 'text-slate-400'"
        >
          {{ modelValue.isActive ? 'Active' : 'Paused' }}
        </span>
        <button
          type="button"
          role="switch"
          :aria-checked="modelValue.isActive"
          aria-label="Toggle DATE profile visibility"
          :disabled="disabled"
          @click="patchDate('isActive', !modelValue.isActive)"
          class="relative inline-flex h-6 w-11 items-center rounded-full border transition-colors duration-200 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
          :class="
            modelValue.isActive
              ? 'bg-rose-500 border-rose-400/60'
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
      class="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl bg-rose-500/10 border border-rose-500/20 text-xs text-rose-100"
    >
      <PauseCircle :size="16" class="text-rose-400 shrink-0 mt-0.5" aria-hidden="true" />
      <p>
        Your <strong class="text-white">DATE</strong> profile is paused. You won't be shown in
        discovery decks, while your existing matches and chats stay intact.
      </p>
    </div>

    <!-- Photo Gallery (Up to 6 Photos) -->
    <div class="space-y-3">
      <div class="flex items-center justify-between gap-2">
        <div>
          <p class="text-xs font-semibold text-slate-200">Photo gallery</p>
          <p class="text-[11px] text-slate-400">
            First photo is your main cover on DATE. Upload up to {{ PROFILE_LIMITS.MAX_DATE_PHOTOS }} photos ({{ PROFILE_LIMITS.MAX_IMAGE_SIZE_MB }} MB max each).
          </p>
        </div>
        <span class="text-[11px] font-mono tabular-nums text-slate-500 shrink-0">
          {{ modelValue.photos.length }} / {{ PROFILE_LIMITS.MAX_DATE_PHOTOS }}
        </span>
      </div>

      <input
        ref="photoInputRef"
        type="file"
        multiple
        :accept="PROFILE_IMAGE_ACCEPT"
        :disabled="disabled || !canAddPhotos"
        class="hidden"
        @change="handlePhotosSelected"
      />

      <div class="grid grid-cols-2 sm:grid-cols-3 gap-3">
        <!-- Uploaded Photo Cards -->
        <div
          v-for="(photo, idx) in modelValue.photos"
          :key="photo.id"
          class="group rounded-xl overflow-hidden bg-slate-950/70 border border-white/10 flex flex-col"
        >
          <div class="relative aspect-[4/5] bg-slate-900 overflow-hidden">
            <img
              v-if="getSafePhotoUrl(photo.url) && !failedPhotoIds[photo.id]"
              :src="getSafePhotoUrl(photo.url)!"
              loading="lazy"
              decoding="async"
              referrerpolicy="no-referrer"
              draggable="false"
              :alt="photo.caption?.trim() || `Date profile photo ${idx + 1}`"
              @error="markPhotoFailed(photo.id)"
              class="w-full h-full object-cover"
            />
            <div
              v-else
              class="w-full h-full flex items-center justify-center text-xs text-slate-500 p-3 text-center"
            >
              Image unavailable
            </div>

            <!-- Main Cover Badge -->
            <span
              v-if="idx === 0"
              class="absolute top-2 left-2 inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-rose-500/90 text-white text-[10px] font-bold shadow-md"
            >
              <Star :size="10" aria-hidden="true" />
              <span>Main</span>
            </span>

            <!-- Photo Controls (Always reachable on touch & keyboard, subtle dark pill) -->
            <div
              class="absolute bottom-2 inset-x-2 flex items-center justify-between gap-1"
            >
              <div class="flex items-center gap-1">
                <button
                  v-if="idx > 0"
                  type="button"
                  :disabled="disabled"
                  @click="movePhoto(idx, -1)"
                  :aria-label="`Move photo ${idx + 1} earlier`"
                  title="Move left"
                  class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-slate-900 border border-white/15 text-slate-200 flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40"
                >
                  <ArrowLeft :size="13" aria-hidden="true" />
                </button>
                <button
                  v-if="idx < modelValue.photos.length - 1"
                  type="button"
                  :disabled="disabled"
                  @click="movePhoto(idx, 1)"
                  :aria-label="`Move photo ${idx + 1} later`"
                  title="Move right"
                  class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-slate-900 border border-white/15 text-slate-200 flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40"
                >
                  <ArrowRight :size="13" aria-hidden="true" />
                </button>
              </div>

              <button
                type="button"
                :disabled="disabled"
                @click="removePhoto(photo.id)"
                :aria-label="`Remove photo ${idx + 1}`"
                title="Remove photo"
                class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-rose-600 border border-white/15 text-rose-300 hover:text-white flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40"
              >
                <Trash2 :size="13" aria-hidden="true" />
              </button>
            </div>
          </div>

          <!-- Optional Caption -->
          <input
            type="text"
            :disabled="disabled"
            maxlength="60"
            :value="photo.caption ?? ''"
            :aria-label="`Caption for photo ${idx + 1}`"
            placeholder="Optional caption..."
            @input="updatePhotoCaption(photo.id, ($event.target as HTMLInputElement).value)"
            class="w-full bg-slate-950/90 border-t border-white/10 px-2.5 py-1.5 text-[11px] text-slate-200 placeholder:text-slate-600 focus:outline-none focus:bg-slate-900 transition-colors disabled:opacity-50"
          />
        </div>

        <!-- Add Photo Slot -->
        <button
          v-if="canAddPhotos"
          type="button"
          :disabled="disabled"
          @click="photoInputRef?.click()"
          class="aspect-[4/5] rounded-xl border-2 border-dashed border-white/15 hover:border-rose-400/50 bg-slate-950/40 hover:bg-rose-500/5 flex flex-col items-center justify-center gap-2 p-3 text-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
        >
          <span
            class="w-10 h-10 rounded-xl bg-rose-500/15 border border-rose-500/25 text-rose-300 flex items-center justify-center"
          >
            <ImagePlus :size="18" aria-hidden="true" />
          </span>
          <span class="text-xs font-semibold text-slate-200">Add photo</span>
          <span class="text-[10px] text-slate-500">
            {{ remainingPhotoSlots }} {{ remainingPhotoSlots === 1 ? 'slot' : 'slots' }} left
          </span>
        </button>
      </div>

      <p
        v-if="photoError || errors.photos"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ photoError || errors.photos }}</span>
      </p>
    </div>

    <!-- Looking For -->
    <fieldset class="space-y-2.5" :disabled="disabled">
      <legend class="text-xs font-semibold text-slate-200">Looking for</legend>
      <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        <label
          v-for="option in DATE_LOOKING_FOR_OPTIONS"
          :key="option.value"
          class="relative flex items-center gap-2.5 p-3 rounded-xl border transition-colors cursor-pointer select-none focus-within:ring-2 focus-within:ring-rose-400"
          :class="[
            modelValue.lookingFor === option.value
              ? 'bg-rose-500/12 border-rose-400/45 text-white'
              : 'bg-slate-950/50 border-white/10 text-slate-300 hover:bg-slate-800/50',
            disabled ? 'opacity-50 cursor-not-allowed' : '',
          ]"
        >
          <input
            type="radio"
            name="date-looking-for"
            class="sr-only"
            :value="option.value"
            :checked="modelValue.lookingFor === option.value"
            @change="patchDate('lookingFor', option.value)"
          />
          <span
            class="w-4 h-4 rounded-full border flex items-center justify-center shrink-0 transition-colors"
            :class="
              modelValue.lookingFor === option.value
                ? 'bg-rose-500 border-rose-400 text-white'
                : 'border-slate-600 bg-slate-900'
            "
            aria-hidden="true"
          >
            <Check v-if="modelValue.lookingFor === option.value" :size="10" />
          </span>
          <span class="text-xs font-semibold">{{ option.label }}</span>
        </label>
      </div>
    </fieldset>

    <!-- Date Bio -->
    <div class="space-y-1.5">
      <div class="flex items-center justify-between gap-2">
        <label for="date-bio" class="text-xs font-semibold text-slate-200">
          About me
        </label>
        <span
          class="text-[10px] font-mono tabular-nums"
          :class="
            modelValue.bio.length >= PROFILE_LIMITS.MAX_BIO_LENGTH
              ? 'text-amber-400'
              : 'text-slate-500'
          "
        >
          {{ modelValue.bio.length }}/{{ PROFILE_LIMITS.MAX_BIO_LENGTH }}
        </span>
      </div>
      <textarea
        id="date-bio"
        rows="3"
        :disabled="disabled"
        :maxlength="PROFILE_LIMITS.MAX_BIO_LENGTH"
        :value="modelValue.bio"
        :aria-invalid="Boolean(errors.bio)"
        :aria-describedby="errors.bio ? 'date-bio-err' : undefined"
        placeholder="Give someone an easy way to start a conversation with you..."
        @input="patchDate('bio', ($event.target as HTMLTextAreaElement).value)"
        class="w-full rounded-xl bg-slate-950/70 border p-3 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none disabled:opacity-50"
        :class="
          errors.bio
            ? 'border-rose-500/50 focus:ring-rose-500/40'
            : `border-white/10 ${lensTheme.ring}`
        "
      />
      <p
        v-if="errors.bio"
        id="date-bio-err"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.bio }}</span>
      </p>
    </div>

    <!-- Show University Privacy Toggle -->
    <div
      class="flex items-center justify-between gap-3 p-3.5 rounded-xl bg-slate-950/50 border border-white/10"
    >
      <div class="flex items-center gap-2.5 min-w-0">
        <GraduationCap :size="17" class="text-rose-400 shrink-0" aria-hidden="true" />
        <div class="min-w-0">
          <p class="text-xs font-semibold text-white">Show university on DATE card</p>
          <p class="text-[11px] text-slate-400 truncate">
            {{ university.trim() || 'Add your university in the shared section above' }}
          </p>
        </div>
      </div>

      <button
        type="button"
        role="switch"
        :aria-checked="modelValue.showUniversity"
        aria-label="Show university on DATE profile"
        :disabled="disabled"
        @click="patchDate('showUniversity', !modelValue.showUniversity)"
        class="relative inline-flex h-6 w-11 items-center rounded-full border transition-colors duration-200 cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-50"
        :class="
          modelValue.showUniversity
            ? 'bg-rose-500 border-rose-400/60'
            : 'bg-slate-800 border-white/15'
        "
      >
        <span
          aria-hidden="true"
          class="inline-block h-4 w-4 rounded-full bg-white shadow-sm transition-transform duration-200 motion-reduce:transition-none"
          :class="modelValue.showUniversity ? 'translate-x-5' : 'translate-x-1'"
        />
      </button>
    </div>

    <!-- Profile Prompts (Up to 3) -->
    <div class="space-y-3">
      <div class="flex items-center justify-between gap-2">
        <div>
          <p class="text-xs font-semibold text-slate-200">Conversation prompts</p>
          <p class="text-[11px] text-slate-400">
            Add up to {{ PROFILE_LIMITS.MAX_DATE_PROMPTS }} prompts that show on your profile card and chats.
          </p>
        </div>

        <button
          type="button"
          :disabled="disabled || !canAddPrompt"
          @click="addPrompt()"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-rose-500/15 hover:bg-rose-500/25 border border-rose-400/30 text-xs font-semibold text-rose-300 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>Add prompt</span>
        </button>
      </div>

      <!-- Prompt Cards -->
      <div v-if="modelValue.prompts.length > 0" class="space-y-3">
        <div
          v-for="(prompt, idx) in modelValue.prompts"
          :key="prompt.id"
          class="p-3.5 rounded-xl bg-slate-950/60 border border-white/10 space-y-2.5"
        >
          <div class="flex items-center gap-2">
            <Quote :size="14" class="text-rose-400 shrink-0" aria-hidden="true" />
            <input
              type="text"
              :disabled="disabled"
              :maxlength="PROFILE_LIMITS.MAX_PROMPT_QUESTION_LENGTH"
              :value="prompt.question"
              :aria-label="`Prompt ${idx + 1} question`"
              placeholder="Choose or write a prompt question..."
              @input="updatePrompt(prompt.id, 'question', ($event.target as HTMLInputElement).value)"
              class="flex-1 min-w-0 rounded-lg bg-slate-900/90 border border-white/10 px-3 py-1.5 text-xs font-semibold text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50"
              :class="lensTheme.ring"
            />
            <button
              type="button"
              :disabled="disabled"
              @click="removePrompt(prompt.id)"
              :aria-label="`Remove prompt ${idx + 1}`"
              class="min-w-[34px] min-h-[34px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 shrink-0"
            >
              <Trash2 :size="15" aria-hidden="true" />
            </button>
          </div>

          <div class="space-y-1">
            <textarea
              rows="2"
              :disabled="disabled"
              :maxlength="PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH"
              :value="prompt.answer"
              :aria-label="`Prompt ${idx + 1} answer`"
              placeholder="Write your answer..."
              @input="updatePrompt(prompt.id, 'answer', ($event.target as HTMLTextAreaElement).value)"
              class="w-full rounded-lg bg-slate-900/90 border border-white/10 p-2.5 text-xs text-slate-100 placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none disabled:opacity-50"
              :class="lensTheme.ring"
            />
            <div class="flex justify-end">
              <span class="text-[10px] font-mono tabular-nums text-slate-500">
                {{ prompt.answer.length }}/{{ PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH }}
              </span>
            </div>
          </div>
        </div>
      </div>

      <!-- Quick Prompt Ideas (click adds prompt directly when slots remain) -->
      <div
        v-if="canAddPrompt && availablePromptSuggestions.length > 0 && !disabled"
        class="flex flex-wrap items-center gap-1.5 pt-0.5"
      >
        <span class="text-[11px] text-slate-500 mr-0.5">Prompt ideas:</span>
        <button
          v-for="idea in availablePromptSuggestions.slice(0, 4)"
          :key="idea"
          type="button"
          @click="addPrompt(idea)"
          class="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-slate-800/70 hover:bg-slate-800 border border-white/10 text-[11px] text-slate-300 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
        >
          <Plus :size="11" class="text-rose-400" aria-hidden="true" />
          <span>{{ idea }}</span>
        </button>
      </div>

      <p
        v-if="errors.prompts"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.prompts }}</span>
      </p>
    </div>
  </div>
</template>