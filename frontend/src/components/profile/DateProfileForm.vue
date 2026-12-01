<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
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
  Check,
  Upload,
} from 'lucide-vue-next';
import LensVisibilityHeader from './LensVisibilityHeader.vue';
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
import {
  LENS_FORM_ACCENTS,
  MAX_PHOTO_CAPTION_LENGTH,
  counterClass,
  hasFilePayload,
  scrollIntoViewSafe,
} from './profileFormHelpers';

export type DateFieldKey = keyof ProfileValidationErrors['DATE'];

export interface DateProfileFormProps {
  modelValue: DateLensProfile;
  university?: string;
  errors?: ProfileValidationErrors['DATE'];
  photoError?: string | null;
  disabled?: boolean;
  idPrefix?: string;
}

interface PromptValidationState {
  questionInvalid: boolean;
  answerInvalid: boolean;
  cardInvalid: boolean;
}

const VALID_PROMPT_STATE: PromptValidationState = {
  questionInvalid: false,
  answerInvalid: false,
  cardInvalid: false,
};

const props = withDefaults(defineProps<DateProfileFormProps>(), {
  university: '',
  errors: () => ({}),
  photoError: null,
  disabled: false,
  idPrefix: undefined,
});

const emit = defineEmits<{
  'update:modelValue': [value: DateLensProfile];
  'upload-photos': [files: File[]];
}>();

const generatedId = useId();
const prefix = computed(() => props.idPrefix || `date-profile-${generatedId}`);
const lookingForName = computed(() => `${prefix.value}-looking-for`);
const photoUploadErrorId = computed(() => `${prefix.value}-photo-upload-err`);
const fieldId = (field: DateFieldKey) => `${prefix.value}-${field}`;
const errorId = (field: DateFieldKey) => `${prefix.value}-${field}-err`;

const photoDescribedBy = computed(() => {
  const ids: string[] = [];
  if (props.photoError) ids.push(photoUploadErrorId.value);
  if (props.errors.photos && props.errors.photos !== props.photoError) {
    ids.push(errorId('photos'));
  }
  return ids.length > 0 ? ids.join(' ') : undefined;
});

const lensTheme = computed(() => getLensTheme('DATE'));
const accent = LENS_FORM_ACCENTS.DATE;

const photoGalleryRef = ref<HTMLElement | null>(null);
const photoInputRef = ref<HTMLInputElement | null>(null);
const addPhotoBtnRef = ref<HTMLButtonElement | null>(null);
const bioTextareaRef = ref<HTMLTextAreaElement | null>(null);
const promptsSectionRef = ref<HTMLElement | null>(null);
const addPromptBtnRef = ref<HTMLButtonElement | null>(null);

const photoMoveLeftRefs = new Map<string, HTMLButtonElement>();
const photoMoveRightRefs = new Map<string, HTMLButtonElement>();
const photoRemoveRefs = new Map<string, HTMLButtonElement>();
const promptQuestionRefs = new Map<string, HTMLInputElement>();
const promptAnswerRefs = new Map<string, HTMLTextAreaElement>();

const failedPhotoUrls = ref<Record<string, string>>({});
const photoNotice = ref<string | null>(null);
const isDraggingPhotos = ref(false);
let dragDepth = 0;
let photoNoticeTimer: ReturnType<typeof setTimeout> | null = null;
let isUnmounted = false;

const remainingPhotoSlots = computed(() =>
  Math.max(0, PROFILE_LIMITS.MAX_DATE_PHOTOS - props.modelValue.photos.length)
);
const canAddPhotos = computed(() => remainingPhotoSlots.value > 0);
const canAddPrompt = computed(
  () => props.modelValue.prompts.length < PROFILE_LIMITS.MAX_DATE_PROMPTS
);

