<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { X, Loader2 } from 'lucide-vue-next';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const DEFAULT_CATEGORY = 'Team Recruitment';

const props = withDefaults(
  defineProps<{
    isOpen: boolean;
    isSubmitting?: boolean;
  }>(),
  {
    isSubmitting: false,
  }
);

const emit = defineEmits<{
  close: [];
  create: [
    project: {
      title: string;
      category: string;
      description: string;
      dueDate: string | null;
    },
  ];
}>();

const generatedId = useId();
const modalTitleId = `create-project-title-${generatedId}`;
const modalDescId = `create-project-desc-${generatedId}`;
const titleInputId = `create-project-name-${generatedId}`;
const categorySelectId = `create-project-category-${generatedId}`;
const dueDateInputId = `create-project-due-${generatedId}`;
const descTextareaId = `create-project-body-${generatedId}`;

const title = ref('');
const category = ref(DEFAULT_CATEGORY);
const description = ref('');
const dueDate = ref('');

const dialogRef = ref<HTMLElement | null>(null);
const titleInputRef = ref<HTMLInputElement | null>(null);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const canSubmit = computed(
  () =>
    !props.isSubmitting &&
    title.value.trim().length > 0 &&
    description.value.trim().length > 0
);

const resetForm = () => {
  title.value = '';
  category.value = DEFAULT_CATEGORY;
  description.value = '';
  dueDate.value = '';
};

const requestClose = () => {
  if (props.isSubmitting) return;
  emit('close');
};

const handleKeyDown = (event: KeyboardEvent) => {
  if (
    !props.isOpen ||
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
    requestClose();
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
  () => props.isOpen,
  (open) => {
    if (open) {
      resetForm();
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
        if (!isUnmounted) titleInputRef.value?.focus();
      });
    } else {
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

const handleSubmit = () => {
  if (!canSubmit.value) return;
  emit('create', {
    title: title.value.trim(),
    category: category.value,
    description: description.value.trim(),
    dueDate: dueDate.value ? dueDate.value : null,
  });
};

onUnmounted(() => {
  isUnmounted = true;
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
        v-if="isOpen"
        class="fixed inset-0 z-[120] flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm"
        @click.self="requestClose"
      >
        <div
          ref="dialogRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="modalTitleId"
          :aria-describedby="modalDescId"
          class="modal-card w-full max-w-lg rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-5"
        >
          <div class="flex items-start justify-between gap-4 border-b border-white/10 pb-4">
            <div>
              <h2 :id="modalTitleId" class="text-sm font-bold text-white">
                Publish a New Project
              </h2>
              <p :id="modalDescId" class="text-[11px] text-slate-400 mt-0.5">
                Find teammates for coursework, hackathons, or semester projects.
              </p>
            </div>
            <button
              type="button"
              :disabled="isSubmitting"
              aria-label="Close create project modal"
              @click="requestClose"
              class="p-1 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <X :size="18" aria-hidden="true" />
            </button>
          </div>

          <form @submit.prevent="handleSubmit" class="flex flex-col gap-4">
            <div class="flex flex-col gap-1.5">
              <label :for="titleInputId" class="text-xs font-semibold text-slate-300">
                Project Title
              </label>
              <input
                :id="titleInputId"
                ref="titleInputRef"
                v-model="title"
                required
                maxlength="80"
                :disabled="isSubmitting"
                type="text"
                placeholder="e.g. Genetic Algorithms Team — Assignment 2"
                class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 transition-colors disabled:opacity-60"
              />
            </div>

            <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div class="flex flex-col gap-1.5">
                <label :for="categorySelectId" class="text-xs font-semibold text-slate-300">
                  Collaboration Type
                </label>
                <select
                  :id="categorySelectId"
                  v-model="category"
                  :disabled="isSubmitting"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 cursor-pointer transition-colors disabled:opacity-60"
                >
                  <option value="Team Recruitment" class="bg-slate-900 text-white">
                    Team Recruitment (Coursework)
                  </option>
                  <option value="Thesis & Research" class="bg-slate-900 text-white">
                    Thesis / Research Collaboration
                  </option>
                  <option value="Hackathon Team" class="bg-slate-900 text-white">
                    Hackathon Team
                  </option>
                  <option value="Web App" class="bg-slate-900 text-white">
                    Web App / Software
                  </option>
                </select>
              </div>

              <div class="flex flex-col gap-1.5">
                <label :for="dueDateInputId" class="text-xs font-semibold text-slate-300">
                  Deadline (optional)
                </label>
                <input
                  :id="dueDateInputId"
                  v-model="dueDate"
                  :disabled="isSubmitting"
                  type="date"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 transition-colors disabled:opacity-60"
                />
              </div>
            </div>

            <div class="flex flex-col gap-1.5">
              <label :for="descTextareaId" class="text-xs font-semibold text-slate-300">
                Description &amp; Roles Needed
              </label>
              <textarea
                :id="descTextareaId"
                v-model="description"
                rows="3"
                maxlength="400"
                required
                :disabled="isSubmitting"
                placeholder="Describe your tech stack and what kind of teammates you're looking for..."
                class="w-full p-3 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 resize-none transition-colors disabled:opacity-60"
              />
            </div>

            <div class="flex items-center justify-end gap-3 pt-3 border-t border-white/10">
              <button
                type="button"
                :disabled="isSubmitting"
                @click="requestClose"
                class="px-4 py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
              >
                Cancel
              </button>
              <button
                type="submit"
                :disabled="!canSubmit"
                class="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 shadow-[0_0_12px_rgba(79,70,229,0.4)] transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-50 disabled:cursor-not-allowed"
              >
                <Loader2
                  v-if="isSubmitting"
                  :size="14"
                  class="motion-safe:animate-spin"
                  aria-hidden="true"
                />
                <span>{{ isSubmitting ? 'Publishing...' : 'Publish Project' }}</span>
              </button>
            </div>
          </form>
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