<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue';
import { Camera, RotateCcw, AlertCircle, Upload } from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { getLensTheme } from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import { PROFILE_IMAGE_ACCEPT } from '../../types/profile';
import { LENS_FORM_ACCENTS, hasFilePayload } from './profileFormHelpers';
import type { ChatLens } from '../../types/chat';

export interface LensAvatarPickerProps {
  lens: ChatLens;
  avatarOverrideUrl?: string | null;
  defaultAvatarUrl?: string | null;
  displayName?: string;
  description: string;
  avatarError?: string | null;
  disabled?: boolean;
}

const props = withDefaults(defineProps<LensAvatarPickerProps>(), {
  avatarOverrideUrl: null,
  defaultAvatarUrl: null,
  displayName: 'User',
  avatarError: null,
  disabled: false,
});

const emit = defineEmits<{
  'upload-avatar': [file: File];
  'clear-avatar': [];
}>();

const lensTheme = computed(() => getLensTheme(props.lens));
const accent = computed(() => LENS_FORM_ACCENTS[props.lens]);

const fileInputRef = ref<HTMLInputElement | null>(null);
const uploadBtnRef = ref<HTMLButtonElement | null>(null);
const avatarImgRef = ref<HTMLImageElement | null>(null);

const avatarFailed = ref(false);
const isDraggingFile = ref(false);
let dragDepth = 0;
let isUnmounted = false;

const hasCustomAvatar = computed(() => Boolean(props.avatarOverrideUrl?.trim()));

const safeCustomAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.avatarOverrideUrl, {
    allowBlob: true,
    allowRelative: true,
  })
);

const safeDefaultAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.defaultAvatarUrl, {
    allowBlob: true,
    allowRelative: true,
  })
);

const safeEffectiveAvatarUrl = computed(() =>
  hasCustomAvatar.value ? safeCustomAvatarUrl.value : safeDefaultAvatarUrl.value
);

const isCustomAvatarBroken = computed(
  () => hasCustomAvatar.value && (!safeCustomAvatarUrl.value || avatarFailed.value)
);

const hasValidAvatar = computed(
  () => Boolean(safeEffectiveAvatarUrl.value) && !avatarFailed.value
);

const avatarTone = computed(() => getAvatarTone(props.displayName));
const avatarInitials = computed(() => getAvatarInitials(props.displayName, 2) || '?');

const syncCachedAvatarError = async () => {
  const expectedUrl = safeEffectiveAvatarUrl.value;
  if (!expectedUrl || avatarFailed.value) return;

  await nextTick();
  if (isUnmounted || safeEffectiveAvatarUrl.value !== expectedUrl) return;

  const img = avatarImgRef.value;
  if (img && img.complete && img.naturalWidth === 0) {
    avatarFailed.value = true;
  }
};

watch(safeEffectiveAvatarUrl, () => {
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

onMounted(syncCachedAvatarError);

onUnmounted(() => {
  isUnmounted = true;
});
</script>

<template>
  <div
    @dragenter.prevent="handleDragEnter"
    @dragover.prevent="handleDragOver"
    @dragleave="handleDragLeave"
    @drop.prevent="handleDrop"
    class="flex flex-col sm:flex-row sm:items-center gap-4 p-4 rounded-xl border transition-colors duration-200 motion-reduce:transition-none"
    :class="isDraggingFile ? accent.dragZone : 'bg-slate-950/50 border-white/10'"
  >
    <button
      type="button"
      :disabled="disabled"
      @click="openFilePicker"
      :aria-label="
        hasCustomAvatar
          ? `Replace ${lens} profile photo`
          : `Upload custom ${lens} profile photo`
      "
      class="group relative w-16 h-16 rounded-xl overflow-hidden border shadow-md flex items-center justify-center text-base font-bold shrink-0 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
      :class="[
        accent.focusRing,
        hasValidAvatar
          ? 'bg-slate-800 border-white/15'
          : `${avatarTone.surface} ${avatarTone.border}`,
      ]"
    >
      <img
        v-if="hasValidAvatar && safeEffectiveAvatarUrl"
        ref="avatarImgRef"
        :key="safeEffectiveAvatarUrl"
        :src="safeEffectiveAvatarUrl"
        width="64"
        height="64"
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
        :class="
          isDraggingFile
            ? 'opacity-100'
            : 'opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100'
        "
      >
        <Upload v-if="isDraggingFile" :size="18" />
        <Camera v-else :size="18" />
      </span>
    </button>

    <div class="flex-1 min-w-0 space-y-2">
      <div class="flex flex-wrap items-center gap-2">
        <p class="text-xs font-semibold text-white">{{ lens }} profile photo</p>
        <span
          class="px-2 py-0.5 rounded-full text-[10px] font-medium border"
          :class="
            hasCustomAvatar
              ? lensTheme.chip
              : 'bg-slate-800/80 border-white/10 text-slate-400'
          "
        >
          {{ hasCustomAvatar ? `Custom ${lens} photo` : 'Using default photo' }}
        </span>
      </div>

      <p class="text-[11px] text-slate-400">{{ description }}</p>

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
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 border border-white/10 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 disabled:opacity-50 disabled:cursor-not-allowed"
          :class="accent.focusRing"
        >
          <Camera :size="13" aria-hidden="true" />
          <span>{{ hasCustomAvatar ? 'Replace photo' : 'Use custom photo' }}</span>
        </button>

        <button
          v-if="hasCustomAvatar"
          type="button"
          :disabled="disabled"
          @click="handleClearAvatar"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-medium text-slate-300 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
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
        v-else-if="isCustomAvatarBroken"
        role="status"
        class="flex items-center gap-1.5 text-[11px] text-amber-300"
      >
        <AlertCircle :size="13" class="shrink-0" aria-hidden="true" />
        <span>Custom photo couldn't be loaded. Replace it or revert to default.</span>
      </p>
    </div>
  </div>
</template>