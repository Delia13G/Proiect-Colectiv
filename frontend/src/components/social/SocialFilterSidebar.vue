<script setup lang="ts">
import { useId } from 'vue';
import { storeToRefs } from 'pinia';
import Slider from 'primevue/slider';
import { RotateCcw, Search, Sparkles, X } from 'lucide-vue-next';
import { useSocialExploreStore } from '../../stores/useSocialExploreStore';

const exploreStore = useSocialExploreStore();
const {
  filters,
  availableFaculties,
  availableInterests,
  activeFilterCount,
  filteredProfiles,
} = storeToRefs(exploreStore);

const generatedId = useId();
const ageLabelId = `social-filter-age-${generatedId}`;
const distanceLabelId = `social-filter-distance-${generatedId}`;
</script>

<template>
  <aside
    aria-label="Social filters"
    class="w-full flex flex-col gap-5 p-4 rounded-[20px] bg-slate-800/35 backdrop-blur-md border border-white/[0.08] shadow-lg text-white"
  >
    <div class="flex items-center justify-between gap-2">
      <div class="flex items-center gap-2">
        <h3 class="text-[11px] font-bold uppercase tracking-wider text-slate-200">
          Social Filters
        </h3>
        <span
          v-if="activeFilterCount > 0"
          class="px-1.5 py-0.5 rounded-md text-[10px] font-bold tabular-nums bg-emerald-500/15 text-emerald-400 border border-emerald-500/30"
        >
          {{ activeFilterCount }}
        </span>
      </div>

      <button
        type="button"
        :disabled="activeFilterCount === 0"
        @click="exploreStore.resetFilters()"
        class="flex items-center gap-1 text-[11px] font-semibold text-emerald-400 hover:text-emerald-300 transition-colors cursor-pointer rounded px-1 py-0.5 outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 disabled:opacity-40 disabled:cursor-not-allowed"
      >
        <RotateCcw :size="11" aria-hidden="true" />
        <span>Reset</span>
      </button>
    </div>

    <div class="relative">
      <Search
        :size="13"
        aria-hidden="true"
        class="absolute left-3 top-1/2 -translate-y-1/2 text-slate-500 pointer-events-none"
      />
      <input
        v-model="filters.search"
        type="text"
        autocomplete="off"
        aria-label="Search students by name, vibe, or hobby"
        placeholder="Search name, vibe, hobby..."
        class="w-full pl-8 pr-8 py-2 rounded-xl bg-slate-900/80 border border-slate-700/70 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-emerald-500/60 focus:ring-2 focus:ring-emerald-500/30 transition"
      />
      <button
        v-if="filters.search"
        type="button"
        aria-label="Clear search"
        @click="filters.search = ''"
        class="absolute right-2 top-1/2 -translate-y-1/2 p-1 rounded-md text-slate-400 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
      >
        <X :size="12" aria-hidden="true" />
      </button>
    </div>

    <div class="flex flex-col gap-2.5">
      <div class="flex items-center justify-between text-xs">
        <span :id="ageLabelId" class="text-slate-300 font-medium">Age</span>
        <span class="font-semibold text-emerald-400 tabular-nums">
          {{ filters.ageRange[0] }} – {{ filters.ageRange[1] }} yrs
        </span>
      </div>
      <Slider
        v-model="filters.ageRange"
        range
        :min="18"
        :max="30"
        :step="1"
        :aria-labelledby="ageLabelId"
        class="w-full social-emerald-slider"
      />
    </div>

    <div class="flex flex-col gap-2.5">
      <div class="flex items-center justify-between text-xs">
        <span :id="distanceLabelId" class="text-slate-300 font-medium">Distance</span>
        <span class="font-semibold text-emerald-400 tabular-nums">
          {{ filters.maxDistanceKm }} km
        </span>
      </div>
      <Slider
        v-model="filters.maxDistanceKm"
        :min="1"
        :max="25"
        :step="1"
        :aria-labelledby="distanceLabelId"
        class="w-full social-emerald-slider"
      />
    </div>

    <div class="flex flex-col gap-2 pt-1 border-t border-white/[0.06]">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
        Faculty
      </span>
      <div class="flex flex-wrap gap-1.5" role="group" aria-label="Filter by faculty">
        <button
          v-for="faculty in availableFaculties"
          :key="faculty"
          type="button"
          :aria-pressed="filters.selectedFaculty === faculty"
          @click="filters.selectedFaculty = faculty"
          class="px-2.5 py-1 rounded-lg text-[11px] font-semibold border transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          :class="
            filters.selectedFaculty === faculty
              ? 'bg-emerald-500 text-slate-950 border-emerald-400 shadow-[0_0_10px_rgba(16,185,129,0.25)]'
              : 'bg-slate-900/60 text-slate-300 border-slate-700/70 hover:border-emerald-500/40 hover:text-white'
          "
        >
          {{ faculty === 'ALL' ? 'All' : faculty }}
        </button>
      </div>
    </div>

    <div class="flex flex-col gap-2 pt-1 border-t border-white/[0.06]">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400 flex items-center gap-1">
        <Sparkles :size="11" class="text-emerald-400" aria-hidden="true" />
        <span>Interests</span>
      </span>
      <div
        class="flex flex-wrap gap-1.5 max-h-28 overflow-y-auto scrollbar-hide p-0.5 -m-0.5"
        role="group"
        aria-label="Filter by interest"
      >
        <button
          v-for="interest in availableInterests"
          :key="interest"
          type="button"
          :aria-pressed="filters.selectedInterest === interest"
          @click="filters.selectedInterest = interest"
          class="px-2 py-1 rounded-md text-[10px] font-semibold border transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          :class="
            filters.selectedInterest === interest
              ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/50'
              : 'bg-slate-900/50 text-slate-400 border-slate-800 hover:text-slate-200'
          "
        >
          {{ interest === 'ALL' ? 'Any' : interest }}
        </button>
      </div>
    </div>

    <div class="flex flex-col gap-3 pt-2 border-t border-white/[0.06]">
      <button
        type="button"
        role="switch"
        :aria-checked="filters.verifiedOnly"
        @click="filters.verifiedOnly = !filters.verifiedOnly"
        class="w-full flex items-center justify-between gap-3 py-1 rounded-lg text-left cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
      >
        <span class="text-xs font-medium text-slate-200 group-hover:text-white transition-colors">
          Verified students only
        </span>
        <span
          aria-hidden="true"
          class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none"
          :class="
            filters.verifiedOnly
              ? 'bg-emerald-500/25 border-emerald-500/60'
              : 'bg-slate-800 border-slate-700 group-hover:border-emerald-500/40'
          "
        >
          <span
            class="inline-block h-4 w-4 rounded-full transition-transform duration-200 motion-reduce:transition-none"
            :class="
              filters.verifiedOnly
                ? 'translate-x-5 bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.65)]'
                : 'translate-x-1 bg-slate-200'
            "
          />
        </span>
      </button>

      <button
        type="button"
        role="switch"
        :aria-checked="filters.onlineOnly"
        @click="filters.onlineOnly = !filters.onlineOnly"
        class="w-full flex items-center justify-between gap-3 py-1 rounded-lg text-left cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
      >
        <span class="text-xs font-medium text-slate-200 group-hover:text-white transition-colors">
          Online now
        </span>
        <span
          aria-hidden="true"
          class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-200 motion-reduce:transition-none"
          :class="
            filters.onlineOnly
              ? 'bg-emerald-500/25 border-emerald-500/60'
              : 'bg-slate-800 border-slate-700 group-hover:border-emerald-500/40'
          "
        >
          <span
            class="inline-block h-4 w-4 rounded-full transition-transform duration-200 motion-reduce:transition-none"
            :class="
              filters.onlineOnly
                ? 'translate-x-5 bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.65)]'
                : 'translate-x-1 bg-slate-200'
            "
          />
        </span>
      </button>
    </div>

    <div
      aria-live="polite"
      class="pt-2 border-t border-white/[0.06] flex items-center justify-between text-[11px] text-slate-400"
    >
      <span>Visible results</span>
      <span class="font-bold text-emerald-400 tabular-nums">
        {{ filteredProfiles.length }} {{ filteredProfiles.length === 1 ? 'student' : 'students' }}
      </span>
    </div>
  </aside>
</template>

<style scoped>
:deep(.social-emerald-slider.p-slider) {
  position: relative;
  background: rgba(30, 41, 59, 0.92);
  height: 6px;
  border-radius: 9999px;
  border: 1px solid rgba(255, 255, 255, 0.06);
}

:deep(.social-emerald-slider .p-slider-range) {
  background: #10b981;
  border-radius: 9999px;
  height: 100%;
}

:deep(.social-emerald-slider .p-slider-handle) {
  position: absolute;
  top: 50%;
  margin-top: 0;
  transform: translate(-50%, -50%);
  width: 16px;
  height: 16px;
  border-radius: 9999px;
  background: #ffffff;
  border: 2.5px solid #10b981;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.45), 0 0 0 2px rgba(16, 185, 129, 0.25);
  transition: transform 0.15s ease, box-shadow 0.15s ease, background-color 0.15s ease;
}

:deep(.social-emerald-slider .p-slider-handle:hover),
:deep(.social-emerald-slider .p-slider-handle:focus-visible) {
  transform: translate(-50%, -50%) scale(1.12);
  background: #ffffff;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.35);
}

@media (prefers-reduced-motion: reduce) {
  :deep(.social-emerald-slider .p-slider-handle) {
    transition: none;
  }
}
</style>