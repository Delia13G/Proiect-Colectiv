<!-- frontend/src/components/profile/ProfileLensSwitcher.vue -->
<script setup lang="ts">
import {
  ref,
  computed,
  watch,
  nextTick,
  onMounted,
  onUnmounted,
  type Component,
} from 'vue';
import { Briefcase, Users, Flame, PauseCircle } from 'lucide-vue-next';
import type { ChatLens } from '../../types/chat';

export interface ProfileLensSwitcherProps {
  modelValue: ChatLens;
  activeStates: Record<ChatLens, boolean>;
  dirtySections?: Partial<Record<ChatLens, boolean>>;
  errorCounts?: Partial<Record<ChatLens, number>>;
  panelId?: string;
  idPrefix?: string;
  disabled?: boolean;
}

let instanceSeq = 0;

const props = withDefaults(defineProps<ProfileLensSwitcherProps>(), {
  dirtySections: () => ({}),
  errorCounts: () => ({}),
  panelId: undefined,
  idPrefix: undefined,
  disabled: false,
});

const emit = defineEmits<{
  'update:modelValue': [lens: ChatLens];
}>();

interface LensTabConfig {
  readonly id: ChatLens;
  readonly label: string;
  readonly caption: string;
  readonly icon: Component;
  readonly activeTextClass: string;
  readonly focusRingClass: string;
  readonly pillClass: string;
  readonly dirtyDotClass: string;
}

const LENS_TABS: readonly LensTabConfig[] = [
  {
    id: 'PRO',
    label: 'PRO',
    caption: 'Projects & Career',
    icon: Briefcase,
    activeTextClass: 'text-indigo-300',
    focusRingClass: 'focus-visible:ring-indigo-400',
    pillClass:
      'bg-indigo-500/15 border border-indigo-400/40 shadow-[0_0_20px_rgba(99,102,241,0.28)]',
    dirtyDotClass: 'bg-indigo-400',
  },
  {
    id: 'SOCIAL',
    label: 'SOCIAL',
    caption: 'Friends & Clubs',
    icon: Users,
    activeTextClass: 'text-emerald-300',
    focusRingClass: 'focus-visible:ring-emerald-400',
    pillClass:
      'bg-emerald-500/15 border border-emerald-400/40 shadow-[0_0_20px_rgba(16,185,129,0.28)]',
    dirtyDotClass: 'bg-emerald-400',
  },
  {
    id: 'DATE',
    label: 'DATE',
    caption: 'Matches & Prompts',
    icon: Flame,
    activeTextClass: 'text-rose-300',
    focusRingClass: 'focus-visible:ring-rose-400',
    pillClass:
      'bg-rose-500/15 border border-rose-400/40 shadow-[0_0_20px_rgba(244,63,94,0.28)]',
    dirtyDotClass: 'bg-rose-400',
  },
] as const;

const instanceId = ++instanceSeq;
const resolvedPrefix = computed(() => props.idPrefix || `profile-lens-${instanceId}`);

// Normalizare defensivă pentru a garanta că roving tabindex nu rămâne niciodată blocat
const activeLens = computed<ChatLens>(() =>
  LENS_TABS.some((t) => t.id === props.modelValue) ? props.modelValue : 'PRO'
);

const activeTabConfig = computed<LensTabConfig>(
  () => LENS_TABS.find((t) => t.id === activeLens.value) ?? LENS_TABS[0]!
);

const tablistRef = ref<HTMLElement | null>(null);
const tabButtonRefs = new Map<ChatLens, HTMLButtonElement>();
const isPillTransitionEnabled = ref(false);
const pillMetrics = ref({ x: 0, y: 0, width: 0, height: 0, visible: false });

let isUnmounted = false;
let measureRafId: number | null = null;
let enableTransitionRafA: number | null = null;
let enableTransitionRafB: number | null = null;
let resizeObserver: ResizeObserver | null = null;
let usingWindowResize = false;

const getTabId = (lens: ChatLens) => `${resolvedPrefix.value}-tab-${lens.toLowerCase()}`;

const setTabRef = (lens: ChatLens, el: unknown) => {
  if (el instanceof HTMLButtonElement) tabButtonRefs.set(lens, el);
  else tabButtonRefs.delete(lens);
};

const cancelTransitionEnable = () => {
  if (typeof window === 'undefined') return;
  if (enableTransitionRafA !== null) {
    window.cancelAnimationFrame(enableTransitionRafA);
    enableTransitionRafA = null;
  }
  if (enableTransitionRafB !== null) {
    window.cancelAnimationFrame(enableTransitionRafB);
    enableTransitionRafB = null;
  }
};

