<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { Heart, MessageCircle, X, Sparkles } from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { sanitizeSafeUrl } from '../../utils/url';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const props = withDefaults(
  defineProps<{
    visible: boolean;
    currentUserImage?: string | null;
    currentUserName?: string;
    matchedUserImage?: string | null;
    matchedUserName: string;
  }>(),
  {
    currentUserImage: null,
    currentUserName: 'You',
    matchedUserImage: null,
  }
);

const emit = defineEmits<{
  'send-message': [];
  continue: [];
}>();

const generatedId = useId();
const titleId = `match-modal-title-${generatedId}`;
const descId = `match-modal-desc-${generatedId}`;

const dialogRef = ref<HTMLElement | null>(null);
const messageBtnRef = ref<HTMLButtonElement | null>(null);
const currentImgFailed = ref(false);
const matchedImgFailed = ref(false);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const displayMatchedName = computed(() => props.matchedUserName.trim() || 'your match');

const safeCurrentImage = computed(() =>
  sanitizeSafeUrl(props.currentUserImage, { allowBlob: true, allowRelative: true })
);
const safeMatchedImage = computed(() =>
  sanitizeSafeUrl(props.matchedUserImage, { allowBlob: true, allowRelative: true })
);

const hasValidCurrentImage = computed(
  () => Boolean(safeCurrentImage.value) && !currentImgFailed.value
);
const hasValidMatchedImage = computed(
  () => Boolean(safeMatchedImage.value) && !matchedImgFailed.value
);

watch(safeCurrentImage, () => {
  currentImgFailed.value = false;
});
watch(safeMatchedImage, () => {
  matchedImgFailed.value = false;
});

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
    emit('continue');
    return;
  }

  if (event.key === 'Tab' && dialogRef.value) {
    const focusables = Array.from(
      dialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !dialogRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !dialogRef.value.contains(active)) {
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
  () => props.visible,
  (open) => {
    if (open) {
      currentImgFailed.value = false;
      matchedImgFailed.value = false;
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
        if (!isUnmounted) messageBtnRef.value?.focus();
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
    <Transition name="match-modal">
      <div
        v-if="visible"
        class="fixed inset-0 z-[130] flex items-center justify-center p-5 bg-slate-950/85 backdrop-blur-md"
        @click.self="emit('continue')"
      >
        <div
          ref="dialogRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="descId"
          class="match-card relative w-full max-w-[440px] px-7 py-10 rounded-[28px] border border-white/15 bg-gradient-to-br from-[#211323] to-[#101222] text-center text-white shadow-[0_0_60px_rgba(225,29,72,0.2)]"
        >
          <button
            type="button"
            aria-label="Close match dialog"
            @click="emit('continue')"
            class="absolute top-4 right-4 p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
          >
            <X :size="20" aria-hidden="true" />
          </button>

          <Sparkles class="mx-auto mb-3 text-rose-300" :size="34" aria-hidden="true" />

          <h2 :id="titleId" class="text-3xl font-black tracking-widest text-rose-500">
            IT'S A MATCH!
          </h2>

          <p :id="descId" class="mt-3 mb-7 text-xs text-slate-300">
            You and <strong class="text-white">{{ displayMatchedName }}</strong> liked each other.
          </p>

          <div class="relative my-6 flex items-center justify-center">
            <div
              class="h-28 w-28 sm:h-32 sm:w-32 -rotate-6 rounded-full overflow-hidden border-4 border-rose-500 shadow-[0_0_25px_rgba(225,29,72,0.3)] flex items-center justify-center text-2xl font-extrabold"
              :class="hasValidCurrentImage ? 'bg-slate-800' : getAvatarTone(currentUserName).surface"
            >
              <img
                v-if="hasValidCurrentImage && safeCurrentImage"
                :src="safeCurrentImage"
                alt="Your profile"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="currentImgFailed = true"
                class="w-full h-full object-cover"
              />
              <span v-else aria-hidden="true">{{ getAvatarInitials(currentUserName, 2) || 'U' }}</span>
            </div>

            <div
              aria-hidden="true"
              class="absolute z-10 flex h-14 w-14 items-center justify-center rounded-full bg-rose-600 text-white shadow-[0_0_25px_rgba(225,29,72,0.7)]"
            >
              <Heart :size="28" fill="currentColor" />
            </div>

            <div
              class="-ml-4 h-28 w-28 sm:h-32 sm:w-32 rotate-6 rounded-full overflow-hidden border-4 border-rose-500 shadow-[0_0_25px_rgba(225,29,72,0.3)] flex items-center justify-center text-2xl font-extrabold"
              :class="hasValidMatchedImage ? 'bg-slate-800' : getAvatarTone(displayMatchedName).surface"
            >
              <img
                v-if="hasValidMatchedImage && safeMatchedImage"
                :src="safeMatchedImage"
                :alt="displayMatchedName"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="matchedImgFailed = true"
                class="w-full h-full object-cover"
              />
              <span v-else aria-hidden="true">
                {{ getAvatarInitials(displayMatchedName, 2) || '?' }}
              </span>
            </div>
          </div>

          <p class="my-6 text-xs text-slate-300">
            Maybe this is the beginning of something special.
          </p>

          <button
            ref="messageBtnRef"
            type="button"
            @click="emit('send-message')"
            class="flex w-full items-center justify-center gap-2 py-3.5 px-4 rounded-xl bg-rose-600 hover:bg-rose-500 text-sm font-bold text-white shadow-lg shadow-rose-600/25 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-300"
          >
            <MessageCircle :size="19" aria-hidden="true" />
            <span>Send a Message</span>
          </button>

          <button
            type="button"
            @click="emit('continue')"
            class="mt-3 w-full py-3 px-4 rounded-xl border border-white/15 bg-transparent hover:bg-white/[0.07] text-sm font-semibold text-slate-200 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
          >
            Keep Discovering
          </button>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.match-modal-enter-active,
.match-modal-leave-active {
  transition: opacity 0.2s ease;
}
.match-modal-enter-from,
.match-modal-leave-to {
  opacity: 0;
}
.match-modal-enter-active .match-card,
.match-modal-leave-active .match-card {
  transition: transform 0.25s cubic-bezier(0.25, 1, 0.5, 1);
}
.match-modal-enter-from .match-card,
.match-modal-leave-to .match-card {
  transform: scale(0.9);
}

@media (prefers-reduced-motion: reduce) {
  .match-modal-enter-active,
  .match-modal-leave-active,
  .match-modal-enter-active .match-card,
  .match-modal-leave-active .match-card {
    transition: none;
  }
  .match-modal-enter-from .match-card,
  .match-modal-leave-to .match-card {
    transform: none;
  }
}
</style>