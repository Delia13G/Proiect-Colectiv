<!-- frontend/src/views/ProView.vue -->
<script setup lang="ts">
import { useRoute } from 'vue-router';
import { storeToRefs } from 'pinia';
import { useProStore } from '../stores/useProStore';
import CreateProjectModal from '../components/pro/CreateProjectModal.vue';
import ProjectDetailsModal from '../components/pro/ProjectDetailsModal.vue';

const route = useRoute();
const proStore = useProStore();
const {
  projects,
  isCreateProjectModalOpen,
  isAllProjectsModalOpen,
  selectedProject
} = storeToRefs(proStore);

const handleCreateProject = async (payload: {
  title: string;
  category: string;
  description: string;
  dueDate: string | null;
}) => {
  await proStore.addProject(payload);
  proStore.closeCreateModal();
};
</script>

<template>
  <div
    class="h-full w-full flex flex-col relative bg-slate-950"
    :class="route.meta.compactSidebar ? 'overflow-hidden' : 'overflow-y-auto'"
  >
    <router-view v-slot="{ Component }">
      <transition name="page-fade" mode="out-in">
        <component :is="Component" />
      </transition>
    </router-view>

    <!-- Modal Creare Proiect (+ New) -->
    <CreateProjectModal
      :isOpen="isCreateProjectModalOpen"
      @close="proStore.closeCreateModal()"
      @create="handleCreateProject"
    />

    <!-- Modal Detalii & Editare Proiect (Click card / •••) -->
    <ProjectDetailsModal
      :project="selectedProject"
      @close="proStore.closeProjectModal()"
      @save="proStore.updateProject"
      @delete="proStore.deleteProject"
    />

    <!-- Modal Toate Proiectele (View All >) -->
    <div
      v-if="isAllProjectsModalOpen"
      @click.self="proStore.closeAllProjectsModal()"
      class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm select-none"
    >
      <div class="w-full max-w-2xl rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-5 max-h-[80vh]">
        <div class="flex items-center justify-between border-b border-white/10 pb-4">
          <div>
            <h3 class="text-base font-bold text-white">Toate Proiectele ({{ projects.length }})</h3>
            <p class="text-xs text-slate-400">Selectează un proiect pentru a-i actualiza progresul sau adaugă unul nou.</p>
          </div>
          <div class="flex items-center gap-3">
            <button
              type="button"
              @click="proStore.closeAllProjectsModal(); proStore.openCreateModal()"
              class="px-3.5 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-all cursor-pointer"
            >
              + Proiect Nou
            </button>
            <button @click="proStore.closeAllProjectsModal()" class="text-slate-400 hover:text-white transition-colors cursor-pointer">
              ✕
            </button>
          </div>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-3 overflow-y-auto pr-1">
          <div
            v-for="project in projects"
            :key="project.id"
            @click="proStore.closeAllProjectsModal(); proStore.openProjectModal(project.id)"
            class="p-4 rounded-xl bg-white/5 hover:bg-white/10 border border-white/10 hover:border-indigo-500/40 transition-all cursor-pointer flex flex-col gap-2"
          >
            <div class="flex items-center justify-between">
              <div class="flex items-center gap-2">
                <span class="text-xl">{{ project.icon || '📁' }}</span>
                <h4 class="text-sm font-bold text-white">{{ project.title }}</h4>
              </div>
              <span class="text-xs font-bold text-indigo-400">{{ project.progress || 0 }}%</span>
            </div>
            <p class="text-[11px] text-slate-400">{{ project.category }}</p>
            <div class="w-full bg-slate-800 rounded-full h-1.5 overflow-hidden">
              <div class="bg-indigo-500 h-1.5 rounded-full" :style="{ width: `${project.progress || 0}%` }"></div>
            </div>
          </div>
        </div>
      </div>
    </div>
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
</style>