<script setup lang="ts">
import { Heart, X, Star, RotateCcw } from 'lucide-vue-next';

withDefaults(
  defineProps<{
    canUndo: boolean;
    disabled?: boolean;
  }>(),
  {
    disabled: false,
  }
);

const emit = defineEmits<{
  pass: [];
  like: [];
  'super-like': [];
  undo: [];
}>();
</script>

<template>
  <div
    role="group"
    aria-label="Discovery actions"
    class="mt-5 flex items-center justify-center gap-3.5 sm:gap-5"
  >
    <button
      type="button"
      aria-label="Undo last action"
      title="Undo"
      :disabled="!canUndo || disabled"
      @click="emit('undo')"
      class="flex h-12 w-12 items-center justify-center rounded-full bg-amber-400 text-slate-900 shadow-md transition-[transform,box-shadow,background-color] duration-200 motion-reduce:transition-none motion-reduce:transform-none enabled:hover:scale-110 enabled:hover:bg-amber-300 enabled:active:scale-95 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-amber-300 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 disabled:opacity-35 disabled:cursor-not-allowed"
    >
      <RotateCcw :size="21" aria-hidden="true" />
    </button>

    <button
      type="button"
      aria-label="Pass"
      title="Pass"
      :disabled="disabled"
      @click="emit('pass')"
      class="flex h-14 w-14 items-center justify-center rounded-full bg-slate-700 text-white shadow-md transition-[transform,box-shadow,background-color] duration-200 motion-reduce:transition-none motion-reduce:transform-none enabled:hover:scale-110 enabled:hover:bg-rose-600 enabled:active:scale-95 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 disabled:opacity-35 disabled:cursor-not-allowed"
    >
      <X :size="28" aria-hidden="true" />
    </button>

    <button
      type="button"
      aria-label="Super Like"
      title="Super Like"
      :disabled="disabled"
      @click="emit('super-like')"
      class="flex h-12 w-12 items-center justify-center rounded-full bg-sky-600 text-white shadow-md transition-[transform,box-shadow,background-color] duration-200 motion-reduce:transition-none motion-reduce:transform-none enabled:hover:scale-110 enabled:hover:bg-sky-500 enabled:active:scale-95 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-sky-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 disabled:opacity-35 disabled:cursor-not-allowed"
    >
      <Star :size="21" aria-hidden="true" />
    </button>

    <button
      type="button"
      aria-label="Like"
      title="Like"
      :disabled="disabled"
      @click="emit('like')"
      class="flex h-14 w-14 items-center justify-center rounded-full bg-rose-600 text-white shadow-[0_0_20px_rgba(225,29,72,0.4)] transition-[transform,box-shadow,background-color] duration-200 motion-reduce:transition-none motion-reduce:transform-none enabled:hover:scale-110 enabled:hover:bg-rose-500 enabled:hover:shadow-[0_0_30px_rgba(225,29,72,0.7)] enabled:active:scale-95 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 disabled:opacity-35 disabled:cursor-not-allowed"
    >
      <Heart :size="27" aria-hidden="true" />
    </button>
  </div>
</template>