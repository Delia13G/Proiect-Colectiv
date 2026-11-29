<!-- frontend/src/components/social/SocialFilterSidebar.vue -->
<script setup lang="ts">
import { storeToRefs } from 'pinia';
import Slider from 'primevue/slider';
import { RotateCcw, Search, Sparkles } from 'lucide-vue-next';
import { useSocialExploreStore } from '../../stores/useSocialExploreStore';

const exploreStore = useSocialExploreStore();
const {
  filters,
  availableFaculties,
  availableInterests,
  activeFilterCount,
  filteredProfiles,
} = storeToRefs(exploreStore);
</script>

<template>
  <aside
    class="w-full flex flex-col gap-5 p-4 rounded-[20px] bg-slate-800/35 backdrop-blur-md border border-white/[0.08] shadow-lg text-white"
  >
    <!-- HEADER -->
    <div class="flex items-center justify-between gap-2">
      <div class="flex items-center gap-2">
        <h3 class="text-[11px] font-bold uppercase tracking-wider text-slate-200">
          Filtrare Socială
        </h3>
        <span
          v-if="activeFilterCount > 0"
          class="px-1.5 py-0.5 rounded-md text-[10px] font-bold bg-emerald-500/15 text-emerald-400 border border-emerald-500/30"
        >
          {{ activeFilterCount }}
        </span>
      </div>

      <button
        @click="exploreStore.resetFilters()"
        class="flex items-center gap-1 text-[11px] font-semibold text-emerald-400 hover:text-emerald-300 transition-colors cursor-pointer"
      >
        <RotateCcw :size="11" />
        Resetează
      </button>
    </div>

    <!-- QUICK SEARCH -->
    <div class="relative">
      <Search
        :size="13"
        class="absolute left-3 top-1/2 -translate-y-1/2 text-slate-500 pointer-events-none"
      />
      <input
        v-model="filters.search"
        type="text"
        placeholder="Caută nume, vibe, hobby..."
        class="w-full pl-8 pr-3 py-2 rounded-xl bg-slate-900/80 border border-slate-700/70 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-emerald-500/60 transition"
      />
    </div>

    <!-- AGE RANGE SLIDER -->
    <div class="flex flex-col gap-2.5">
      <div class="flex items-center justify-between text-xs">
        <span class="text-slate-300 font-medium">Vârstă</span>
        <span class="font-semibold text-emerald-400 tabular-nums">
          {{ filters.ageRange[0] }} - {{ filters.ageRange[1] }} ani
        </span>
      </div>
      <Slider
        v-model="filters.ageRange"
        range
        :min="18"
        :max="30"
        :step="1"
        class="w-full social-emerald-slider"
      />
    </div>

    <!-- DISTANCE SLIDER -->
    <div class="flex flex-col gap-2.5">
      <div class="flex items-center justify-between text-xs">
        <span class="text-slate-300 font-medium">Distanță</span>
        <span class="font-semibold text-emerald-400 tabular-nums">
          {{ filters.maxDistanceKm }} km
        </span>
      </div>
      <Slider
        v-model="filters.maxDistanceKm"
        :min="1"
        :max="25"
        :step="1"
        class="w-full social-emerald-slider"
      />
    </div>

    <!-- FACULTY FILTER -->
    <div class="flex flex-col gap-2 pt-1 border-t border-white/[0.06]">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
        Facultate
      </span>
      <div class="flex flex-wrap gap-1.5">
        <button
          v-for="faculty in availableFaculties"
          :key="faculty"
          @click="filters.selectedFaculty = faculty"
          class="px-2.5 py-1 rounded-lg text-[11px] font-semibold border transition cursor-pointer"
          :class="
            filters.selectedFaculty === faculty
              ? 'bg-emerald-500 text-slate-950 border-emerald-400 shadow-[0_0_10px_rgba(16,185,129,0.25)]'
              : 'bg-slate-900/60 text-slate-300 border-slate-700/70 hover:border-emerald-500/40 hover:text-white'
          "
        >
          {{ faculty === 'ALL' ? 'Toate' : faculty }}
        </button>
      </div>
    </div>

    <!-- INTEREST TAGS -->
    <div class="flex flex-col gap-2 pt-1 border-t border-white/[0.06]">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-slate-400 flex items-center gap-1">
        <Sparkles :size="11" class="text-emerald-400" />
        Interese
      </span>
      <div class="flex flex-wrap gap-1.5">
        <button
          v-for="interest in availableInterests"
          :key="interest"
          @click="filters.selectedInterest = interest"
          class="px-2 py-1 rounded-md text-[10px] font-semibold border transition cursor-pointer"
          :class="
            filters.selectedInterest === interest
              ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/50'
              : 'bg-slate-900/50 text-slate-400 border-slate-800 hover:text-slate-200'
          "
        >
          {{ interest === 'ALL' ? 'Orice' : interest }}
        </button>
      </div>
    </div>

    <!-- UNIFIED EMERALD TOGGLES -->
    <div class="flex flex-col gap-3 pt-2 border-t border-white/[0.06]">
      <!-- Toggle 1: Verified students -->
      <button
        type="button"
        role="switch"
        :aria-checked="filters.verifiedOnly"
        @click="filters.verifiedOnly = !filters.verifiedOnly"
        class="w-full flex items-center justify-between gap-3 py-1 text-left cursor-pointer group"
      >
        <span class="text-xs font-medium text-slate-200 group-hover:text-white transition-colors">
          Doar studenți verificați
        </span>
        <span
          class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-all duration-200"
          :class="
            filters.verifiedOnly
              ? 'bg-emerald-500/25 border-emerald-500/60'
              : 'bg-slate-800 border-slate-700 group-hover:border-emerald-500/40'
          "
        >
          <span
            class="inline-block h-4 w-4 rounded-full transition-transform duration-200"
            :class="
              filters.verifiedOnly
                ? 'translate-x-5 bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.65)]'
                : 'translate-x-1 bg-slate-200'
            "
          />
        </span>
      </button>

      <!-- Toggle 2: Online right now (same emerald design system, no greyed-out look) -->
      <button
        type="button"
        role="switch"
        :aria-checked="filters.onlineOnly"
        @click="filters.onlineOnly = !filters.onlineOnly"
        class="w-full flex items-center justify-between gap-3 py-1 text-left cursor-pointer group"
      >
        <span class="text-xs font-medium text-slate-200 group-hover:text-white transition-colors">
          Activ acum (Online)
        </span>
        <span
          class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-all duration-200"
          :class="
            filters.onlineOnly
              ? 'bg-emerald-500/25 border-emerald-500/60'
              : 'bg-slate-800 border-slate-700 group-hover:border-emerald-500/40'
          "
        >
          <span
            class="inline-block h-4 w-4 rounded-full transition-transform duration-200"
            :class="
              filters.onlineOnly
                ? 'translate-x-5 bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.65)]'
                : 'translate-x-1 bg-slate-200'
            "
          />
        </span>
      </button>
    </div>

    <!-- LIVE RESULTS COUNTER -->
    <div class="pt-2 border-t border-white/[0.06] flex items-center justify-between text-[11px] text-slate-400">
      <span>Rezultate vizibile</span>
      <span class="font-bold text-emerald-400">{{ filteredProfiles.length }} studenți</span>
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
</style>