<script lang="ts">
export interface DatingFilters {
  minAge: number;
  maxAge: number;
  maxDistance: number;
  interests: string[];
  verifiedStudentsOnly: boolean;
  sameUniversityOnly: boolean;
  isPaused: boolean;
}

export const createDefaultDatingFilters = (): DatingFilters => ({
  minAge: 18,
  maxAge: 30,
  maxDistance: 50,
  interests: [],
  verifiedStudentsOnly: false,
  sameUniversityOnly: false,
  isPaused: false,
});
</script>

<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { X, SlidersHorizontal, RotateCcw } from 'lucide-vue-next';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { foldText } from '../../utils/text';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const MIN_AGE_BOUND = 18;
const MAX_AGE_BOUND = 60;
const MIN_DISTANCE_BOUND = 1;
const MAX_DISTANCE_BOUND = 200;

const props = defineProps<{
  visible: boolean;
  isVerifiedStudent: boolean;
  initialFilters: DatingFilters;
}>();

const emit = defineEmits<{
  close: [];
  apply: [filters: DatingFilters];
}>();

const interestsList = [
  'Gaming',
  'Gym',
  'Travel',
  'Coffee',
  'Hiking',
  'Music',
  'Reading',
  'Photography',
] as const;

const generatedId = useId();
const titleId = `dating-filters-title-${generatedId}`;
const descId = `dating-filters-desc-${generatedId}`;
const minAgeInputId = `dating-filters-min-age-${generatedId}`;
const maxAgeInputId = `dating-filters-max-age-${generatedId}`;
const distanceInputId = `dating-filters-distance-${generatedId}`;

const drawerRef = ref<HTMLElement | null>(null);
const closeBtnRef = ref<HTMLButtonElement | null>(null);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const cloneAndNormalizeFilters = (src: DatingFilters): DatingFilters => {
  const minAge = Math.min(
    MAX_AGE_BOUND,
    Math.max(MIN_AGE_BOUND, Math.round(Number(src.minAge) || MIN_AGE_BOUND))
  );
  const rawMax = Math.min(
    MAX_AGE_BOUND,
    Math.max(MIN_AGE_BOUND, Math.round(Number(src.maxAge) || 30))
  );
  const maxAge = Math.max(minAge, rawMax);
  const maxDistance = Math.min(
    MAX_DISTANCE_BOUND,
    Math.max(MIN_DISTANCE_BOUND, Math.round(Number(src.maxDistance) || 50))
  );

  return {
    minAge,
    maxAge,
    maxDistance,
    interests: [...src.interests],
    verifiedStudentsOnly: Boolean(src.verifiedStudentsOnly),
    sameUniversityOnly: Boolean(src.sameUniversityOnly),
    isPaused: Boolean(src.isPaused),
  };
};

const filters = ref<DatingFilters>(cloneAndNormalizeFilters(props.initialFilters));

const isAtDefaults = computed(() => {
  const defaults = createDefaultDatingFilters();
  return (
    filters.value.minAge === defaults.minAge &&
    filters.value.maxAge === defaults.maxAge &&
    filters.value.maxDistance === defaults.maxDistance &&
    filters.value.interests.length === 0 &&
    !filters.value.verifiedStudentsOnly &&
    !filters.value.sameUniversityOnly &&
    !filters.value.isPaused
  );
});

const isInterestSelected = (interest: string): boolean => {
  const folded = foldText(interest);
  return filters.value.interests.some((item) => foldText(item) === folded);
};

const toggleInterest = (interest: string) => {
  const folded = foldText(interest);
  if (isInterestSelected(interest)) {
    filters.value.interests = filters.value.interests.filter(
      (item) => foldText(item) !== folded
    );
  } else {
    filters.value.interests = [...filters.value.interests, interest];
  }
};

const handleMinAgeInput = () => {
  if (filters.value.minAge > filters.value.maxAge) {
    filters.value.maxAge = filters.value.minAge;
  }
};

const handleMaxAgeInput = () => {
  if (filters.value.maxAge < filters.value.minAge) {
    filters.value.minAge = filters.value.maxAge;
  }
};

const resetFilters = () => {
  filters.value = createDefaultDatingFilters();
};

const applyFilters = () => {
  emit('apply', cloneAndNormalizeFilters(filters.value));
  emit('close');
};

