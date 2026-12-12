<script setup lang="ts">
import { ref, watch, nextTick, onUnmounted, useId } from 'vue';
import { storeToRefs } from 'pinia';
import { SlidersHorizontal, X, RotateCcw, Search, ChevronDown } from 'lucide-vue-next';
import { useProStore } from '../../stores/useProStore';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { foldText } from '../../utils/text';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const props = defineProps<{
  isOpen: boolean;
}>();

const emit = defineEmits<{
  close: [];
}>();

const proStore = useProStore();
const { filters, activeFiltersCount } = storeToRefs(proStore);

const generatedId = useId();
const titleId = `pro-filters-title-${generatedId}`;
const descId = `pro-filters-desc-${generatedId}`;
const searchInputId = `pro-filters-search-${generatedId}`;
const domainSelectId = `pro-filters-domain-${generatedId}`;
const skillsRegionId = `pro-filters-skills-${generatedId}`;
const ageRangeId = `pro-filters-age-${generatedId}`;
const distanceRangeId = `pro-filters-distance-${generatedId}`;
const internshipCheckId = `pro-filters-internship-${generatedId}`;
const verifiedCheckId = `pro-filters-verified-${generatedId}`;

const drawerRef = ref<HTMLElement | null>(null);
const closeBtnRef = ref<HTMLButtonElement | null>(null);
const showSkills = ref(true);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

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
] as const;

