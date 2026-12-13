<script setup lang="ts">
import { computed } from 'vue';
import { MoreHorizontal, Clock } from 'lucide-vue-next';
import { getAvatarInitials } from '../../utils/avatar';

const props = defineProps<{
  id: number;
  title: string;
  category: string;
  icon?: string;
  isNew?: boolean;
  progress?: number;
  dueSoon?: boolean;
}>();

const emit = defineEmits<{
  click: [id: number];
  'open-options': [id: number];
}>();

const displayTitle = computed(() => props.title.trim() || 'Untitled Project');

const initials = computed(() =>
  props.icon ? null : getAvatarInitials(displayTitle.value, 2) || 'PR'
);

const clampedProgress = computed<number | null>(() => {
  if (typeof props.progress !== 'number' || !Number.isFinite(props.progress)) {
    return null;
  }
  return Math.min(100, Math.max(0, Math.round(props.progress)));
});
</script>

<template>
  <div class="relative w-full group rounded-xl">
    <button
      type="button"
      @click="emit('click', id)"
      class="w-full p-2.5 pr-9 rounded-xl border border-transparent hover:bg-white/5 hover:border-white/10 transition-colors motion-reduce:transition-none flex items-center gap-3 text-left outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 cursor-pointer"
    >
      <span
        aria-hidden="true"
        class="w-10 h-10 rounded-xl bg-gradient-to-br from-indigo-500/20 to-indigo-600/10 border border-indigo-500/20 text-indigo-400 flex items-center justify-center font-bold shadow-sm transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105 shrink-0 overflow-hidden"
        :class="dueSoon ? 'ring-2 ring-amber-500/50' : ''"
      >
        <span v-if="icon" class="text-lg">{{ icon }}</span>
        <span v-else class="text-[13px] tracking-wide">{{ initials }}</span>
      </span>

      <span class="flex-1 min-w-0 flex flex-col justify-center">
        <span class="flex items-center gap-2 mb-0.5">
          <span class="text-[13px] font-semibold text-slate-200 group-hover:text-white transition-colors truncate">
            {{ displayTitle }}
          </span>
          <span
            v-if="isNew"
            class="px-1.5 py-0.5 rounded text-[8px] font-bold bg-indigo-500/20 text-indigo-300 uppercase tracking-wider shrink-0 border border-indigo-500/20"
          >
            New
          </span>
          <Clock
            v-if="dueSoon"
            :size="12"
            class="text-amber-500 shrink-0 motion-safe:animate-pulse"
            title="Deadline approaching"
            aria-hidden="true"
          />
        </span>

        <span class="flex items-center justify-between gap-2 mt-0.5">
          <span class="text-[11px] text-slate-400/90 truncate">{{ category }}</span>
          <span
            v-if="clampedProgress !== null"
            class="text-[10px] font-medium tabular-nums shrink-0"
            :class="clampedProgress === 100 ? 'text-emerald-400' : 'text-indigo-400'"
          >
            {{ clampedProgress }}%
          </span>
        </span>

        <span
          v-if="clampedProgress !== null"
          role="progressbar"
          :aria-valuenow="clampedProgress"
          aria-valuemin="0"
          aria-valuemax="100"
          :aria-label="`${displayTitle} progress`"
          class="block w-full bg-slate-700/50 rounded-full h-1 mt-1.5 overflow-hidden"
        >
          <span
            class="block h-1 rounded-full transition-[width] duration-500 motion-reduce:transition-none"
            :class="clampedProgress === 100 ? 'bg-emerald-500' : 'bg-indigo-500'"
            :style="{ width: `${clampedProgress}%` }"
          />
        </span>
      </span>
    </button>

    <button
      type="button"
      :aria-label="`Project options for ${displayTitle}`"
      title="Project options"
      @click="emit('open-options', id)"
      class="absolute right-2 top-1/2 -translate-y-1/2 p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-700/60 transition-opacity motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 opacity-0 group-hover:opacity-100 group-focus-within:opacity-100 focus-visible:opacity-100 [@media(hover:none)]:opacity-100"
    >
      <MoreHorizontal :size="16" aria-hidden="true" />
    </button>
  </div>
</template>