const renderedPhotos = computed(() =>
  props.modelValue.photos.map((photo) => {
    const safeUrl = sanitizeSafeUrl(photo.url, { allowBlob: true, allowRelative: true });
    const hasFailed = Boolean(safeUrl && failedPhotoUrls.value[photo.id] === safeUrl);
    return {
      photo,
      safeUrl,
      canRenderImage: Boolean(safeUrl) && !hasFailed,
    };
  })
);

const usedPromptQuestions = computed(
  () => new Set(props.modelValue.prompts.map((p) => p.question.trim().toLowerCase()))
);

const availablePromptSuggestions = computed(() =>
  DATE_PROMPT_SUGGESTIONS.filter(
    (q) => !usedPromptQuestions.value.has(q.trim().toLowerCase())
  )
);

const promptValidationMap = computed(() => {
  const map = new Map<string, PromptValidationState>();
  if (!props.errors.prompts) return map;

  for (const prompt of props.modelValue.prompts) {
    const question = prompt.question.trim();
    const answer = prompt.answer.trim();
    if (!question && !answer) {
      map.set(prompt.id, VALID_PROMPT_STATE);
      continue;
    }
    const questionInvalid = !question;
    const answerInvalid = !answer;
    map.set(prompt.id, {
      questionInvalid,
      answerInvalid,
      cardInvalid: questionInvalid || answerInvalid,
    });
  }

  return map;
});

const getPromptValidation = (id: string): PromptValidationState =>
  promptValidationMap.value.get(id) ?? VALID_PROMPT_STATE;

watch(
  () => props.modelValue.photos,
  (photos) => {
    const activeIds = new Set(photos.map((p) => p.id));
    const current = failedPhotoUrls.value;
    let changed = false;
    const pruned: Record<string, string> = {};

    for (const [id, failedUrl] of Object.entries(current)) {
      if (activeIds.has(id)) {
        pruned[id] = failedUrl;
      } else {
        changed = true;
      }
    }

    if (changed) {
      failedPhotoUrls.value = pruned;
    }
  }
);

watch(
  () => props.disabled || !canAddPhotos.value,
  (cannotDrop) => {
    if (cannotDrop) {
      dragDepth = 0;
      isDraggingPhotos.value = false;
    }
  }
);

const createMapRefSetter =
  <T extends HTMLElement>(
    map: Map<string, T>,
    ctor: abstract new (...args: never[]) => T
  ) =>
  (id: string, el: unknown) => {
    if (el instanceof ctor) map.set(id, el);
    else map.delete(id);
  };

const setPhotoMoveLeftRef = createMapRefSetter(photoMoveLeftRefs, HTMLButtonElement);
const setPhotoMoveRightRef = createMapRefSetter(photoMoveRightRefs, HTMLButtonElement);
const setPhotoRemoveRef = createMapRefSetter(photoRemoveRefs, HTMLButtonElement);
const setPromptQuestionRef = createMapRefSetter(promptQuestionRefs, HTMLInputElement);
const setPromptAnswerRef = createMapRefSetter(promptAnswerRefs, HTMLTextAreaElement);

const clearPhotoNotice = () => {
  photoNotice.value = null;
  if (photoNoticeTimer) {
    clearTimeout(photoNoticeTimer);
    photoNoticeTimer = null;
  }
};

const showPhotoNotice = (message: string) => {
  photoNotice.value = message;
  if (photoNoticeTimer) clearTimeout(photoNoticeTimer);
  photoNoticeTimer = setTimeout(() => {
    photoNotice.value = null;
    photoNoticeTimer = null;
  }, 3200);
};

const patchDate = <K extends keyof DateLensProfile>(key: K, value: DateLensProfile[K]) => {
  if (props.disabled) return;
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value,
  });
};

const markPhotoFailed = (id: string, safeUrl: string | null) => {
  if (!safeUrl) return;
  failedPhotoUrls.value = { ...failedPhotoUrls.value, [id]: safeUrl };
};

