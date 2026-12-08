<!-- src/components/ui/AppTooltip.vue -->
<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted } from 'vue';

export type TooltipAlign = 'center' | 'left' | 'right';
export type TooltipPlacement = 'top' | 'bottom';

export interface AppTooltipProps {
  text: string;
  shortcut?: string;
  align?: TooltipAlign;
  placement?: TooltipPlacement;
  disabled?: boolean;
}

const HOVER_DELAY_MS = 300;
const FOCUS_DELAY_MS = 150;
const TOOLTIP_GAP_PX = 8;
const VIEWPORT_MARGIN_PX = 8;

const props = withDefaults(defineProps<AppTooltipProps>(), {
  shortcut: '',
  align: 'center',
  placement: 'bottom',
  disabled: false,
});

const triggerRef = ref<HTMLElement | null>(null);
const tooltipRef = ref<HTMLElement | null>(null);

const isHovered = ref(false);
const isFocusVisible = ref(false);
const isOpen = ref(false);
const isPositioned = ref(false);
const resolvedPlacement = ref<TooltipPlacement>(props.placement);
const coords = ref({ top: 0, left: 0 });

let openTimer: ReturnType<typeof setTimeout> | null = null;
let revealRafId: number | null = null;
let listenersAttached = false;
let isUnmounted = false;

const normalizedText = computed(() => props.text.trim());
const normalizedShortcut = computed(() => props.shortcut.trim());
const canShow = computed(() => !props.disabled && normalizedText.value.length > 0);

const clearTimers = () => {
  if (openTimer !== null) {
    clearTimeout(openTimer);
    openTimer = null;
  }
  if (revealRafId !== null && typeof window !== 'undefined') {
    window.cancelAnimationFrame(revealRafId);
    revealRafId = null;
  }
};

const detachWindowListeners = () => {
  if (!listenersAttached || typeof window === 'undefined') return;
  listenersAttached = false;
  window.removeEventListener('keydown', onWindowKeyDown);
  window.removeEventListener('scroll', onViewportChange, true);
  window.removeEventListener('resize', onViewportChange);
};

const attachWindowListeners = () => {
  if (listenersAttached || typeof window === 'undefined') return;
  listenersAttached = true;
  window.addEventListener('keydown', onWindowKeyDown);
  window.addEventListener('scroll', onViewportChange, true);
  window.addEventListener('resize', onViewportChange);
};

const closeTooltip = () => {
  clearTimers();
  isOpen.value = false;
  isPositioned.value = false;
  detachWindowListeners();
};

const updatePosition = () => {
  if (isUnmounted || !isOpen.value || typeof window === 'undefined') return;
  const wrapper = triggerRef.value;
  const tip = tooltipRef.value;
  if (!wrapper || !tip) return;

  const anchor =
    wrapper.firstElementChild instanceof HTMLElement ? wrapper.firstElementChild : wrapper;
  const anchorRect = anchor.getBoundingClientRect();
  if (anchorRect.width === 0 && anchorRect.height === 0) {
    closeTooltip();
    return;
  }

  const tipRect = tip.getBoundingClientRect();
  const vw = window.innerWidth;
  const vh = window.innerHeight;

  let nextPlacement: TooltipPlacement = props.placement;
  const spaceAbove = anchorRect.top - VIEWPORT_MARGIN_PX;
  const spaceBelow = vh - anchorRect.bottom - VIEWPORT_MARGIN_PX;

  if (
    nextPlacement === 'top' &&
    spaceAbove < tipRect.height + TOOLTIP_GAP_PX &&
    spaceBelow > spaceAbove
  ) {
    nextPlacement = 'bottom';
  } else if (
    nextPlacement === 'bottom' &&
    spaceBelow < tipRect.height + TOOLTIP_GAP_PX &&
    spaceAbove > spaceBelow
  ) {
    nextPlacement = 'top';
  }

  const rawTop =
    nextPlacement === 'top'
      ? anchorRect.top - tipRect.height - TOOLTIP_GAP_PX
      : anchorRect.bottom + TOOLTIP_GAP_PX;

  let rawLeft: number;
  if (props.align === 'left') {
    rawLeft = anchorRect.left;
  } else if (props.align === 'right') {
    rawLeft = anchorRect.right - tipRect.width;
  } else {
    rawLeft = anchorRect.left + (anchorRect.width - tipRect.width) / 2;
  }

  const top = Math.max(
    VIEWPORT_MARGIN_PX,
    Math.min(rawTop, vh - tipRect.height - VIEWPORT_MARGIN_PX)
  );
  const left = Math.max(
    VIEWPORT_MARGIN_PX,
    Math.min(rawLeft, vw - tipRect.width - VIEWPORT_MARGIN_PX)
  );

  resolvedPlacement.value = nextPlacement;
  coords.value = { top: Math.round(top), left: Math.round(left) };
};