const handleKeyDown = (event: KeyboardEvent) => {
  if (
    !props.visible ||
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
  () => props.initialFilters,
  (value) => {
    filters.value = cloneAndNormalizeFilters(value);
  },
  { deep: true }
);

watch(
  () => props.visible,
  (open) => {
    if (open) {
      filters.value = cloneAndNormalizeFilters(props.initialFilters);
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
        v-if="visible"
        class="fixed inset-0 z-[120] flex justify-end bg-slate-950/75 backdrop-blur-xs"
        @click.self="emit('close')"
      >
        <aside
          ref="drawerRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="descId"
          class="drawer-panel flex h-full w-full max-w-[430px] flex-col bg-[#101222] border-l border-white/10 text-white shadow-2xl overflow-hidden"
        >
          <header class="flex items-start justify-between gap-4 px-6 py-5 border-b border-white/10 shrink-0">
            <div>
              <div class="flex items-center gap-2.5 text-rose-400">
                <SlidersHorizontal :size="20" aria-hidden="true" />
                <h2 :id="titleId" class="text-lg font-bold text-white tracking-tight">
                  Match Preferences
                </h2>
              </div>
              <p :id="descId" class="mt-1 text-xs text-slate-400">
                Customize your discovery experience.
              </p>
            </div>

            <button
              ref="closeBtnRef"
              type="button"
              aria-label="Close match preferences"
              @click="emit('close')"
              class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
            >
              <X :size="20" aria-hidden="true" />
            </button>
          </header>

          <div class="flex-1 overflow-y-auto px-6 py-2 scrollbar-hide divide-y divide-white/[0.08]">
            <section class="py-5">
              <button
                type="button"
                role="switch"
                :aria-checked="filters.isPaused"
                @click="filters.isPaused = !filters.isPaused"
                class="w-full flex items-center justify-between gap-4 text-left rounded-lg py-0.5 cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
              >
                <div>
                  <span class="block text-sm font-semibold text-white group-hover:text-rose-200 transition-colors">
                    Pause Profile
                  </span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">
                    Hide your profile from Dating discovery.
                  </span>
                </div>
                <span
                  aria-hidden="true"
                  class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none"
                  :class="
                    filters.isPaused
                      ? 'bg-rose-500/25 border-rose-500/60'
                      : 'bg-slate-800 border-slate-700 group-hover:border-rose-500/40'
                  "
                >
                  <span
                    class="inline-block h-4 w-4 rounded-full transition-transform duration-200 motion-reduce:transition-none"
                    :class="
                      filters.isPaused
                        ? 'translate-x-5 bg-rose-400 shadow-[0_0_8px_rgba(251,113,133,0.65)]'
                        : 'translate-x-1 bg-slate-200'
                    "
                  />
                </span>
              </button>
            </section>

            <section class="py-5 space-y-4">
              <div class="flex items-center justify-between">
                <h3 class="text-sm font-semibold text-white">Age Range</h3>
                <span class="text-xs font-bold text-rose-400 tabular-nums">
                  {{ filters.minAge }} – {{ filters.maxAge }} yrs
                </span>
              </div>

              <div class="grid grid-cols-2 gap-4">
                <div class="flex flex-col gap-2">
                  <label :for="minAgeInputId" class="text-[11px] text-slate-400">
                    Minimum age
                  </label>
                  <input
                    :id="minAgeInputId"
                    v-model.number="filters.minAge"
                    type="range"
                    :min="MIN_AGE_BOUND"
                    :max="MAX_AGE_BOUND"
                    @input="handleMinAgeInput"
                    class="w-full accent-rose-600 cursor-pointer"
                  />
                  <span class="text-xs font-bold text-white tabular-nums">
                    {{ filters.minAge }}
                  </span>
                </div>

                <div class="flex flex-col gap-2">
                  <label :for="maxAgeInputId" class="text-[11px] text-slate-400">
                    Maximum age
                  </label>
                  <input
                    :id="maxAgeInputId"
                    v-model.number="filters.maxAge"
                    type="range"
                    :min="MIN_AGE_BOUND"
                    :max="MAX_AGE_BOUND"
                    @input="handleMaxAgeInput"
                    class="w-full accent-rose-600 cursor-pointer"
                  />
                  <span class="text-xs font-bold text-white tabular-nums">
                    {{ filters.maxAge }}
                  </span>
                </div>
              </div>
            </section>

            <section class="py-5 space-y-3">
              <div class="flex items-center justify-between">
                <label :for="distanceInputId" class="text-sm font-semibold text-white">
                  Maximum Distance
                </label>
                <span class="text-xs font-bold text-rose-400 tabular-nums">
                  {{ filters.maxDistance }} km
                </span>
              </div>

              <input
                :id="distanceInputId"
                v-model.number="filters.maxDistance"
                type="range"
                :min="MIN_DISTANCE_BOUND"
                :max="MAX_DISTANCE_BOUND"
                class="w-full accent-rose-600 cursor-pointer"
              />

              <div class="flex justify-between text-[11px] text-slate-400 tabular-nums">
                <span>1 km</span>
                <span>200 km</span>
              </div>
            </section>

            <section class="py-5 space-y-3">
              <div>
                <h3 class="text-sm font-semibold text-white">Interests</h3>
                <p class="text-[11px] text-slate-400 mt-0.5">
                  Find people who share your interests.
                </p>
              </div>

              <div role="group" aria-label="Filter by interests" class="flex flex-wrap gap-2">
                <button
                  v-for="interest in interestsList"
                  :key="interest"
                  type="button"
                  :aria-pressed="isInterestSelected(interest)"
                  @click="toggleInterest(interest)"
                  class="px-3.5 py-2 rounded-full text-xs font-medium border transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
                  :class="
                    isInterestSelected(interest)
                      ? 'bg-rose-600/20 border-rose-500 text-rose-200'
                      : 'bg-white/[0.06] border-white/10 text-slate-300 hover:border-rose-500/40 hover:text-white'
                  "
                >
                  {{ interest }}
                </button>
              </div>
            </section>

            <section class="py-5 space-y-4">
              <div>
                <h3 class="text-sm font-semibold text-white">Student Preferences</h3>
                <p class="text-[11px] text-slate-400 mt-0.5">
                  Optional academic filters.
                </p>
              </div>

              <button
                type="button"
                role="switch"
                :disabled="!isVerifiedStudent"
                :aria-checked="filters.verifiedStudentsOnly"
                @click="filters.verifiedStudentsOnly = !filters.verifiedStudentsOnly"
                class="w-full flex items-center justify-between gap-4 text-left rounded-lg py-0.5 cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-45 disabled:cursor-not-allowed"
              >
                <div>
                  <span class="block text-xs font-semibold text-slate-100">
                    Verified students only
                  </span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">
                    Show academically verified profiles.
                  </span>
                </div>
                <span
                  aria-hidden="true"
                  class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none"
                  :class="
                    filters.verifiedStudentsOnly
                      ? 'bg-rose-500/25 border-rose-500/60'
                      : 'bg-slate-800 border-slate-700'
                  "
                >
                  <span
                    class="inline-block h-4 w-4 rounded-full transition-transform duration-200 motion-reduce:transition-none"
                    :class="
                      filters.verifiedStudentsOnly
                        ? 'translate-x-5 bg-rose-400 shadow-[0_0_8px_rgba(251,113,133,0.65)]'
                        : 'translate-x-1 bg-slate-200'
                    "
                  />
                </span>
              </button>

              <button
                type="button"
                role="switch"
                :disabled="!isVerifiedStudent"
                :aria-checked="filters.sameUniversityOnly"
                @click="filters.sameUniversityOnly = !filters.sameUniversityOnly"
                class="w-full flex items-center justify-between gap-4 text-left rounded-lg py-0.5 cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-45 disabled:cursor-not-allowed"
              >
                <div>
                  <span class="block text-xs font-semibold text-slate-100">
                    Same university
                  </span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">
                    Only people from your university.
                  </span>
                </div>
                <span
                  aria-hidden="true"
                  class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none"
                  :class="
                    filters.sameUniversityOnly
                      ? 'bg-rose-500/25 border-rose-500/60'
                      : 'bg-slate-800 border-slate-700'
                  "
                >
                  <span
                    class="inline-block h-4 w-4 rounded-full transition-transform duration-200 motion-reduce:transition-none"
                    :class="
                      filters.sameUniversityOnly
                        ? 'translate-x-5 bg-rose-400 shadow-[0_0_8px_rgba(251,113,133,0.65)]'
                        : 'translate-x-1 bg-slate-200'
                    "
                  />
                </span>
              </button>

              <p v-if="!isVerifiedStudent" class="text-[11px] text-rose-300">
                Verify your student email to unlock academic filters.
              </p>
            </section>
          </div>

          <footer class="flex items-center gap-3 px-6 py-4 border-t border-white/10 bg-[#101222] shrink-0">
            <button
              type="button"
              :disabled="isAtDefaults"
              @click="resetFilters"
              class="inline-flex items-center gap-2 px-4 py-3 rounded-xl bg-white/[0.07] hover:bg-white/[0.12] border border-white/10 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <RotateCcw :size="15" aria-hidden="true" />
              <span>Reset</span>
            </button>

            <button
              type="button"
              @click="applyFilters"
              class="flex-1 py-3 px-4 rounded-xl bg-rose-600 hover:bg-rose-500 text-xs font-bold text-white shadow-lg shadow-rose-600/25 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-300"
            >
              Apply Filters
            </button>
          </footer>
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