const queuePhotoFiles = (files: File[]) => {
  if (files.length === 0 || props.disabled || !canAddPhotos.value) return;

  const limit = remainingPhotoSlots.value;
  if (files.length > limit) {
    showPhotoNotice(
      `Only the first ${limit} ${limit === 1 ? 'photo was' : 'photos were'} added (max ${PROFILE_LIMITS.MAX_DATE_PHOTOS}).`
    );
  } else {
    clearPhotoNotice();
  }

  emit('upload-photos', files.slice(0, limit));
};

const handlePhotosSelected = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const files = input.files ? Array.from(input.files) : [];
  input.value = '';
  queuePhotoFiles(files);
};

const handleGalleryDragEnter = (event: DragEvent) => {
  if (props.disabled || !canAddPhotos.value || !hasFilePayload(event)) return;
  dragDepth++;
  isDraggingPhotos.value = true;
};

const handleGalleryDragOver = (event: DragEvent) => {
  if (!hasFilePayload(event)) return;
  if (event.dataTransfer) {
    event.dataTransfer.dropEffect = props.disabled || !canAddPhotos.value ? 'none' : 'copy';
  }
};

const handleGalleryDragLeave = () => {
  if (dragDepth === 0) return;
  dragDepth = Math.max(0, dragDepth - 1);
  if (dragDepth === 0) {
    isDraggingPhotos.value = false;
  }
};

const handleGalleryDrop = (event: DragEvent) => {
  dragDepth = 0;
  isDraggingPhotos.value = false;
  if (props.disabled || !canAddPhotos.value) return;

  const rawFiles = event.dataTransfer?.files ? Array.from(event.dataTransfer.files) : [];
  if (rawFiles.length === 0) return;
  const imageFiles = rawFiles.filter((f) => f.type.startsWith('image/'));
  queuePhotoFiles(imageFiles.length > 0 ? imageFiles : rawFiles);
};

const removePhoto = (id: string, index: number) => {
  if (props.disabled) return;
  const next = props.modelValue.photos.filter((photo) => photo.id !== id);
  patchDate('photos', next);

  nextTick(() => {
    if (isUnmounted) return;
    const neighbor = next[Math.min(index, next.length - 1)];
    if (neighbor) {
      photoRemoveRefs.get(neighbor.id)?.focus();
    } else {
      addPhotoBtnRef.value?.focus();
    }
  });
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

  nextTick(() => {
    if (isUnmounted) return;
    const movedId = current.id;
    const preferred =
      delta === -1
        ? photoMoveLeftRefs.get(movedId) ?? photoMoveRightRefs.get(movedId)
        : photoMoveRightRefs.get(movedId) ?? photoMoveLeftRefs.get(movedId);
    (preferred ?? photoRemoveRefs.get(movedId))?.focus();
  });
};

const updatePhotoCaption = (id: string, caption: string) => {
  if (props.disabled) return;
  const next = props.modelValue.photos.map((photo) =>
    photo.id === id ? { ...photo, caption } : photo
  );
  patchDate('photos', next);
};

const addPrompt = (presetQuestion = '') => {
  if (props.disabled || !canAddPrompt.value) return;
  const newId = createProfileItemId('date-prompt');
  const next: DatePrompt[] = [
    ...props.modelValue.prompts,
    {
      id: newId,
      question: presetQuestion,
      answer: '',
    },
  ];
  patchDate('prompts', next);

  nextTick(() => {
    if (isUnmounted) return;
    if (presetQuestion.trim()) {
      promptAnswerRefs.get(newId)?.focus();
    } else {
      promptQuestionRefs.get(newId)?.focus();
    }
  });
};

const updatePrompt = (id: string, field: 'question' | 'answer', value: string) => {
  if (props.disabled) return;
  const next = props.modelValue.prompts.map((prompt) =>
    prompt.id === id ? { ...prompt, [field]: value } : prompt
  );
  patchDate('prompts', next);
};