const enableTransitionAfterCommit = () => {
  if (typeof window === 'undefined') return;
  cancelTransitionEnable();
  // Double-rAF garantează că frame-ul fără tranziție a fost pictat înainte de reactivare
  enableTransitionRafA = window.requestAnimationFrame(() => {
    enableTransitionRafA = null;
    if (isUnmounted) return;
    enableTransitionRafB = window.requestAnimationFrame(() => {
      enableTransitionRafB = null;
      if (!isUnmounted && pillMetrics.value.visible) {
        isPillTransitionEnabled.value = true;
      }
    });
  });
};

const pillStyle = computed(() => ({
  transform: `translate3d(${pillMetrics.value.x}px, ${pillMetrics.value.y}px, 0)`,
  width: `${pillMetrics.value.width}px`,
  height: `${pillMetrics.value.height}px`,
  opacity: pillMetrics.value.visible ? 1 : 0,
}));

const measurePillNow = (animate: boolean) => {
  if (isUnmounted) return;

  const btn = tabButtonRefs.get(activeLens.value);
  if (!btn || btn.offsetWidth === 0 || btn.offsetHeight === 0) {
    cancelTransitionEnable();
    isPillTransitionEnabled.value = false;
    if (pillMetrics.value.visible) {
      pillMetrics.value = { ...pillMetrics.value, visible: false };
    }
    return;
  }

  const nextX = btn.offsetLeft;
  const nextY = btn.offsetTop;
  const nextWidth = btn.offsetWidth;
  const nextHeight = btn.offsetHeight;
  const prev = pillMetrics.value;

  const unchanged =
    prev.visible &&
    prev.x === nextX &&
    prev.y === nextY &&
    prev.width === nextWidth &&
    prev.height === nextHeight;

  if (unchanged) return;

  const shouldAnimate = animate && prev.visible;
  if (!shouldAnimate) {
    isPillTransitionEnabled.value = false;
  } else {
    cancelTransitionEnable();
    isPillTransitionEnabled.value = true;
  }

  pillMetrics.value = {
    x: nextX,
    y: nextY,
    width: nextWidth,
    height: nextHeight,
    visible: true,
  };

  if (!shouldAnimate) {
    enableTransitionAfterCommit();
  }
};

const scheduleMeasure = (animate: boolean) => {
  if (isUnmounted) return;
  if (typeof window === 'undefined') {
    measurePillNow(animate);
    return;
  }
  if (measureRafId !== null) {
    window.cancelAnimationFrame(measureRafId);
  }
  measureRafId = window.requestAnimationFrame(() => {
    measureRafId = null;
    measurePillNow(animate);
  });
};

const handleWindowResize = () => scheduleMeasure(false);

watch(activeLens, () => {
  nextTick(() => scheduleMeasure(true));
});

const selectLens = (lens: ChatLens, focusTab = false) => {
  if (props.disabled) return;
  if (activeLens.value !== lens) {
    emit('update:modelValue', lens);
  }
  if (focusTab) {
    nextTick(() => {
      if (!isUnmounted) tabButtonRefs.get(lens)?.focus();
    });
  }
};

const handleTabKeyDown = (event: KeyboardEvent) => {
  if (props.disabled) return;
  const currentIdx = LENS_TABS.findIndex((t) => t.id === activeLens.value);
  if (currentIdx === -1) return;

  if (event.key === 'ArrowRight') {
    event.preventDefault();
    const next = LENS_TABS[(currentIdx + 1) % LENS_TABS.length]!;
    selectLens(next.id, true);
  } else if (event.key === 'ArrowLeft') {
    event.preventDefault();
    const prev = LENS_TABS[(currentIdx - 1 + LENS_TABS.length) % LENS_TABS.length]!;
    selectLens(prev.id, true);
  } else if (event.key === 'Home') {
    event.preventDefault();
    selectLens(LENS_TABS[0]!.id, true);
  } else if (event.key === 'End') {
    event.preventDefault();
    selectLens(LENS_TABS[LENS_TABS.length - 1]!.id, true);
  }
};

const getErrorCount = (lens: ChatLens): number => {
  const raw = props.errorCounts[lens] ?? 0;
  return Number.isFinite(raw) && raw > 0 ? Math.floor(raw) : 0;
};

const formatErrorCount = (count: number): string => (count > 99 ? '99+' : String(count));
const isLensDirty = (lens: ChatLens): boolean => Boolean(props.dirtySections[lens]);
const isLensPaused = (lens: ChatLens): boolean => !props.activeStates[lens];

const getTabAriaLabel = (tab: LensTabConfig): string => {
  const parts = [`${tab.label} profile`];
  if (isLensPaused(tab.id)) parts.push('paused');
  const errCount = getErrorCount(tab.id);
  if (errCount > 0) parts.push(`${errCount} validation ${errCount === 1 ? 'error' : 'errors'}`);
  if (isLensDirty(tab.id)) parts.push('unsaved changes');
  return parts.join(', ');
};

const focusActiveTab = () => {
  tabButtonRefs.get(activeLens.value)?.focus();
};

const recalculate = () => {
  nextTick(() => scheduleMeasure(false));
};

