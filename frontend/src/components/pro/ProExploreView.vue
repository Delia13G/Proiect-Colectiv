<!-- frontend/src/components/pro/ProExploreView.vue -->
<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { storeToRefs } from 'pinia';
import { useProStore, type Talent } from '../../stores/useProStore';
import { Briefcase, Code, ChevronRight, SlidersHorizontal, Plus, UserCheck, X } from 'lucide-vue-next';
import ConnectModal from './ConnectModal.vue';
import FilterSidebar from './FilterSidebar.vue';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';

const proStore = useProStore();
const {
  projects,
  filteredTalents,
  opportunities,
  incomingConnections,
  isLoading,
  isTalentsLoading,
  isOpportunitiesLoading,
  proToastMessage,
  filters
} = storeToRefs(proStore);

const activeTab = ref<'talents' | 'jobs'>('talents');
const isModalOpen = ref(false);
const isFilterDrawerOpen = ref(false);
const isOpportunityModalOpen = ref(false);
const selectedTalent = ref<Talent | null>(null);
const isSubmitting = ref(false);
const toastMessage = ref('');

// Create opportunity modal state
const oppTitle = ref('');
const oppCategory = ref('Anunț de colaborare');
const oppDescription = ref('');
const oppTagsInput = ref('');

const activeFiltersCount = computed(() => {
  let count = 0;
  if (filters.value.searchQuery.trim() !== '') count++;
  if (filters.value.selectedDomain !== '') count++;
  if (filters.value.selectedSkills.length > 0) count += filters.value.selectedSkills.length;
  if (filters.value.maxAge < 30) count++;
  if (filters.value.maxDistance < 50) count++;
  if (filters.value.availableForInternship) count++;
  if (filters.value.onlyVerifiedStudents) count++;
  return count;
});

onMounted(() => {
  proStore.fetchProData();
  proStore.fetchTalents();
});

function openModal(talent: Talent) {
  if (talent.connected) return;
  selectedTalent.value = talent;
  isModalOpen.value = true;
}

async function submitConnection(pitchMessage: string) {
  if (!selectedTalent.value) return;
  isSubmitting.value = true;

  const result = await proStore.sendConnection({
    targetProfileId: selectedTalent.value.id,
    targetName: selectedTalent.value.name,
    pitchMessage
  });

  isSubmitting.value = false;
  isModalOpen.value = false;

  toastMessage.value = result.message;
  setTimeout(() => {
    toastMessage.value = '';
  }, 4000);
}

async function applyToJob(jobId: number) {
  await proStore.applyToOpportunity(jobId);
}

async function handleCreateOpportunity() {
  if (!oppTitle.value.trim() || !oppDescription.value.trim()) return;
  const tags = oppTagsInput.value
    .split(',')
    .map((t) => t.trim())
    .filter((t) => t.length > 0);

  await proStore.createOpportunity({
    title: oppTitle.value.trim(),
    category: oppCategory.value,
    description: oppDescription.value.trim(),
    tags
  });

  oppTitle.value = '';
  oppDescription.value = '';
  oppTagsInput.value = '';
  isOpportunityModalOpen.value = false;
}
</script>