const openTooltip = () => {
  if (isUnmounted || !canShow.value) return;
  if (isOpen.value) {
    updatePosition();
    return;
  }

  isPositioned.value = false;
  isOpen.value = true;
  attachWindowListeners();

  nextTick(() => {
    if (isUnmounted || !isOpen.value) return;
    updatePosition();
    if (!isOpen.value) return;

    if (typeof window !== 'undefined') {
      revealRafId = window.requestAnimationFrame(() => {
        revealRafId = null;
        if (!isUnmounted && isOpen.value) {
          isPositioned.value = true;
        }
      });
    } else {
      isPositioned.value = true;
    }
  });
};

const scheduleOpen = (delayMs: number) => {
  if (!canShow.value) return;
  if (isOpen.value) {
    updatePosition();
    return;
  }
  clearTimers();
  openTimer = setTimeout(() => {
    openTimer = null;
    if (isHovered.value || isFocusVisible.value) {
      openTooltip();
    }
  }, delayMs);
};

const onPointerEnter = (event: PointerEvent) => {
  if (event.pointerType === 'touch' || !canShow.value) return;
  isHovered.value = true;
  scheduleOpen(HOVER_DELAY_MS);
};

const onPointerLeave = (event: PointerEvent) => {
  if (event.pointerType === 'touch') return;
  isHovered.value = false;
  if (!isFocusVisible.value) {
    closeTooltip();
  }
};

const onFocusIn = (event: FocusEvent) => {
  if (!canShow.value) return;
  const target = event.target instanceof HTMLElement ? event.target : null;
  if (target?.matches?.(':focus-visible')) {
    isFocusVisible.value = true;
    scheduleOpen(FOCUS_DELAY_MS);
  }
};

const onFocusOut = (event: FocusEvent) => {
  const nextTarget = event.relatedTarget as Node | null;
  if (nextTarget && triggerRef.value?.contains(nextTarget)) return;
  isFocusVisible.value = false;
  if (!isHovered.value) {
    closeTooltip();
  }
};

const onWindowKeyDown = (event: KeyboardEvent) => {
  if (event.isComposing || event.key === 'Process') return;
  if (event.key === 'Escape') {
    isFocusVisible.value = false;
    closeTooltip();
  }
};

const onViewportChange = () => {
  closeTooltip();
};

watch(canShow, (allowed) => {
  if (!allowed) {
    isHovered.value = false;
    isFocusVisible.value = false;
    closeTooltip();
  }
});

watch(
  [normalizedText, normalizedShortcut, () => props.placement, () => props.align],
  () => {
    if (isOpen.value) {
      nextTick(updatePosition);
    }
  }
);

const tooltipStyle = computed(() => ({
  top: `${coords.value.top}px`,
  left: `${coords.value.left}px`,
}));

const visibilityClass = computed(() => {
  if (!isPositioned.value) {
    const offset = resolvedPlacement.value === 'top' ? 'translate-y-0.5' : '-translate-y-0.5';
    return `opacity-0 ${offset}`;
  }
  return 'opacity-100 translate-y-0';
});

onUnmounted(() => {
  isUnmounted = true;
  closeTooltip();
});
</script>

<template>
  <div
    ref="triggerRef"
    class="relative"
    @pointerenter="onPointerEnter"
    @pointerleave="onPointerLeave"
    @focusin="onFocusIn"
    @focusout="onFocusOut"
  >
    <slot />

    <Teleport to="body">
      <span
        v-if="isOpen && canShow"
        ref="tooltipRef"
        aria-hidden="true"
        :style="tooltipStyle"
        class="pointer-events-none fixed z-[200] flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-slate-950/95 border border-white/10 px-2.5 py-1 text-[11px] font-medium text-slate-200 shadow-lg transition-[opacity,transform] duration-150 motion-reduce:transition-none motion-reduce:transform-none"
        :class="visibilityClass"
      >
        <span>{{ normalizedText }}</span>
        <kbd
          v-if="normalizedShortcut"
          class="px-1 py-0.5 text-[10px] font-mono leading-none rounded bg-slate-800 text-slate-400 border border-white/10"
        >
          {{ normalizedShortcut }}
        </kbd>
      </span>
    </Teleport>
  </div>
</template>