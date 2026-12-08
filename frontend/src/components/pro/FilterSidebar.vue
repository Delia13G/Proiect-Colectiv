<!-- frontend/src/components/pro/FilterSidebar.vue -->
<script setup lang="ts">
import { ref, computed } from 'vue';
import { storeToRefs } from 'pinia';
import { SlidersHorizontal, X, RotateCcw, Search, ChevronDown } from 'lucide-vue-next';
import { useProStore } from '../../stores/useProStore';

defineProps<{
  isOpen: boolean;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
}>();

const proStore = useProStore();
const { filters } = storeToRefs(proStore);

const showSkills = ref(true);
const availableSkills = [
  'Java',
  'Vue 3',
  'Python',
  'React',
  'C++',
  'SQL',
  'Figma',
  'Quarkus',
  'Docker',
  'UI/UX',
  'Spring',
  'Analytics',
];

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

const applyAndClose = () => {
  proStore.fetchTalents();
  emit('close');
};
</script>

<template>
  <Teleport to="body">
    <Transition name="drawer">
      <div
        v-if="isOpen"
        @click.self="emit('close')"
        class="fixed inset-0 z-50 flex justify-end bg-slate-950/70 backdrop-blur-xs select-none"
      >
        <!-- Panou Drawer Dreapta -->
        <aside
          class="drawer-panel w-full max-w-sm h-full bg-slate-950 border-l border-white/10 shadow-2xl flex flex-col justify-between overflow-hidden"
        >
          <!-- HEADER (stil Dating, accent PRO Indigo) -->
          <div class="px-6 py-5 border-b border-white/10 flex items-start justify-between shrink-0">
            <div class="flex flex-col gap-1">
              <div class="flex items-center gap-2.5">
                <SlidersHorizontal class="text-indigo-400" :size="20" />
                <h2 class="text-lg font-bold text-white tracking-tight">Filtrare Profesională</h2>
              </div>
              <p class="text-xs text-slate-400">
                Personalizează căutarea de talente și colaborări.
              </p>
            </div>

            <button
              type="button"
              @click="emit('close')"
              aria-label="Închide filtrele"
              class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer"
            >
              <X :size="18" />
            </button>
          </div>

          <!-- CONȚINUT SCROLLABIL -->
          <div class="flex-1 overflow-y-auto px-6 py-5 flex flex-col gap-6 scrollbar-thin">
            <!-- 1. Search Bar -->
            <div class="flex flex-col gap-2">
              <label class="text-xs font-semibold text-white">Căutare rapidă</label>
              <div class="relative">
                <Search
                  :size="15"
                  class="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none"
                />
                <input
                  v-model="filters.searchQuery"
                  type="text"
                  placeholder="Nume, rol sau tehnologie..."
                  class="w-full pl-10 pr-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-1 focus:ring-indigo-500/40 transition-all"
                />
              </div>
            </div>

            <!-- 2. Domeniu -->
            <div class="flex flex-col gap-2 pt-4 border-t border-white/10">
              <label class="text-xs font-semibold text-white">Domeniu de activitate</label>
              <div class="relative">
                <select
                  v-model="filters.selectedDomain"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-slate-900 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 appearance-none cursor-pointer transition-all"
                >
                  <option value="">Toate domeniile</option>
                  <option value="it">IT & Dezvoltare Software</option>
                  <option value="design">UI/UX & Design Digital</option>
                  <option value="data">Data Science & AI</option>
                  <option value="econ">Economie & Business</option>
                </select>
                <ChevronDown
                  :size="16"
                  class="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none"
                />
              </div>
            </div>

            <!-- 3. Competențe (Skills) -->
            <div class="flex flex-col gap-2.5 pt-4 border-t border-white/10">
              <button
                type="button"
                @click="showSkills = !showSkills"
                class="flex items-center justify-between text-left cursor-pointer group"
              >
                <div>
                  <h3 class="text-xs font-semibold text-white group-hover:text-indigo-300 transition-colors">
                    Competențe & Tehnologii
                  </h3>
                  <p class="text-[11px] text-slate-400">Selectează unul sau mai multe skill-uri.</p>
                </div>
                <ChevronDown
                  :size="16"
                  class="text-slate-400 transition-transform duration-200"
                  :class="showSkills ? 'rotate-180' : ''"
                />
              </button>

              <div v-if="showSkills" class="flex flex-wrap gap-2 pt-1">
                <button
                  v-for="skill in availableSkills"
                  :key="skill"
                  type="button"
                  @click="proStore.toggleSkill(skill)"
                  :class="
                    filters.selectedSkills.includes(skill)
                      ? 'bg-indigo-600/25 text-white border-indigo-500 shadow-[0_0_12px_rgba(99,102,241,0.35)]'
                      : 'bg-slate-900/90 text-slate-300 border-white/10 hover:border-indigo-500/50 hover:text-white'
                  "
                  class="px-3.5 py-1.5 rounded-full text-xs font-medium border transition-all cursor-pointer"
                >
                  {{ skill }}
                </button>
              </div>
            </div>

            <!-- 4. Slidere: Vârstă & Distanță -->
            <div class="flex flex-col gap-5 pt-4 border-t border-white/10">
              <!-- Vârstă -->
              <div class="flex flex-col gap-2">
                <div class="flex items-center justify-between">
                  <span class="text-xs font-semibold text-white">Vârstă maximă</span>
                  <span class="text-xs font-bold text-indigo-400">18 - {{ filters.maxAge }} ani</span>
                </div>
                <input
                  v-model.number="filters.maxAge"
                  type="range"
                  min="18"
                  max="30"
                  class="w-full h-1.5 bg-slate-800 rounded-lg appearance-none cursor-pointer accent-indigo-500"
                />
                <div class="flex justify-between text-[10px] text-slate-500">
                  <span>18 ani</span>
                  <span>30 ani</span>
                </div>
              </div>

              <!-- Distanță -->
              <div class="flex flex-col gap-2">
                <div class="flex items-center justify-between">
                  <span class="text-xs font-semibold text-white">Distanță maximă</span>
                  <span class="text-xs font-bold text-indigo-400">{{ filters.maxDistance }} km</span>
                </div>
                <input
                  v-model.number="filters.maxDistance"
                  type="range"
                  min="1"
                  max="50"
                  class="w-full h-1.5 bg-slate-800 rounded-lg appearance-none cursor-pointer accent-indigo-500"
                />
                <div class="flex justify-between text-[10px] text-slate-500">
                  <span>1 km</span>
                  <span>50 km</span>
                </div>
              </div>
            </div>

            <!-- 5. Preferințe Studenți & Disponibilitate -->
            <div class="flex flex-col gap-3.5 pt-4 border-t border-white/10">
              <div>
                <h3 class="text-xs font-semibold text-white">Preferințe Colaborare</h3>
                <p class="text-[11px] text-slate-400">Filtre opționale de eligibilitate.</p>
              </div>

              <label class="flex items-center justify-between gap-3 cursor-pointer py-1">
                <div>
                  <p class="text-xs font-medium text-slate-200">Disponibil pentru internship</p>
                  <p class="text-[11px] text-slate-500">Afișează studenții deschiși la roluri part-time.</p>
                </div>
                <input
                  v-model="filters.availableForInternship"
                  type="checkbox"
                  class="w-4 h-4 rounded accent-indigo-500 cursor-pointer shrink-0"
                />
              </label>

              <label class="flex items-center justify-between gap-3 cursor-pointer py-1">
                <div>
                  <p class="text-xs font-medium text-slate-200">Doar studenți verificați</p>
                  <p class="text-[11px] text-slate-500">Profile confirmate instituțional.</p>
                </div>
                <input
                  v-model="filters.onlyVerifiedStudents"
                  type="checkbox"
                  class="w-4 h-4 rounded accent-indigo-500 cursor-pointer shrink-0"
                />
              </label>
            </div>
          </div>

          <!-- FOOTER (Butoane Reset & Apply Filters) -->
          <div class="px-6 py-4 border-t border-white/10 bg-slate-950 flex items-center gap-3 shrink-0">
            <button
              type="button"
              @click="proStore.resetFilters()"
              class="px-4 py-2.5 rounded-xl bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-semibold text-slate-200 hover:text-white transition-all flex items-center justify-center gap-2 cursor-pointer"
            >
              <RotateCcw :size="14" />
              <span>Reset</span>
            </button>

            <button
              type="button"
              @click="applyAndClose"
              class="flex-1 py-2.5 px-4 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-bold shadow-[0_0_16px_rgba(79,70,229,0.45)] transition-all cursor-pointer"
            >
              Apply Filters{{ activeFiltersCount > 0 ? ` (${activeFiltersCount})` : '' }}
            </button>
          </div>
        </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.drawer-enter-active,
.drawer-leave-active {
  transition: opacity 0.22s ease;
}
.drawer-enter-from,
.drawer-leave-to {
  opacity: 0;
}

.drawer-enter-active .drawer-panel,
.drawer-leave-active .drawer-panel {
  transition: transform 0.25s cubic-bezier(0.25, 1, 0.5, 1);
}
.drawer-enter-from .drawer-panel,
.drawer-leave-to .drawer-panel {
  transform: translateX(100%);
}
</style>