const isSkillSelected = (skill: string): boolean => {
  const folded = foldText(skill);
  return filters.value.selectedSkills.some((s) => foldText(s) === folded);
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
    emit('close');
    return;
  }

  if (event.key === 'Tab' && drawerRef.value) {
    const focusables = Array.from(
      drawerRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !drawerRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !drawerRef.value.contains(active)) {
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

const applyAndClose = () => {
  void proStore.fetchTalents();
  emit('close');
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
    <Transition name="drawer">
      <div
        v-if="isOpen"
        class="fixed inset-0 z-[120] flex justify-end bg-slate-950/70 backdrop-blur-xs"
        @click.self="emit('close')"
      >
        <aside
          ref="drawerRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="descId"
          class="drawer-panel w-full max-w-sm h-full bg-slate-950 border-l border-white/10 shadow-2xl flex flex-col justify-between overflow-hidden"
        >
          <div class="px-6 py-5 border-b border-white/10 flex items-start justify-between shrink-0">
            <div class="flex flex-col gap-1">
              <div class="flex items-center gap-2.5">
                <SlidersHorizontal class="text-indigo-400" :size="20" aria-hidden="true" />
                <h2 :id="titleId" class="text-lg font-bold text-white tracking-tight">
                  Professional Filters
                </h2>
              </div>
              <p :id="descId" class="text-xs text-slate-400">
                Refine your search for student talents and collaborations.
              </p>
            </div>

            <button
              ref="closeBtnRef"
              type="button"
              aria-label="Close filters drawer"
              @click="emit('close')"
              class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
            >
              <X :size="18" aria-hidden="true" />
            </button>
          </div>

          <div class="flex-1 overflow-y-auto px-6 py-5 flex flex-col gap-6 scrollbar-hide">
            <div class="flex flex-col gap-2">
              <label :for="searchInputId" class="text-xs font-semibold text-white">
                Quick Search
              </label>
              <div class="relative">
                <Search
                  :size="15"
                  aria-hidden="true"
                  class="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none"
                />
                <input
                  :id="searchInputId"
                  v-model="filters.searchQuery"
                  type="text"
                  autocomplete="off"
                  placeholder="Name, role, or technology..."
                  class="w-full pl-10 pr-8 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 transition-colors"
                />
                <button
                  v-if="filters.searchQuery"
                  type="button"
                  aria-label="Clear search query"
                  @click="filters.searchQuery = ''"
                  class="absolute right-2 top-1/2 -translate-y-1/2 p-1 rounded-md text-slate-400 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
                >
                  <X :size="13" aria-hidden="true" />
                </button>
              </div>
            </div>

            <div class="flex flex-col gap-2 pt-4 border-t border-white/10">
              <label :for="domainSelectId" class="text-xs font-semibold text-white">
                Domain
              </label>
              <div class="relative">
                <select
                  :id="domainSelectId"
                  v-model="filters.selectedDomain"
                  class="w-full px-3.5 py-2.5 pr-9 rounded-xl bg-slate-900 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 appearance-none cursor-pointer transition-colors"
                >
                  <option value="">All domains</option>
                  <option value="it">IT &amp; Software Engineering</option>
                  <option value="design">UI/UX &amp; Digital Design</option>
                  <option value="data">Data Science &amp; AI</option>
                  <option value="econ">Economics &amp; Business</option>
                </select>
                <ChevronDown
                  :size="16"
                  aria-hidden="true"
                  class="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none"
                />
              </div>
            </div>

            <div class="flex flex-col gap-2.5 pt-4 border-t border-white/10">
              <button
                type="button"
                :aria-expanded="showSkills"
                :aria-controls="skillsRegionId"
                @click="showSkills = !showSkills"
                class="flex items-center justify-between text-left cursor-pointer group rounded-lg outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
              >
                <div>
                  <span class="block text-xs font-semibold text-white group-hover:text-indigo-300 transition-colors">
                    Skills &amp; Technologies
                  </span>
                  <span class="block text-[11px] text-slate-400">
                    Select one or more skills.
                  </span>
                </div>
                <ChevronDown
                  :size="16"
                  aria-hidden="true"
                  class="text-slate-400 transition-transform duration-200 motion-reduce:transition-none"
                  :class="showSkills ? 'rotate-180' : ''"
                />
              </button>

              <div
                v-if="showSkills"
                :id="skillsRegionId"
                role="group"
                aria-label="Filter by skills"
                class="flex flex-wrap gap-2 pt-1"
              >
                <button
                  v-for="skill in availableSkills"
                  :key="skill"
                  type="button"
                  :aria-pressed="isSkillSelected(skill)"
                  @click="proStore.toggleSkill(skill)"
                  :class="
                    isSkillSelected(skill)
                      ? 'bg-indigo-600/25 text-white border-indigo-500 shadow-[0_0_12px_rgba(99,102,241,0.35)]'
                      : 'bg-slate-900/90 text-slate-300 border-white/10 hover:border-indigo-500/50 hover:text-white'
                  "
                  class="px-3.5 py-1.5 rounded-full text-xs font-medium border transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
                >
                  {{ skill }}
                </button>
              </div>
            </div>

            <div class="flex flex-col gap-5 pt-4 border-t border-white/10">
              <div class="flex flex-col gap-2">
                <div class="flex items-center justify-between">
                  <label :for="ageRangeId" class="text-xs font-semibold text-white">
                    Max Age
                  </label>
                  <span class="text-xs font-bold text-indigo-400 tabular-nums">
                    18 – {{ filters.maxAge }} yrs
                  </span>
                </div>
                <input
                  :id="ageRangeId"
                  v-model.number="filters.maxAge"
                  type="range"
                  min="18"
                  max="30"
                  class="w-full h-1.5 bg-slate-800 rounded-lg appearance-none cursor-pointer accent-indigo-500"
                />
                <div class="flex justify-between text-[10px] text-slate-500 tabular-nums">
                  <span>18 yrs</span>
                  <span>30 yrs</span>
                </div>
              </div>

              <div class="flex flex-col gap-2">
                <div class="flex items-center justify-between">
                  <label :for="distanceRangeId" class="text-xs font-semibold text-white">
                    Max Distance
                  </label>
                  <span class="text-xs font-bold text-indigo-400 tabular-nums">
                    {{ filters.maxDistance }} km
                  </span>
                </div>
                <input
                  :id="distanceRangeId"
                  v-model.number="filters.maxDistance"
                  type="range"
                  min="1"
                  max="50"
                  class="w-full h-1.5 bg-slate-800 rounded-lg appearance-none cursor-pointer accent-indigo-500"
                />
                <div class="flex justify-between text-[10px] text-slate-500 tabular-nums">
                  <span>1 km</span>
                  <span>50 km</span>
                </div>
              </div>
            </div>

            <div class="flex flex-col gap-3.5 pt-4 border-t border-white/10">
              <div>
                <h3 class="text-xs font-semibold text-white">Collaboration Preferences</h3>
                <p class="text-[11px] text-slate-400">Optional eligibility filters.</p>
              </div>

              <label
                :for="internshipCheckId"
                class="flex items-center justify-between gap-3 cursor-pointer py-1"
              >
                <div>
                  <p class="text-xs font-medium text-slate-200">Available for internship</p>
                  <p class="text-[11px] text-slate-500">
                    Show students open to part-time roles.
                  </p>
                </div>
                <input
                  :id="internshipCheckId"
                  v-model="filters.availableForInternship"
                  type="checkbox"
                  class="w-4 h-4 rounded accent-indigo-500 cursor-pointer shrink-0"
                />
              </label>

              <label
                :for="verifiedCheckId"
                class="flex items-center justify-between gap-3 cursor-pointer py-1"
              >
                <div>
                  <p class="text-xs font-medium text-slate-200">Verified students only</p>
                  <p class="text-[11px] text-slate-500">
                    Institutionally confirmed profiles.
                  </p>
                </div>
                <input
                  :id="verifiedCheckId"
                  v-model="filters.onlyVerifiedStudents"
                  type="checkbox"
                  class="w-4 h-4 rounded accent-indigo-500 cursor-pointer shrink-0"
                />
              </label>
            </div>
          </div>

          <div class="px-6 py-4 border-t border-white/10 bg-slate-950 flex items-center gap-3 shrink-0">
            <button
              type="button"
              :disabled="activeFiltersCount === 0"
              @click="proStore.resetFilters()"
              class="px-4 py-2.5 rounded-xl bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-semibold text-slate-200 hover:text-white transition-colors flex items-center justify-center gap-2 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <RotateCcw :size="14" aria-hidden="true" />
              <span>Reset</span>
            </button>

            <button
              type="button"
              @click="applyAndClose"
              class="flex-1 py-2.5 px-4 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-bold shadow-[0_0_16px_rgba(79,70,229,0.45)] transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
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

@media (prefers-reduced-motion: reduce) {
  .drawer-enter-active,
  .drawer-leave-active,
  .drawer-enter-active .drawer-panel,
  .drawer-leave-active .drawer-panel {
    transition: none;
  }
  .drawer-enter-from .drawer-panel,
  .drawer-leave-to .drawer-panel {
    transform: none;
  }
}
</style>