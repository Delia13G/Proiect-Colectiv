<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { X, Loader2, Trash2 } from 'lucide-vue-next';
import type { Project } from '../../stores/useProStore';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
const CONFIRM_DELETE_MS = 4000;

const props = withDefaults(
  defineProps<{
    project: Project | null;
    isSubmitting?: boolean;
  }>(),
  {
    isSubmitting: false,
  }
);

const emit = defineEmits<{
  close: [];
  save: [
    projectId: number,
    updates: { progress: number; dueSoon: boolean; dueDate: string | null },
  ];
  delete: [projectId: number];
}>();

const generatedId = useId();
const modalTitleId = `project-details-title-${generatedId}`;
const progressInputId = `project-details-progress-${generatedId}`;
const dueDateInputId = `project-details-due-${generatedId}`;
const dueSoonCheckId = `project-details-due-soon-${generatedId}`;

const progress = ref(0);
const dueSoon = ref(false);
const dueDate = ref('');
const confirmDelete = ref(false);

const dialogRef = ref<HTMLElement | null>(null);
const closeBtnRef = ref<HTMLButtonElement | null>(null);

let confirmTimer: ReturnType<typeof setTimeout> | null = null;
let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const clampProgress = (value: number): number => {
  if (!Number.isFinite(value)) return 0;
  return Math.min(100, Math.max(0, Math.round(value)));
};

const clearConfirmDelete = () => {
  confirmDelete.value = false;
  if (confirmTimer !== null) {
    clearTimeout(confirmTimer);
    confirmTimer = null;
  }
};

const isDirty = computed(() => {
  const p = props.project;
  if (!p) return false;
  return (
    clampProgress(progress.value) !== clampProgress(p.progress ?? 0) ||
    dueSoon.value !== Boolean(p.dueSoon) ||
    (dueDate.value || '') !== (p.dueDate ?? '')
  );
});

const requestClose = () => {
  if (props.isSubmitting) return;
  clearConfirmDelete();
  emit('close');
};

const handleKeyDown = (event: KeyboardEvent) => {
  if (
    !props.project ||
    event.defaultPrevented ||
    event.isComposing ||
    event.key === 'Process'
  ) {
    return;
  }

  if (event.key === 'Escape') {
    if (event.repeat) return;
    event.preventDefault();
    event.stopPropagation();
    if (confirmDelete.value) {
      clearConfirmDelete();
    } else {
      requestClose();
    }
    return;
  }

  if (event.key === 'Tab' && dialogRef.value) {
    const focusables = Array.from(
      dialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !dialogRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !dialogRef.value.contains(active)) {
      event.preventDefault();
      first?.focus();
    }
  }
};

const detachListeners = () => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', handleKeyDown);
  }
};

watch(
  () => props.project,
  (val, prevVal) => {
    clearConfirmDelete();

    if (val) {
      progress.value = clampProgress(val.progress ?? 0);
      dueSoon.value = Boolean(val.dueSoon);
      dueDate.value = val.dueDate ?? '';

      if (!prevVal) {
        if (typeof document !== 'undefined') {
          previouslyFocusedEl =
            document.activeElement instanceof HTMLElement ? document.activeElement : null;
          document.addEventListener('keydown', handleKeyDown);
        }
        if (!hasScrollLock) {
          acquireScrollLock();
          hasScrollLock = true;
        }
        nextTick(() => {
          if (!isUnmounted) closeBtnRef.value?.focus();
        });
      }
    } else if (prevVal) {
      detachListeners();
      if (hasScrollLock) {
        releaseScrollLock();
        hasScrollLock = false;
      }
      const toRestore = previouslyFocusedEl;
      previouslyFocusedEl = null;
      if (toRestore && typeof document !== 'undefined') {
        nextTick(() => {
          if (!isUnmounted && document.contains(toRestore)) {
            toRestore.focus();
          }
        });
      }
    }
  },
  { immediate: true }
);

const handleSave = () => {
  if (!props.project || props.isSubmitting || !isDirty.value) return;
  clearConfirmDelete();
  emit('save', props.project.id, {
    progress: clampProgress(Number(progress.value)),
    dueSoon: dueSoon.value,
    dueDate: dueDate.value ? dueDate.value : null,
  });
};

const handleDelete = () => {
  if (!props.project || props.isSubmitting) return;
  if (!confirmDelete.value) {
    confirmDelete.value = true;
    confirmTimer = setTimeout(() => {
      confirmDelete.value = false;
      confirmTimer = null;
    }, CONFIRM_DELETE_MS);
    return;
  }
  const targetId = props.project.id;
  clearConfirmDelete();
  emit('delete', targetId);
};

onUnmounted(() => {
  isUnmounted = true;
  clearConfirmDelete();
  detachListeners();
  if (hasScrollLock) {
    releaseScrollLock();
    hasScrollLock = false;
  }
  previouslyFocusedEl = null;
});
</script>