<template>
  <div class="flex-1 h-full overflow-y-auto bg-slate-950 p-6 md:p-8 scrollbar-hide scroll-smooth flex flex-col gap-6">
    <!-- HEADER GENERAL + BUTON FILTERS COLAPSABIL -->
    <header class="flex items-start justify-between gap-4">
      <div>
        <h1 class="text-3xl font-extrabold text-white tracking-tight flex items-center gap-3 mb-2">
          <Briefcase class="text-indigo-500" :size="32" />
          Professional Workspace
        </h1>
        <p class="text-slate-400 text-sm max-w-xl">
          Discover active projects, find verified student talents, and manage your team collaborations.
        </p>
      </div>

      <button
        type="button"
        @click="isFilterDrawerOpen = true"
        class="shrink-0 flex items-center gap-2 px-4 py-2.5 rounded-2xl bg-slate-900/90 border border-white/10 text-xs font-bold text-slate-200 hover:text-white hover:bg-indigo-950/60 hover:border-indigo-500 hover:shadow-[0_0_16px_rgba(99,102,241,0.4)] transition-all duration-200 cursor-pointer outline-none"
        :class="
          activeFiltersCount > 0
            ? 'border-indigo-500/60 bg-indigo-950/40 text-white shadow-[0_0_12px_rgba(99,102,241,0.25)]'
            : ''
        "
      >
        <SlidersHorizontal :size="15" class="text-indigo-400" />
        <span>Filters</span>
        <span
          v-if="activeFiltersCount > 0"
          class="ml-0.5 px-1.5 py-0.5 rounded-full text-[10px] font-bold bg-indigo-600 text-white leading-none"
        >
          {{ activeFiltersCount }}
        </span>
      </button>
    </header>

    <!-- SOLICITĂRI DE CONECTARE PRIMITE (INCOMING PITCHES) -->
    <section v-if="incomingConnections.length > 0" class="flex flex-col gap-3">
      <h2 class="text-sm font-bold text-indigo-300 flex items-center gap-2">
        <UserCheck :size="17" class="text-indigo-400" />
        Solicitări de colaborare primite ({{ incomingConnections.length }})
      </h2>
      <div class="grid grid-cols-1 md:grid-cols-2 gap-3">
        <div
          v-for="conn in incomingConnections"
          :key="conn.id"
          class="p-4 rounded-2xl bg-indigo-950/25 border border-indigo-500/30 flex flex-col justify-between gap-3"
        >
          <div class="flex items-center gap-3">
            <img
              v-if="conn.requesterAvatar"
              :src="conn.requesterAvatar"
              :alt="conn.requesterName"
              class="w-10 h-10 rounded-xl object-cover border border-white/10"
            />
            <div
              v-else
              class="w-10 h-10 rounded-xl border flex items-center justify-center text-xs font-bold"
              :class="[getAvatarTone(conn.requesterName).surface, getAvatarTone(conn.requesterName).border]"
            >
              {{ getAvatarInitials(conn.requesterName) }}
            </div>
            <div>
              <h4 class="text-sm font-bold text-white">{{ conn.requesterName }}</h4>
              <span class="text-xs text-indigo-300">{{ conn.requesterRole || 'Student' }}</span>
            </div>
          </div>

          <p class="text-xs text-slate-300 bg-slate-900/70 rounded-xl p-3 border border-white/5">
            „{{ conn.pitchMessage }}”
          </p>

          <div class="flex items-center justify-end gap-2">
            <button
              type="button"
              @click="proStore.declineIncomingConnection(conn.id)"
              class="px-3.5 py-1.5 rounded-xl text-xs font-semibold text-slate-300 hover:text-white bg-white/5 hover:bg-white/10 transition-all cursor-pointer"
            >
              Refuză
            </button>
            <button
              type="button"
              @click="proStore.acceptIncomingConnection(conn.id)"
              class="px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-all cursor-pointer"
            >
              Acceptă & Deschide Chat
            </button>
          </div>
        </div>
      </div>
    </section>

    <!-- SECȚIUNEA 1: ACTIVE PROJECTS -->
    <section>
      <div class="flex items-center justify-between mb-4">
        <h2 class="text-lg font-bold text-white flex items-center gap-2">
          <Code class="text-indigo-400" :size="20" /> Your Projects
        </h2>
        <button
          type="button"
          @click="proStore.openAllProjectsModal()"
          class="text-xs font-bold text-indigo-400 hover:text-indigo-300 transition-colors flex items-center gap-1 outline-none cursor-pointer"
        >
          View All ({{ projects.length }}) <ChevronRight :size="14" />
        </button>
      </div>

      <div v-if="isLoading" class="text-slate-500 text-sm">Loading projects...</div>

      <div v-else-if="projects.length > 0" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        <div
          v-for="project in projects.slice(0, 3)"
          :key="project.id"
          @click="proStore.openProjectModal(project.id)"
          class="bg-slate-900 border border-slate-800 p-5 rounded-2xl hover:border-indigo-500/50 transition-all group cursor-pointer"
        >
          <div class="flex justify-between items-start mb-4">
            <span class="text-2xl">{{ project.icon || '📁' }}</span>
            <div class="flex items-center gap-1.5">
              <span
                v-if="project.isNew"
                class="px-2 py-1 bg-indigo-500/20 text-indigo-400 text-[9px] font-bold uppercase rounded-md border border-indigo-500/20"
              >
                New
              </span>
              <span
                v-if="project.dueSoon"
                class="px-2 py-1 bg-amber-500/20 text-amber-400 text-[9px] font-bold uppercase rounded-md border border-amber-500/20"
              >
                Due Soon
              </span>
            </div>
          </div>
          <h3 class="font-bold text-white mb-1 group-hover:text-indigo-400 transition-colors">{{ project.title }}</h3>
          <p class="text-xs text-slate-500 mb-4">{{ project.category }}</p>
          <div class="w-full bg-slate-800 rounded-full h-1.5 mb-1 relative overflow-hidden">
            <div class="bg-indigo-500 h-1.5 rounded-full" :style="{ width: `${project.progress || 0}%` }"></div>
          </div>
          <div class="text-right text-[10px] text-slate-400 font-medium">{{ project.progress || 0 }}% done</div>
        </div>
      </div>

      <div v-else class="p-8 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-2">
        <p class="text-xs text-slate-400">Nu ai niciun proiect activ momentan.</p>
        <button
          type="button"
          @click="proStore.openCreateModal()"
          class="mt-1 px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-all cursor-pointer"
        >
          + Creează primul proiect
        </button>
      </div>
    </section>

    <!-- SECȚIUNEA 2: EXPLORE (Talente & Joburi) -->
    <section class="flex flex-col gap-4 mt-4">
      <transition name="fade">
        <div
          v-if="toastMessage || proToastMessage"
          class="p-3 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-emerald-300 text-xs flex items-center justify-between transition-all"
        >
          <span>{{ toastMessage || proToastMessage }}</span>
          <button
            @click="toastMessage = ''; proStore.proToastMessage = ''"
            class="text-emerald-400 hover:text-emerald-200 text-sm cursor-pointer"
          >
            ✕
          </button>
        </div>
      </transition>

      <!-- Tab Switcher -->
      <div class="flex items-center justify-between border-b border-white/10 pb-3 select-none">
        <div class="flex items-center gap-6">
          <button
            type="button"
            @click="activeTab = 'talents'"
            :class="
              activeTab === 'talents'
                ? 'text-white font-bold border-b-2 border-indigo-500 -mb-3 pb-3'
                : 'text-slate-400 hover:text-slate-200 font-medium'
            "
            class="text-sm transition-all flex items-center gap-2 cursor-pointer"
          >
            <span>Talente / Studenți</span>
            <span class="px-1.5 py-0.5 rounded-full text-[10px] bg-indigo-500/20 text-indigo-300 font-semibold">
              {{ filteredTalents.length }}
            </span>
          </button>
          <button
            type="button"
            @click="activeTab = 'jobs'"
            :class="
              activeTab === 'jobs'
                ? 'text-white font-bold border-b-2 border-indigo-500 -mb-3 pb-3'
                : 'text-slate-400 hover:text-slate-200 font-medium'
            "
            class="text-sm transition-all flex items-center gap-2 cursor-pointer"
          >
            <span>Oportunități / Joburi</span>
            <span class="px-1.5 py-0.5 rounded-full text-[10px] bg-indigo-500/20 text-indigo-300 font-semibold">
              {{ opportunities.length }}
            </span>
          </button>
        </div>

        <button
          v-if="activeTab === 'jobs'"
          type="button"
          @click="isOpportunityModalOpen = true"
          class="flex items-center gap-1 px-3 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-all cursor-pointer"
        >
          <Plus :size="14" /> Publică Oportunitate
        </button>
      </div>

      <!-- Vizualizare 1: Tab-ul Talente / Studenți -->
      <div v-if="activeTab === 'talents'">
        <div v-if="isTalentsLoading" class="text-slate-500 text-sm py-4">Loading talents...</div>

        <div v-else-if="filteredTalents.length > 0" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          <div
            v-for="talent in filteredTalents"
            :key="talent.id"
            class="p-4 rounded-2xl bg-white/5 hover:bg-white/[0.07] border border-white/10 hover:border-indigo-500/40 transition-all flex flex-col justify-between gap-4 relative group"
          >
            <span class="absolute top-4 right-4 px-2 py-0.5 rounded text-[10px] font-bold bg-indigo-500/20 text-indigo-300 border border-indigo-500/30">
              PRO
            </span>

            <div class="flex items-start gap-3">
              <img
                v-if="talent.avatar"
                :src="talent.avatar"
                :alt="talent.name"
                class="w-14 h-14 rounded-2xl object-cover border border-white/10"
              />
              <div
                v-else
                class="w-14 h-14 rounded-2xl border flex items-center justify-center text-base font-bold shrink-0"
                :class="[getAvatarTone(talent.name).surface, getAvatarTone(talent.name).border]"
              >
                {{ getAvatarInitials(talent.name) }}
              </div>
              <div class="flex flex-col">
                <div class="flex items-center gap-1.5">
                  <h4 class="text-sm font-bold text-white">
                    {{ talent.age ? `${talent.name}, ${talent.age}` : talent.name }}
                  </h4>
                  <span
                    v-if="talent.verified"
                    class="flex items-center gap-1 text-[10px] text-sky-400 bg-sky-500/10 border border-sky-500/20 px-1.5 py-0.5 rounded-md font-medium"
                  >
                    Verified
                  </span>
                </div>
                <span class="text-xs text-slate-300 font-medium">{{ talent.role }}</span>
              </div>
            </div>

            <div class="flex flex-wrap gap-1.5">
              <span
                v-for="skill in talent.skills.slice(0, 4)"
                :key="skill"
                class="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-slate-800/80 text-slate-300 border border-white/5"
              >
                {{ skill }}
              </span>
            </div>

            <button
              type="button"
              @click="openModal(talent)"
              :disabled="talent.connected"
              :class="
                talent.connected
                  ? 'bg-white/10 text-emerald-400 border border-emerald-500/30 cursor-default'
                  : 'bg-indigo-600 hover:bg-indigo-500 text-white shadow-[0_0_14px_rgba(79,70,229,0.35)] cursor-pointer'
              "
              class="w-full py-2 rounded-xl text-xs font-bold transition-all outline-none"
            >
              {{
                talent.connectionStatus === 'ACCEPTED'
                  ? '✓ Conectat'
                  : talent.connected
                    ? '✓ Solicitare trimisă'
                    : 'Conectează-te'
              }}
            </button>
          </div>
        </div>

        <div v-else class="p-12 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-3">
          <span class="text-2xl">🔍</span>
          <h4 class="text-sm font-bold text-white">Niciun profil găsit</h4>
          <p class="text-xs text-slate-400 max-w-sm">
            Nu există studenți care să corespundă criteriilor selectate. Încearcă să resetezi filtrele.
          </p>
          <button
            type="button"
            @click="proStore.resetFilters()"
            class="px-4 py-1.5 rounded-xl text-xs font-bold text-indigo-300 bg-indigo-500/15 hover:bg-indigo-500/25 border border-indigo-500/30 transition-all cursor-pointer"
          >
            Resetează filtrele
          </button>
        </div>
      </div>

      <!-- Vizualizare 2: Tab-ul Oportunități / Joburi -->
      <div v-else-if="activeTab === 'jobs'">
        <div v-if="isOpportunitiesLoading" class="text-slate-500 text-sm py-4">Loading opportunities...</div>

        <div v-else-if="opportunities.length > 0" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          <div
            v-for="job in opportunities"
            :key="job.id"
            class="p-4 rounded-2xl bg-white/5 hover:bg-white/[0.07] border border-white/10 hover:border-indigo-500/40 transition-all flex flex-col justify-between gap-4 relative group"
          >
            <span class="absolute top-4 right-4 px-2 py-0.5 rounded text-[10px] font-bold bg-indigo-500/20 text-indigo-300 border border-indigo-500/30">
              PRO
            </span>

            <div class="flex items-start gap-3">
              <img
                v-if="job.avatar"
                :src="job.avatar"
                :alt="job.title"
                class="w-14 h-14 rounded-2xl object-cover border border-white/10"
              />
              <div
                v-else
                class="w-14 h-14 rounded-2xl border flex items-center justify-center text-base font-bold shrink-0"
                :class="[getAvatarTone(job.authorName || job.title).surface, getAvatarTone(job.authorName || job.title).border]"
              >
                {{ getAvatarInitials(job.authorName || job.title) }}
              </div>
              <div class="flex flex-col">
                <h4 class="text-sm font-bold text-white line-clamp-1 pr-8">{{ job.title }}</h4>
                <span class="text-xs text-indigo-300 font-medium">{{ job.category }}</span>
              </div>
            </div>

            <p class="text-xs text-slate-400 line-clamp-2">{{ job.description }}</p>

            <div class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in job.tags"
                :key="tag"
                class="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-slate-800/80 text-slate-300 border border-white/5"
              >
                {{ tag }}
              </span>
            </div>

            <button
              type="button"
              @click="applyToJob(job.id)"
              :disabled="job.applied"
              :class="
                job.applied
                  ? 'bg-white/10 text-emerald-400 border border-emerald-500/30 cursor-default'
                  : 'bg-indigo-600 hover:bg-indigo-500 text-white shadow-[0_0_14px_rgba(79,70,229,0.35)] cursor-pointer'
              "
              class="w-full py-2 rounded-xl text-xs font-bold transition-all outline-none"
            >
              {{ job.applied ? '✓ Aplicație înregistrată' : 'Aplică' }}
            </button>
          </div>
        </div>

        <div v-else class="p-12 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-3">
          <p class="text-xs text-slate-400">Nu există oportunități publicate momentan.</p>
          <button
            type="button"
            @click="isOpportunityModalOpen = true"
            class="px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-all cursor-pointer"
          >
            + Publică prima oportunitate
          </button>
        </div>
      </div>
    </section>

    <!-- MODAL PUBLICARE OPORTUNITATE -->
    <div
      v-if="isOpportunityModalOpen"
      @click.self="isOpportunityModalOpen = false"
      class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm select-none"
    >
      <div class="w-full max-w-lg rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-4">
        <div class="flex items-center justify-between border-b border-white/10 pb-3">
          <h3 class="text-sm font-bold text-white">Publică Oportunitate / Rol în Echipă</h3>
          <button @click="isOpportunityModalOpen = false" class="text-slate-400 hover:text-white cursor-pointer">
            <X :size="18" />
          </button>
        </div>

        <form @submit.prevent="handleCreateOpportunity" class="flex flex-col gap-3.5">
          <div class="flex flex-col gap-1">
            <label class="text-xs font-semibold text-slate-300">Titlu</label>
            <input
              v-model="oppTitle"
              required
              type="text"
              placeholder="Ex: Backend Quarkus Intern - Startup UBB"
              class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60"
            />
          </div>

          <div class="flex flex-col gap-1">
            <label class="text-xs font-semibold text-slate-300">Categorie</label>
            <select
              v-model="oppCategory"
              class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60"
            >
              <option value="Anunț de colaborare" class="bg-slate-900 text-white">Anunț de colaborare</option>
              <option value="Internship Semestrial" class="bg-slate-900 text-white">Internship Semestrial</option>
              <option value="Hackathon" class="bg-slate-900 text-white">Hackathon</option>
            </select>
          </div>

          <div class="flex flex-col gap-1">
            <label class="text-xs font-semibold text-slate-300">Tehnologii / Tag-uri (separate prin virgulă)</label>
            <input
              v-model="oppTagsInput"
              type="text"
              placeholder="Quarkus, PostgreSQL, Vue 3"
              class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60"
            />
          </div>

          <div class="flex flex-col gap-1">
            <label class="text-xs font-semibold text-slate-300">Descriere</label>
            <textarea
              v-model="oppDescription"
              rows="3"
              required
              placeholder="Descrie responsabilitățile și contextul proiectului..."
              class="w-full p-3 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 resize-none"
            ></textarea>
          </div>

          <div class="flex justify-end gap-2 pt-2 border-t border-white/10">
            <button
              type="button"
              @click="isOpportunityModalOpen = false"
              class="px-4 py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 cursor-pointer"
            >
              Anulează
            </button>
            <button
              type="submit"
              class="px-5 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 cursor-pointer"
            >
              Publică
            </button>
          </div>
        </form>
      </div>
    </div>

    <!-- MODAL CONECTARE -->
    <ConnectModal
      v-if="isModalOpen"
      :isOpen="isModalOpen"
      :target="selectedTalent"
      :isSubmitting="isSubmitting"
      @close="isModalOpen = false"
      @submit="submitConnection"
    />

    <!-- DRAWER FILTRE COLAPSABIL -->
    <FilterSidebar :isOpen="isFilterDrawerOpen" @close="isFilterDrawerOpen = false" />
  </div>
</template>

<style scoped>
.scrollbar-hide::-webkit-scrollbar {
  display: none;
}
.scrollbar-hide {
  -ms-overflow-style: none;
  scrollbar-width: none;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.3s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