const removePrompt = (id: string, index: number) => {
  if (props.disabled) return;
  const next = props.modelValue.prompts.filter((prompt) => prompt.id !== id);
  patchDate('prompts', next);

  nextTick(() => {
    if (isUnmounted) return;
    if (next.length === 0) {
      addPromptBtnRef.value?.focus();
      return;
    }
    const target = next[Math.min(index, next.length - 1)];
    if (target) {
      promptQuestionRefs.get(target.id)?.focus();
    }
  });
};

const focusFirstError = (): boolean => {
  if (props.photoError || props.errors.photos) {
    const target =
      canAddPhotos.value && !props.disabled ? addPhotoBtnRef.value : photoGalleryRef.value;
    if (target) {
      target.focus();
      scrollIntoViewSafe(target);
      return true;
    }
  }
  if (props.errors.bio && bioTextareaRef.value) {
    bioTextareaRef.value.focus();
    scrollIntoViewSafe(bioTextareaRef.value);
    return true;
  }
  if (props.errors.prompts) {
    const invalidPrompt = props.modelValue.prompts.find(
      (prompt) => getPromptValidation(prompt.id).cardInvalid
    );

    let targetEl: HTMLElement | null | undefined;
    if (invalidPrompt) {
      const state = getPromptValidation(invalidPrompt.id);
      targetEl = state.questionInvalid
        ? promptQuestionRefs.get(invalidPrompt.id)
        : (promptAnswerRefs.get(invalidPrompt.id) ?? promptQuestionRefs.get(invalidPrompt.id));
    } else if (canAddPrompt.value && !props.disabled) {
      targetEl = addPromptBtnRef.value;
    } else if (props.modelValue.prompts[0]) {
      targetEl = promptQuestionRefs.get(props.modelValue.prompts[0].id);
    } else {
      targetEl = promptsSectionRef.value;
    }

    if (targetEl) {
      targetEl.focus();
      scrollIntoViewSafe(targetEl);
      return true;
    }
  }
  return false;
};

defineExpose({ focusFirstError });

onUnmounted(() => {
  isUnmounted = true;
  photoMoveLeftRefs.clear();
  photoMoveRightRefs.clear();
  photoRemoveRefs.clear();
  promptQuestionRefs.clear();
  promptAnswerRefs.clear();
  clearPhotoNotice();
});
</script>