<template>
  <Teleport to="body">
    <Transition name="modal">
      <div
        v-if="project"
        class="fixed inset-0 z-[120] flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm"
        @click.self="requestClose"
      >
        <div
          ref="dialogRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="modalTitleId"
          class="modal-card w-full max-w-md rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-5"
        >
          <div class="flex items-start justify-between gap-3 border-b border-white/10 pb-4">
            <div class="flex items-center gap-3 min-w-0">
              <div
                aria-hidden="true"
                class="w-11 h-11 rounded-xl bg-indigo-500/15 border border-indigo-500/30 flex items-center justify-center text-2xl shrink-0"
              >
                {{ project.icon || '📁' }}
              </div>
              <div class="min-w-0">
                <div class="flex items-center gap-2">
                  <h2 :id="modalTitleId" class="text-base font-bold text-white truncate">
                    {{ project.title }}
                  </h2>
                  <span
                    v-if="project.isNew"
                    class="px-1.5 py-0.5 bg-indigo-500/20 text-indigo-300 text-[9px] font-bold uppercase rounded border border-indigo-500/20 shrink-0"
                  >
                    New
                  </span>
                </div>
                <p class="text-xs text-indigo-400 font-medium truncate">{{ project.category }}</p>
              </div>
            </div>

            <button
              ref="closeBtnRef"
              type="button"
              :disabled="isSubmitting"
              aria-label="Close project details modal"
              @click="requestClose"
              class="p-1 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
            >
              <X :size="18" aria-hidden="true" />
            </button>
          </div>

          <div class="flex flex-col gap-1.5">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Description
            </span>
            <p class="text-xs text-slate-300 leading-relaxed bg-white/5 border border-white/5 rounded-xl p-3">
              {{ project.description || 'Active project in your PRO workspace.' }}
            </p>
          </div>

          <div class="flex flex-col gap-2">
            <div class="flex items-center justify-between">
              <label :for="progressInputId" class="text-xs font-semibold text-slate-300">
                Current Progress
              </label>
              <span
                class="text-xs font-bold tabular-nums"
                :class="progress === 100 ? 'text-emerald-400' : 'text-indigo-400'"
              >
                {{ progress }}%
              </span>
            </div>
            <input
              :id="progressInputId"
              v-model.number="progress"
              :disabled="isSubmitting"
              type="range"
              min="0"
              max="100"
              step="5"
              class="w-full accent-indigo-500 cursor-pointer disabled:opacity-50"
            />
          </div>

          <div class="flex flex-col gap-1.5">
            <label :for="dueDateInputId" class="text-xs font-semibold text-slate-300">
              Due Date
            </label>
            <input
              :id="dueDateInputId"
              v-model="dueDate"
              :disabled="isSubmitting"
              type="date"
              class="w-full px-3 py-2 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 transition-colors disabled:opacity-50"
            />
          </div>

          <label
            :for="dueSoonCheckId"
            class="flex items-center justify-between gap-3 p-3 rounded-xl bg-white/5 border border-white/10 cursor-pointer"
          >
            <span class="text-xs font-medium text-slate-300">
              Mark as “Due Soon” (approaching deadline)
            </span>
            <input
              :id="dueSoonCheckId"
              v-model="dueSoon"
              :disabled="isSubmitting"
              type="checkbox"
              class="w-4 h-4 accent-amber-500 rounded cursor-pointer shrink-0 disabled:opacity-50"
            />
          </label>

          <div class="flex items-center justify-between gap-2 pt-3 border-t border-white/10">
            <button
              type="button"
              :disabled="isSubmitting"
              @click="handleDelete"
              class="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
              :class="
                confirmDelete
                  ? 'bg-rose-500/20 text-rose-200 border border-rose-500/40'
                  : 'text-rose-400 hover:text-rose-300 hover:bg-rose-500/10'
              "
            >
              <Trash2 :size="13" aria-hidden="true" />
              <span>{{ confirmDelete ? 'Click again to delete' : 'Delete project' }}</span>
            </button>

            <div class="flex items-center gap-2">
              <button
                type="button"
                :disabled="isSubmitting"
                @click="requestClose"
                class="px-4 py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
              >
                Close
              </button>
              <button
                type="button"
                :disabled="isSubmitting || !isDirty"
                @click="handleSave"
                class="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 shadow-[0_0_12px_rgba(79,70,229,0.4)] transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed"
              >
                <Loader2
                  v-if="isSubmitting"
                  :size="13"
                  class="motion-safe:animate-spin"
                  aria-hidden="true"
                />
                <span>{{ isSubmitting ? 'Saving...' : 'Save' }}</span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.18s ease;
}
.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}
.modal-enter-active .modal-card,
.modal-leave-active .modal-card {
  transition: transform 0.22s cubic-bezier(0.25, 1, 0.5, 1);
}
.modal-enter-from .modal-card,
.modal-leave-to .modal-card {
  transform: scale(0.96) translateY(8px);
}

@media (prefers-reduced-motion: reduce) {
  .modal-enter-active,
  .modal-leave-active,
  .modal-enter-active .modal-card,
  .modal-leave-active .modal-card {
    transition: none;
  }
  .modal-enter-from .modal-card,
  .modal-leave-to .modal-card {
    transform: none;
  }
}
</style>