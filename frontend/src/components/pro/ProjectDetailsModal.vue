<!-- frontend/src/components/pro/ProjectDetailsModal.vue -->
<script setup lang="ts">
import { ref, watch } from 'vue';
import type { Project } from '../../stores/useProStore';

const props = defineProps<{
  project: Project | null;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
  (
    e: 'save',
    projectId: number,
    updates: { progress: number; dueSoon: boolean; dueDate: string | null }
  ): void;
  (e: 'delete', projectId: number): void;
}>();

const progress = ref(0);
const dueSoon = ref(false);
const dueDate = ref('');

watch(
  () => props.project,
  (val) => {
    if (val) {
      progress.value = val.progress ?? 0;
      dueSoon.value = Boolean(val.dueSoon);
      dueDate.value = val.dueDate ?? '';
    }
  },
  { immediate: true }
);

const handleSave = () => {
  if (!props.project) return;
  emit('save', props.project.id, {
    progress: Number(progress.value),
    dueSoon: dueSoon.value,
    dueDate: dueDate.value ? dueDate.value : null
  });
  emit('close');
};

const handleDelete = () => {
  if (!props.project) return;
  emit('delete', props.project.id);
};
</script>

<template>
  <div
    v-if="project"
    @click.self="emit('close')"
    class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm select-none"
  >
    <div class="w-full max-w-md rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-5">
      <!-- Header -->
      <div class="flex items-start justify-between border-b border-white/10 pb-4">
        <div class="flex items-center gap-3">
          <div class="w-11 h-11 rounded-xl bg-indigo-500/15 border border-indigo-500/30 flex items-center justify-center text-2xl">
            {{ project.icon || '📁' }}
          </div>
          <div>
            <div class="flex items-center gap-2">
              <h3 class="text-base font-bold text-white">{{ project.title }}</h3>
              <span v-if="project.isNew" class="px-1.5 py-0.5 bg-indigo-500/20 text-indigo-300 text-[9px] font-bold uppercase rounded border border-indigo-500/20">New</span>
            </div>
            <p class="text-xs text-indigo-400 font-medium">{{ project.category }}</p>
          </div>
        </div>
        <button @click="emit('close')" class="text-slate-400 hover:text-white transition-colors cursor-pointer">
          <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12" />
          </svg>
        </button>
      </div>

      <!-- Descriere -->
      <div class="flex flex-col gap-1.5">
        <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Descriere</span>
        <p class="text-xs text-slate-300 leading-relaxed bg-white/5 border border-white/5 rounded-xl p-3">
          {{ project.description || 'Proiect activ în spațiul de lucru PRO.' }}
        </p>
      </div>

      <!-- Control Progres -->
      <div class="flex flex-col gap-2">
        <div class="flex items-center justify-between">
          <label class="text-xs font-semibold text-slate-300">Progres curent</label>
          <span class="text-xs font-bold" :class="progress === 100 ? 'text-emerald-400' : 'text-indigo-400'">
            {{ progress }}%
          </span>
        </div>
        <input
          v-model.number="progress"
          type="range"
          min="0"
          max="100"
          step="5"
          class="w-full accent-indigo-500 cursor-pointer"
        />
      </div>

      <!-- Termen limită (Due Date) -->
      <div class="flex flex-col gap-1.5">
        <label class="text-xs font-semibold text-slate-300">Termen limită (Due Date)</label>
        <input
          v-model="dueDate"
          type="date"
          class="w-full px-3 py-2 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 transition-all"
        />
      </div>

      <!-- Marcaj Due Soon -->
      <label class="flex items-center justify-between p-3 rounded-xl bg-white/5 border border-white/10 cursor-pointer">
        <span class="text-xs font-medium text-slate-300">Marchează ca „Due Soon” (termen apropiat)</span>
        <input
          v-model="dueSoon"
          type="checkbox"
          class="w-4 h-4 accent-amber-500 rounded cursor-pointer"
        />
      </label>

      <!-- Acțiuni -->
      <div class="flex items-center justify-between pt-3 border-t border-white/10">
        <button
          type="button"
          @click="handleDelete"
          class="px-3 py-2 rounded-xl text-xs font-semibold text-rose-400 hover:text-rose-300 hover:bg-rose-500/10 transition-all cursor-pointer"
        >
          Șterge proiectul
        </button>

        <div class="flex items-center gap-2">
          <button
            type="button"
            @click="emit('close')"
            class="px-4 py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 transition-all cursor-pointer"
          >
            Închide
          </button>
          <button
            type="button"
            @click="handleSave"
            class="px-4 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 shadow-[0_0_12px_rgba(79,70,229,0.4)] transition-all cursor-pointer"
          >
            Salvează
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
