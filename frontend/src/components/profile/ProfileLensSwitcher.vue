<!-- frontend/src/components/profile/ProfileLensSwitcher.vue -->
<script setup lang="ts">
import {
  ref,
  computed,
  watch,
  nextTick,
  onMounted,
  onUnmounted,
  useId,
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

const generatedId = useId();
const resolvedPrefix = computed(() => props.idPrefix || `profile-lens-${generatedId}`);

const activeLens = computed<ChatLens>(() =>
  LENS_TABS.some((t) => t.id === props.modelValue) ? props.modelValue : 'PRO'
);

const activeTabConfig = computed<LensTabConfig>(
  () => LENS_TABS.find((t) => t.id === activeLens.value) ?? LENS_TABS[0]!
);

const getTabId = (lens: ChatLens) => `${resolvedPrefix.value}-tab-${lens.toLowerCase()}`;
const activeTabId = computed(() => getTabId(activeLens.value));

const renderedTabs = computed(() =>
  LENS_TABS.map((tab) => {
    const isActive = activeLens.value === tab.id;
    const isPaused = !props.activeStates[tab.id];
    const isDirty = Boolean(props.dirtySections[tab.id]);
    const rawError = props.errorCounts[tab.id] ?? 0;
    const errorCount = Number.isFinite(rawError) && rawError > 0 ? Math.floor(rawError) : 0;
    const errorBadge = errorCount > 99 ? '99+' : String(errorCount);

    const ariaParts = [`${tab.label} profile`];
    if (isPaused) ariaParts.push('paused');
    if (errorCount > 0) {
      ariaParts.push(`${errorCount} validation ${errorCount === 1 ? 'error' : 'errors'}`);
    }
    if (isDirty) ariaParts.push('unsaved changes');

    return {
      ...tab,
      tabId: getTabId(tab.id),
      isActive,
      isPaused,
      isDirty,
      errorCount,
      errorBadge,
      ariaLabel: ariaParts.join(', '),
    };
  })
);

const tablistRef = ref<HTMLElement | null>(null);
const tabButtonRefs = new Map<ChatLens, HTMLButtonElement>();
const isPillTransitionEnabled = ref(false);
const pillMetrics = ref({ x: 0, y: 0, width: 0, height: 0, visible: false });

let isUnmounted = false;
let lastMeasuredLens: ChatLens | null = null;
let measureRafId: number | null = null;
let enableTransitionRafA: number | null = null;
let enableTransitionRafB: number | null = null;
let resizeObserver: ResizeObserver | null = null;
let usingWindowResize = false;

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

const measurePillNow = () => {
  if (isUnmounted) return;

  const currentLens = activeLens.value;
  const btn = tabButtonRefs.get(currentLens);
  if (!btn || btn.offsetWidth === 0 || btn.offsetHeight === 0) {
    cancelTransitionEnable();
    isPillTransitionEnabled.value = false;
    lastMeasuredLens = null;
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
  const lensChanged = lastMeasuredLens !== null && lastMeasuredLens !== currentLens;

  const unchanged =
    prev.visible &&
    prev.x === nextX &&
    prev.y === nextY &&
    prev.width === nextWidth &&
    prev.height === nextHeight;

  lastMeasuredLens = currentLens;

  if (unchanged) return;

  const shouldAnimate = lensChanged && prev.visible;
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

const scheduleMeasure = () => {
  if (isUnmounted) return;
  if (typeof window === 'undefined') {
    measurePillNow();
    return;
  }
  if (measureRafId !== null) {
    window.cancelAnimationFrame(measureRafId);
  }
  measureRafId = window.requestAnimationFrame(() => {
    measureRafId = null;
    measurePillNow();
  });
};

const handleWindowResize = () => scheduleMeasure();

watch(activeLens, () => {
  nextTick(scheduleMeasure);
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
  if (
    props.disabled ||
    event.altKey ||
    event.ctrlKey ||
    event.metaKey ||
    event.shiftKey
  ) {
    return;
  }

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

const focusActiveTab = () => {
  tabButtonRefs.get(activeLens.value)?.focus();
};

const recalculate = () => {
  nextTick(scheduleMeasure);
};

defineExpose({ focusActiveTab, recalculate, activeTabId });

onMounted(() => {
  if (typeof ResizeObserver !== 'undefined' && tablistRef.value) {
    resizeObserver = new ResizeObserver(scheduleMeasure);
    resizeObserver.observe(tablistRef.value);
  } else if (typeof window !== 'undefined') {
    usingWindowResize = true;
    window.addEventListener('resize', handleWindowResize);
  }

  nextTick(measurePillNow);

  if (typeof document !== 'undefined' && 'fonts' in document) {
    void document.fonts.ready
      .then(() => {
        if (!isUnmounted) scheduleMeasure();
      })
      .catch(() => {});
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
      v-for="tab in renderedTabs"
      :id="tab.tabId"
      :key="tab.id"
      :ref="(el) => setTabRef(tab.id, el)"
      type="button"
      role="tab"
      :disabled="disabled"
      :aria-selected="tab.isActive"
      :aria-controls="tab.isActive ? panelId : undefined"
      :aria-label="tab.ariaLabel"
      :tabindex="tab.isActive ? 0 : -1"
      @click="selectLens(tab.id)"
      @keydown="handleTabKeyDown"
      class="relative z-10 min-w-0 flex flex-col sm:flex-row items-center justify-center gap-1 sm:gap-2 px-2 sm:px-3 py-2.5 rounded-xl transition-[color,opacity,transform] duration-200 enabled:active:scale-[0.98] motion-reduce:transition-none motion-reduce:transform-none cursor-pointer outline-none focus-visible:ring-2 disabled:opacity-50 disabled:cursor-not-allowed"
      :class="[
        tab.focusRingClass,
        tab.isActive
          ? tab.activeTextClass
          : tab.isPaused
            ? 'text-slate-500 hover:text-slate-300'
            : 'text-slate-400 hover:text-slate-200',
      ]"
    >
      <component :is="tab.icon" :size="16" class="shrink-0" aria-hidden="true" />

      <div class="flex flex-col items-center sm:items-start min-w-0 max-w-full">
        <div class="flex items-center gap-1.5 max-w-full">
          <span class="text-xs font-extrabold tracking-wider">{{ tab.label }}</span>

          <span
            v-if="tab.errorCount > 0"
            aria-hidden="true"
            class="min-w-[16px] h-4 px-1 rounded-full bg-rose-500 text-white text-[9px] font-bold leading-none tabular-nums flex items-center justify-center shadow-sm"
          >
            {{ tab.errorBadge }}
          </span>

          <span
            v-else-if="tab.isDirty"
            aria-hidden="true"
            class="w-1.5 h-1.5 rounded-full shrink-0"
            :class="tab.dirtyDotClass"
          />

          <PauseCircle
            v-if="tab.isPaused"
            :size="12"
            class="text-slate-400 shrink-0"
            aria-hidden="true"
          />
        </div>

        <span
          class="hidden md:block max-w-full text-[10px] font-medium truncate transition-colors duration-200 motion-reduce:transition-none"
          :class="tab.isActive ? 'text-slate-300' : 'text-slate-400'"
        >
          {{ tab.isPaused ? 'Paused' : tab.caption }}
        </span>
      </div>
    </button>
  </div>
</template>