defineExpose({ focusActiveTab, recalculate });

onMounted(() => {
  if (typeof ResizeObserver !== 'undefined' && tablistRef.value) {
    resizeObserver = new ResizeObserver(() => scheduleMeasure(false));
    resizeObserver.observe(tablistRef.value);
  } else if (typeof window !== 'undefined') {
    usingWindowResize = true;
    window.addEventListener('resize', handleWindowResize);
  }

  nextTick(() => measurePillNow(false));

  if (typeof document !== 'undefined' && 'fonts' in document) {
    document.fonts.ready.then(() => {
      if (!isUnmounted) scheduleMeasure(false);
    });
  }
});

onUnmounted(() => {
  isUnmounted = true;
  tabButtonRefs.clear();
  cancelTransitionEnable();

  if (measureRafId !== null && typeof window !== 'undefined') {
    window.cancelAnimationFrame(measureRafId);
    measureRafId = null;
  }
  if (usingWindowResize && typeof window !== 'undefined') {
    window.removeEventListener('resize', handleWindowResize);
    usingWindowResize = false;
  }
  if (resizeObserver) {
    resizeObserver.disconnect();
    resizeObserver = null;
  }
});
</script>

<template>
  <div
    ref="tablistRef"
    role="tablist"
    aria-orientation="horizontal"
    aria-label="Lens profile editor switcher"
    class="relative grid grid-cols-3 gap-1.5 p-1.5 rounded-2xl bg-slate-950/80 border border-white/10 shadow-xl select-none"
  >
    <!-- Sliding Pill (GPU translate3d, snap instant pe resize, animație doar la switch) -->
    <div
      aria-hidden="true"
      class="pointer-events-none absolute top-0 left-0 rounded-xl backdrop-blur-md ease-[cubic-bezier(0.25,1,0.5,1)] will-change-transform motion-reduce:transition-none"
      :style="pillStyle"
      :class="[
        activeTabConfig.pillClass,
        isPillTransitionEnabled
          ? 'transition-[transform,background-color,border-color,box-shadow,opacity] duration-300'
          : 'transition-none',
      ]"
    />

    <button
      v-for="tab in LENS_TABS"
      :id="getTabId(tab.id)"
      :key="tab.id"
      :ref="(el) => setTabRef(tab.id, el)"
      type="button"
      role="tab"
      :disabled="disabled"
      :aria-selected="activeLens === tab.id"
      :aria-controls="activeLens === tab.id ? panelId : undefined"
      :aria-label="getTabAriaLabel(tab)"
      :tabindex="activeLens === tab.id ? 0 : -1"
      @click="selectLens(tab.id)"
      @keydown="handleTabKeyDown"
      class="relative z-10 flex flex-col sm:flex-row items-center justify-center gap-1 sm:gap-2 px-2 sm:px-3 py-2.5 rounded-xl transition-[color,opacity,transform] duration-200 active:scale-[0.98] motion-reduce:transition-none motion-reduce:transform-none cursor-pointer outline-none focus-visible:ring-2 disabled:opacity-50 disabled:cursor-not-allowed"
      :class="[
        tab.focusRingClass,
        activeLens === tab.id
          ? tab.activeTextClass
          : isLensPaused(tab.id)
            ? 'text-slate-500 hover:text-slate-300'
            : 'text-slate-400 hover:text-slate-200',
      ]"
    >
      <component :is="tab.icon" :size="16" class="shrink-0" aria-hidden="true" />

      <div class="flex flex-col items-center sm:items-start min-w-0">
        <div class="flex items-center gap-1.5">
          <span class="text-xs font-extrabold tracking-wider">{{ tab.label }}</span>

          <!-- Indicator erori validare pe tab -->
          <span
            v-if="getErrorCount(tab.id) > 0"
            aria-hidden="true"
            class="min-w-[16px] h-4 px-1 rounded-full bg-rose-500 text-white text-[9px] font-bold leading-none tabular-nums flex items-center justify-center shadow-sm"
          >
            {{ formatErrorCount(getErrorCount(tab.id)) }}
          </span>

          <!-- Punct discret pentru modificări nesalvate -->
          <span
            v-else-if="isLensDirty(tab.id)"
            aria-hidden="true"
            class="w-1.5 h-1.5 rounded-full shrink-0"
            :class="tab.dirtyDotClass"
          />

          <!-- Iconiță discretă dacă lentila e pe Pauză -->
          <PauseCircle
            v-if="isLensPaused(tab.id)"
            :size="12"
            class="text-slate-400 shrink-0"
            aria-hidden="true"
          />
        </div>

        <span
          class="hidden md:inline text-[10px] font-medium truncate transition-colors duration-200"
          :class="activeLens === tab.id ? 'text-slate-300' : 'text-slate-400'"
        >
          {{ isLensPaused(tab.id) ? 'Paused' : tab.caption }}
        </span>
      </div>
    </button>
  </div>
</template>