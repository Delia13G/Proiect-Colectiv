<script setup lang="ts">
import { ref, watch, nextTick, onUnmounted, useId } from 'vue';
import { storeToRefs } from 'pinia';
import { X, Plus, FolderKanban } from 'lucide-vue-next';
import { useProStore } from '../stores/useProStore';
import CreateProjectModal from '../components/pro/CreateProjectModal.vue';
import ProjectDetailsModal from '../components/pro/ProjectDetailsModal.vue';
import { acquireScrollLock, releaseScrollLock } from '../utils/dom';
import type { ChatLens } from '../types/chat';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

defineProps<{
  activeLens?: ChatLens;
}>();

const proStore = useProStore();
const {
  projects,
  isCreateProjectModalOpen,
  isAllProjectsModalOpen,
  selectedProject,
  isMutatingProject,
} = storeToRefs(proStore);

const generatedId = useId();
const allProjectsTitleId = `pro-all-projects-title-${generatedId}`;
const allProjectsDescId = `pro-all-projects-desc-${generatedId}`;

const allProjectsDialogRef = ref<HTMLElement | null>(null);
const allProjectsCloseBtnRef = ref<HTMLButtonElement | null>(null);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const clampProgress = (value?: number): number => {
  if (typeof value !== 'number' || !Number.isFinite(value)) return 0;
  return Math.min(100, Math.max(0, Math.round(value)));
};

const handleCreateProject = async (payload: {
  title: string;
  category: string;
  description: string;
  dueDate: string | null;
}) => {
  const ok = await proStore.addProject(payload);
  if (ok) {
    proStore.closeCreateModal();
  }
};

const handleUpdateProject = async (
  projectId: number,
  updates: { progress: number; dueSoon: boolean; dueDate: string | null }
) => {
  const ok = await proStore.updateProject(projectId, updates);
  if (ok) {
    proStore.closeProjectModal();
  }
};

const handleDeleteProject = async (projectId: number) => {
  await proStore.deleteProject(projectId);
};

const handleOpenNewFromAll = () => {
  proStore.closeAllProjectsModal();
  proStore.openCreateModal();
};

const handleOpenDetailsFromAll = (projectId: number) => {
  proStore.closeAllProjectsModal();
  proStore.openProjectModal(projectId);
};

const handleAllProjectsKeyDown = (event: KeyboardEvent) => {
  if (
    !isAllProjectsModalOpen.value ||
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
    proStore.closeAllProjectsModal();
    return;
  }

  if (event.key === 'Tab' && allProjectsDialogRef.value) {
    const focusables = Array.from(
      allProjectsDialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !allProjectsDialogRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !allProjectsDialogRef.value.contains(active)) {
      event.preventDefault();
      first?.focus();
    }
  }
};

const detachAllProjectsListeners = () => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', handleAllProjectsKeyDown);
  }
};

watch(isAllProjectsModalOpen, (open) => {
  if (open) {
    if (typeof document !== 'undefined') {
      previouslyFocusedEl =
        document.activeElement instanceof HTMLElement ? document.activeElement : null;
      document.addEventListener('keydown', handleAllProjectsKeyDown);
    }
    if (!hasScrollLock) {
      acquireScrollLock();
      hasScrollLock = true;
    }
    nextTick(() => {
      if (!isUnmounted) allProjectsCloseBtnRef.value?.focus();
    });
  } else {
    detachAllProjectsListeners();
    if (hasScrollLock) {
      releaseScrollLock();
      hasScrollLock = false;
    }
    const toRestore = previouslyFocusedEl;
    previouslyFocusedEl = null;
    if (
      toRestore &&
      !isCreateProjectModalOpen.value &&
      !selectedProject.value &&
      typeof document !== 'undefined'
    ) {
      nextTick(() => {
        if (!isUnmounted && document.contains(toRestore)) {
          toRestore.focus();
        }
      });
    }
  }
});

onUnmounted(() => {
  isUnmounted = true;
  detachAllProjectsListeners();
  if (hasScrollLock) {
    releaseScrollLock();
    hasScrollLock = false;
  }
  previouslyFocusedEl = null;
});
</script>

