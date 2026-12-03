<!-- frontend/src/components/profile/LensVisibilityHeader.vue -->
<script setup lang="ts">
import { computed } from 'vue';
import { PauseCircle } from 'lucide-vue-next';
import { getLensTheme } from '../../utils/lensTheme';
import { LENS_FORM_ACCENTS } from './profileFormHelpers';
import type { ChatLens } from '../../types/chat';

export interface LensVisibilityHeaderProps {
  lens: ChatLens;
  title: string;
  description: string;
  isActive: boolean;
  disabled?: boolean;
}

const props = withDefaults(defineProps<LensVisibilityHeaderProps>(), {
  disabled: false,
});

const emit = defineEmits<{
  'update:isActive': [value: boolean];
}>();

const lensTheme = computed(() => getLensTheme(props.lens));
const accent = computed(() => LENS_FORM_ACCENTS[props.lens]);

const toggleActive = () => {
  if (props.disabled) return;
  emit('update:isActive', !props.isActive);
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
          <slot name="icon" />
        </div>
        <div class="min-w-0">
          <h3 class="text-base font-bold text-white">{{ title }}</h3>
          <p class="text-xs text-slate-400">{{ description }}</p>
        </div>
      </div>

      <div class="flex items-center gap-2.5 shrink-0">
        <span
          class="text-xs font-semibold"
          :class="isActive ? accent.activeText : 'text-slate-400'"
        >
          {{ isActive ? 'Active' : 'Paused' }}
        </span>
        <button
          type="button"
          role="switch"
          :aria-checked="isActive"
          :aria-label="`Toggle ${lens} profile visibility`"
          :disabled="disabled"
          @click="toggleActive"
          class="relative inline-flex h-6 w-11 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 disabled:opacity-50 disabled:cursor-not-allowed"
          :class="[
            accent.focusRing,
            isActive ? accent.switchOn : 'bg-slate-800 border-white/15',
          ]"
        >
          <span
            aria-hidden="true"
            class="inline-block h-4 w-4 rounded-full bg-white shadow-sm transition-transform duration-200 motion-reduce:transition-none"
            :class="isActive ? 'translate-x-5' : 'translate-x-1'"
          />
        </button>
      </div>
    </div>

    <!-- Paused Notice -->
    <div
      v-if="!isActive"
      role="status"
      class="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl border text-xs"
      :class="accent.pausedBanner"
    >
      <PauseCircle
        :size="16"
        class="shrink-0 mt-0.5"
        :class="accent.pausedIcon"
        aria-hidden="true"
      />
      <p><slot name="paused" /></p>
    </div>
  </div>
</template>