<template>
  <div class="space-y-6">
    <LensVisibilityHeader
      lens="DATE"
      title="DATE Identity"
      description="Completely separate from PRO and SOCIAL — control your photos, prompts, and visibility."
      :is-active="modelValue.isActive"
      :disabled="disabled"
      @update:is-active="patchDate('isActive', $event)"
    >
      <template #icon>
        <Flame :size="19" aria-hidden="true" />
      </template>
      <template #paused>
        Your <strong class="text-white">DATE</strong> profile is paused. You won't be shown in
        discovery decks, while your existing matches and chats stay intact.
      </template>
    </LensVisibilityHeader>

    <div
      ref="photoGalleryRef"
      tabindex="-1"
      @dragenter.prevent="handleGalleryDragEnter"
      @dragover.prevent="handleGalleryDragOver"
      @dragleave="handleGalleryDragLeave"
      @drop.prevent="handleGalleryDrop"
      class="space-y-3 rounded-xl transition-colors duration-200 motion-reduce:transition-none outline-none"
      :class="isDraggingPhotos ? `p-3 border ${accent.dragZone}` : ''"
    >
      <div class="flex items-center justify-between gap-2">
        <div>
          <p class="text-xs font-semibold text-slate-200">Photo gallery</p>
          <p class="text-[11px] text-slate-400">
            First photo is your main cover on DATE. Drop or upload up to
            {{ PROFILE_LIMITS.MAX_DATE_PHOTOS }} photos ({{ PROFILE_LIMITS.MAX_IMAGE_SIZE_MB }} MB
            max each).
          </p>
        </div>
        <span
          class="text-[11px] font-mono tabular-nums shrink-0"
          :class="counterClass(modelValue.photos.length, PROFILE_LIMITS.MAX_DATE_PHOTOS)"
        >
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
        <div
          v-for="({ photo, safeUrl, canRenderImage }, idx) in renderedPhotos"
          :key="photo.id"
          class="rounded-xl overflow-hidden bg-slate-950/70 border border-white/10 flex flex-col"
        >
          <div class="relative aspect-[4/5] bg-slate-900 overflow-hidden">
            <img
              v-if="canRenderImage && safeUrl"
              :key="safeUrl"
              :src="safeUrl"
              loading="lazy"
              decoding="async"
              referrerpolicy="no-referrer"
              draggable="false"
              :alt="photo.caption?.trim() || `Date profile photo ${idx + 1}`"
              @error="markPhotoFailed(photo.id, safeUrl)"
              class="w-full h-full object-cover"
            />
            <div
              v-else
              class="w-full h-full flex items-center justify-center text-xs text-slate-500 p-3 text-center"
            >
              Image unavailable
            </div>

            <span
              v-if="idx === 0"
              class="absolute top-2 left-2 inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-rose-500/90 text-white text-[10px] font-bold shadow-md"
            >
              <Star :size="10" aria-hidden="true" />
              <span>Main</span>
            </span>

            <div class="absolute bottom-2 inset-x-2 flex items-center justify-between gap-1">
              <div class="flex items-center gap-1">
                <button
                  v-if="idx > 0"
                  :ref="(el) => setPhotoMoveLeftRef(photo.id, el)"
                  type="button"
                  :disabled="disabled"
                  @click="movePhoto(idx, -1)"
                  :aria-label="`Move photo ${idx + 1} earlier`"
                  title="Move left"
                  class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-slate-900 border border-white/15 text-slate-200 flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  <ArrowLeft :size="13" aria-hidden="true" />
                </button>
                <button
                  v-if="idx < renderedPhotos.length - 1"
                  :ref="(el) => setPhotoMoveRightRef(photo.id, el)"
                  type="button"
                  :disabled="disabled"
                  @click="movePhoto(idx, 1)"
                  :aria-label="`Move photo ${idx + 1} later`"
                  title="Move right"
                  class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-slate-900 border border-white/15 text-slate-200 flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  <ArrowRight :size="13" aria-hidden="true" />
                </button>
              </div>

              <button
                :ref="(el) => setPhotoRemoveRef(photo.id, el)"
                type="button"
                :disabled="disabled"
                @click="removePhoto(photo.id, idx)"
                :aria-label="`Remove photo ${idx + 1}`"
                title="Remove photo"
                class="w-7 h-7 rounded-lg bg-slate-950/80 hover:bg-rose-600 border border-white/15 text-rose-300 hover:text-white flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
              >
                <Trash2 :size="13" aria-hidden="true" />
              </button>
            </div>
          </div>

          <input
            type="text"
            autocomplete="off"
            :disabled="disabled"
            :maxlength="MAX_PHOTO_CAPTION_LENGTH"
            :value="photo.caption ?? ''"
            :aria-label="`Caption for photo ${idx + 1}`"
            placeholder="Optional caption..."
            @input="updatePhotoCaption(photo.id, ($event.target as HTMLInputElement).value)"
            class="w-full bg-slate-950/90 border-t border-white/10 px-2.5 py-1.5 text-[11px] text-slate-200 placeholder:text-slate-600 focus:outline-none focus:bg-slate-900 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-400/70 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          />
        </div>

        <button
          v-if="canAddPhotos"
          ref="addPhotoBtnRef"
          type="button"
          :disabled="disabled"
          @click="photoInputRef?.click()"
          :aria-describedby="photoDescribedBy"
          class="aspect-[4/5] rounded-xl border-2 border-dashed border-white/15 hover:border-rose-400/50 bg-slate-950/40 hover:bg-rose-500/5 flex flex-col items-center justify-center gap-2 p-3 text-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
        >
          <span
            class="w-10 h-10 rounded-xl bg-rose-500/15 border border-rose-500/25 text-rose-300 flex items-center justify-center"
          >
            <Upload v-if="isDraggingPhotos" :size="18" aria-hidden="true" />
            <ImagePlus v-else :size="18" aria-hidden="true" />
          </span>
          <span class="text-xs font-semibold text-slate-200">
            {{ isDraggingPhotos ? 'Drop photos' : 'Add photo' }}
          </span>
          <span class="text-[10px] text-slate-500">
            {{ remainingPhotoSlots }} {{ remainingPhotoSlots === 1 ? 'slot' : 'slots' }} left
          </span>
        </button>
      </div>

      <p v-if="photoNotice" role="status" aria-live="polite" class="text-[11px] text-amber-300">
        {{ photoNotice }}
      </p>

      <p
        v-if="photoError"
        :id="photoUploadErrorId"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ photoError }}</span>
      </p>

      <p
        v-if="errors.photos && errors.photos !== photoError"
        :id="errorId('photos')"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.photos }}</span>
      </p>
    </div>

    <fieldset class="space-y-2.5" :disabled="disabled">
      <legend class="text-xs font-semibold text-slate-200">Looking for</legend>
      <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        <label
          v-for="option in DATE_LOOKING_FOR_OPTIONS"
          :key="option.value"
          class="relative flex items-center gap-2.5 p-3 rounded-xl border transition-colors select-none"
          :class="[
            accent.radioFocusRing,
            modelValue.lookingFor === option.value
              ? accent.cardSelected
              : 'bg-slate-950/50 border-white/10 text-slate-300 hover:bg-slate-800/50',
            disabled ? 'opacity-50 cursor-not-allowed' : 'cursor-pointer',
          ]"
        >
          <input
            type="radio"
            :name="lookingForName"
            class="sr-only"
            :value="option.value"
            :checked="modelValue.lookingFor === option.value"
            @change="patchDate('lookingFor', option.value)"
          />
          <span
            class="w-4 h-4 rounded-full border flex items-center justify-center shrink-0 transition-colors"
            :class="
              modelValue.lookingFor === option.value
                ? accent.radioChecked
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

    <div class="space-y-1.5">
      <div class="flex items-center justify-between gap-2">
        <label :for="fieldId('bio')" class="text-xs font-semibold text-slate-200">
          About me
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
        placeholder="Give someone an easy way to start a conversation with you..."
        @input="patchDate('bio', ($event.target as HTMLTextAreaElement).value)"
        class="w-full rounded-xl bg-slate-950/70 border p-3 text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none disabled:opacity-50 disabled:cursor-not-allowed"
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
        class="relative inline-flex h-6 w-11 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
        :class="
          modelValue.showUniversity
            ? accent.switchOn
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

    <div ref="promptsSectionRef" tabindex="-1" class="space-y-3 outline-none">
      <div class="flex items-center justify-between gap-2">
        <div>
          <div class="flex items-center gap-2">
            <p class="text-xs font-semibold text-slate-200">Conversation prompts</p>
            <span
              class="text-[10px] font-mono tabular-nums"
              :class="counterClass(modelValue.prompts.length, PROFILE_LIMITS.MAX_DATE_PROMPTS)"
            >
              {{ modelValue.prompts.length }}/{{ PROFILE_LIMITS.MAX_DATE_PROMPTS }}
            </span>
          </div>
          <p class="text-[11px] text-slate-400">
            Add up to {{ PROFILE_LIMITS.MAX_DATE_PROMPTS }} prompts that show on your profile card
            and chats.
          </p>
        </div>

        <button
          ref="addPromptBtnRef"
          type="button"
          :disabled="disabled || !canAddPrompt"
          @click="addPrompt()"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs font-semibold transition-colors cursor-pointer outline-none focus-visible:ring-2 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
          :class="accent.addBtn"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>Add prompt</span>
        </button>
      </div>

      <div v-if="modelValue.prompts.length > 0" class="space-y-3">
        <div
          v-for="(prompt, idx) in modelValue.prompts"
          :key="prompt.id"
          class="p-3.5 rounded-xl bg-slate-950/60 border space-y-2.5 transition-colors"
          :class="
            getPromptValidation(prompt.id).cardInvalid ? 'border-rose-500/50' : 'border-white/10'
          "
        >
          <div class="flex items-center gap-2">
            <Quote :size="14" class="text-rose-400 shrink-0" aria-hidden="true" />
            <input
              :ref="(el) => setPromptQuestionRef(prompt.id, el)"
              type="text"
              autocomplete="off"
              :disabled="disabled"
              :maxlength="PROFILE_LIMITS.MAX_PROMPT_QUESTION_LENGTH"
              :value="prompt.question"
              :aria-label="`Prompt ${idx + 1} question`"
              :aria-invalid="getPromptValidation(prompt.id).questionInvalid"
              :aria-describedby="
                errors.prompts && getPromptValidation(prompt.id).questionInvalid
                  ? errorId('prompts')
                  : undefined
              "
              placeholder="Choose or write a prompt question..."
              @input="updatePrompt(prompt.id, 'question', ($event.target as HTMLInputElement).value)"
              class="flex-1 min-w-0 rounded-lg bg-slate-900/90 border px-3 py-1.5 text-xs font-semibold text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
              :class="
                getPromptValidation(prompt.id).questionInvalid
                  ? 'border-rose-500/50 focus:ring-rose-500/40'
                  : `border-white/10 ${lensTheme.ring}`
              "
            />
            <button
              type="button"
              :disabled="disabled"
              @click="removePrompt(prompt.id, idx)"
              :aria-label="`Remove prompt ${idx + 1}`"
              class="min-w-[34px] min-h-[34px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
            >
              <Trash2 :size="15" aria-hidden="true" />
            </button>
          </div>

          <div class="space-y-1">
            <textarea
              :ref="(el) => setPromptAnswerRef(prompt.id, el)"
              rows="2"
              :disabled="disabled"
              :maxlength="PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH"
              :value="prompt.answer"
              :aria-label="`Prompt ${idx + 1} answer`"
              :aria-invalid="getPromptValidation(prompt.id).answerInvalid"
              :aria-describedby="
                errors.prompts && getPromptValidation(prompt.id).answerInvalid
                  ? errorId('prompts')
                  : undefined
              "
              placeholder="Write your answer..."
              @input="updatePrompt(prompt.id, 'answer', ($event.target as HTMLTextAreaElement).value)"
              class="w-full rounded-lg bg-slate-900/90 border p-2.5 text-xs text-slate-100 placeholder:text-slate-500 focus:outline-none focus:ring-2 transition-colors resize-none disabled:opacity-50 disabled:cursor-not-allowed"
              :class="
                getPromptValidation(prompt.id).answerInvalid
                  ? 'border-rose-500/50 focus:ring-rose-500/40'
                  : `border-white/10 ${lensTheme.ring}`
              "
            />
            <div class="flex justify-end">
              <span
                class="text-[10px] font-mono tabular-nums"
                :class="
                  counterClass(prompt.answer.length, PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH)
                "
              >
                {{ prompt.answer.length }}/{{ PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH }}
              </span>
            </div>
          </div>
        </div>
      </div>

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
        :id="errorId('prompts')"
        role="alert"
        class="flex items-center gap-1.5 text-xs text-rose-400"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>{{ errors.prompts }}</span>
      </p>
    </div>
  </div>
</template>