<template>
  <div class="h-full min-h-0 w-full flex flex-col relative bg-slate-950 overflow-hidden">
    <router-view v-slot="{ Component }">
      <transition name="page-fade" mode="out-in">
        <component :is="Component" />
      </transition>
    </router-view>

    <CreateProjectModal
      :is-open="isCreateProjectModalOpen"
      :is-submitting="isMutatingProject"
      @close="proStore.closeCreateModal()"
      @create="handleCreateProject"
    />

    <ProjectDetailsModal
      :project="selectedProject"
      :is-submitting="isMutatingProject"
      @close="proStore.closeProjectModal()"
      @save="handleUpdateProject"
      @delete="handleDeleteProject"
    />

    <Teleport to="body">
      <Transition name="modal">
        <div
          v-if="isAllProjectsModalOpen"
          class="fixed inset-0 z-[120] flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm"
          @click.self="proStore.closeAllProjectsModal()"
        >
          <div
            ref="allProjectsDialogRef"
            role="dialog"
            aria-modal="true"
            :aria-labelledby="allProjectsTitleId"
            :aria-describedby="allProjectsDescId"
            class="w-full max-w-2xl rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-5 max-h-[80vh]"
          >
            <div class="flex items-start justify-between gap-4 border-b border-white/10 pb-4">
              <div>
                <h2 :id="allProjectsTitleId" class="text-base font-bold text-white">
                  All Projects ({{ projects.length }})
                </h2>
                <p :id="allProjectsDescId" class="text-xs text-slate-400 mt-0.5">
                  Select a project to update its progress, or publish a new one.
                </p>
              </div>
              <div class="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  @click="handleOpenNewFromAll"
                  class="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
                >
                  <Plus :size="14" aria-hidden="true" />
                  <span>New Project</span>
                </button>
                <button
                  ref="allProjectsCloseBtnRef"
                  type="button"
                  aria-label="Close all projects modal"
                  @click="proStore.closeAllProjectsModal()"
                  class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
                >
                  <X :size="18" aria-hidden="true" />
                </button>
              </div>
            </div>

            <div
              v-if="projects.length > 0"
              class="grid grid-cols-1 sm:grid-cols-2 gap-3 overflow-y-auto pr-1 scrollbar-hide"
            >
              <button
                v-for="project in projects"
                :key="project.id"
                type="button"
                @click="handleOpenDetailsFromAll(project.id)"
                class="p-4 rounded-xl bg-white/5 hover:bg-white/10 border border-white/10 hover:border-indigo-500/40 transition-colors motion-reduce:transition-none cursor-pointer flex flex-col gap-2 text-left outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
              >
                <div class="flex items-center justify-between gap-2 w-full">
                  <div class="flex items-center gap-2 min-w-0">
                    <span class="text-xl shrink-0" aria-hidden="true">{{ project.icon || '📁' }}</span>
                    <span class="text-sm font-bold text-white truncate">{{ project.title }}</span>
                  </div>
                  <span
                    class="text-xs font-bold tabular-nums shrink-0"
                    :class="
                      clampProgress(project.progress) === 100
                        ? 'text-emerald-400'
                        : 'text-indigo-400'
                    "
                  >
                    {{ clampProgress(project.progress) }}%
                  </span>
                </div>
                <p class="text-[11px] text-slate-400 truncate w-full">{{ project.category }}</p>
                <div
                  role="progressbar"
                  :aria-valuenow="clampProgress(project.progress)"
                  aria-valuemin="0"
                  aria-valuemax="100"
                  :aria-label="`${project.title} progress`"
                  class="w-full bg-slate-800 rounded-full h-1.5 overflow-hidden"
                >
                  <div
                    class="h-1.5 rounded-full transition-[width] duration-300 motion-reduce:transition-none"
                    :class="
                      clampProgress(project.progress) === 100
                        ? 'bg-emerald-500'
                        : 'bg-indigo-500'
                    "
                    :style="{ width: `${clampProgress(project.progress)}%` }"
                  />
                </div>
              </button>
            </div>

            <div
              v-else
              class="py-10 flex flex-col items-center justify-center text-center gap-2 text-slate-400"
            >
              <FolderKanban :size="28" class="text-slate-600" aria-hidden="true" />
              <p class="text-xs font-medium text-slate-300">No active projects yet.</p>
              <p class="text-[11px] text-slate-500">Create your first project to start tracking progress.</p>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.page-fade-enter-active,
.page-fade-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}
.page-fade-enter-from {
  opacity: 0;
  transform: translateX(10px);
}
.page-fade-leave-to {
  opacity: 0;
  transform: translateX(-10px);
}

.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.18s ease;
}
.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}

@media (prefers-reduced-motion: reduce) {
  .page-fade-enter-active,
  .page-fade-leave-active,
  .modal-enter-active,
  .modal-leave-active {
    transition: none;
  }
  .page-fade-enter-from,
  .page-fade-leave-to {
    transform: none;
  }
}
</style>