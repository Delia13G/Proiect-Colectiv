<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { X, Send, UserPlus, Loader2 } from 'lucide-vue-next';
import type { Talent } from '../../stores/useProStore';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { sanitizeSafeUrl } from '../../utils/url';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
const MAX_PITCH_LENGTH = 400;

const props = withDefaults(
  defineProps<{
    isOpen: boolean;
    target: Talent | null;
    isSubmitting?: boolean;
  }>(),
  {
    isSubmitting: false,
  }
);

const emit = defineEmits<{
  close: [];
  submit: [pitchMessage: string];
}>();

const generatedId = useId();
const titleId = `connect-modal-title-${generatedId}`;
const descId = `connect-modal-desc-${generatedId}`;
const textareaId = `connect-modal-pitch-${generatedId}`;

const pitchMessage = ref('');
const avatarFailed = ref(false);
const dialogRef = ref<HTMLElement | null>(null);
const textareaRef = ref<HTMLTextAreaElement | null>(null);

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const targetName = computed(() => props.target?.name?.trim() || 'Student');

const safeAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.target?.avatar, { allowBlob: true, allowRelative: true })
);

const hasValidAvatar = computed(() => Boolean(safeAvatarUrl.value) && !avatarFailed.value);
const avatarInitials = computed(() => getAvatarInitials(targetName.value, 2) || '?');
const avatarTone = computed(() => getAvatarTone(targetName.value));

const trimmedPitch = computed(() => pitchMessage.value.trim());
const canSubmit = computed(
  () => !props.isSubmitting && Boolean(props.target) && trimmedPitch.value.length > 0
);

watch(safeAvatarUrl, () => {
  avatarFailed.value = false;
});

const requestClose = () => {
  if (props.isSubmitting) return;
  emit('close');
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
    requestClose();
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
  () => props.isOpen,
  (open) => {
    if (open) {
      pitchMessage.value = '';
      avatarFailed.value = false;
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
        if (!isUnmounted) textareaRef.value?.focus();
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

const handleSubmit = () => {
  if (!canSubmit.value) return;
  emit('submit', trimmedPitch.value);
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
    <Transition name="modal">
      <div
        v-if="isOpen"
        class="fixed inset-0 z-[120] flex items-center justify-center bg-slate-950/80 backdrop-blur-sm p-4"
        @click.self="requestClose"
      >
        <div
          ref="dialogRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="descId"
          class="modal-card bg-slate-900 border border-slate-700/50 rounded-2xl w-full max-w-md shadow-2xl overflow-hidden flex flex-col"
        >
          <div class="px-6 py-4 border-b border-slate-800 flex items-center justify-between bg-slate-800/30">
            <div class="flex items-center gap-2">
              <UserPlus class="text-indigo-400" :size="20" aria-hidden="true" />
              <h2 :id="titleId" class="text-lg font-bold text-white">Send Connection Request</h2>
            </div>
            <button
              type="button"
              :disabled="isSubmitting"
              aria-label="Close connection modal"
              @click="requestClose"
              class="text-slate-400 hover:text-white p-1 rounded-lg hover:bg-slate-700 transition-colors outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <X :size="20" aria-hidden="true" />
            </button>
          </div>

          <form @submit.prevent="handleSubmit" class="flex flex-col">
            <div class="p-6">
              <p :id="descId" class="text-sm text-slate-300 mb-4">
                Send a short pitch to
                <strong class="text-white">{{ targetName }}</strong>
                to start a collaboration.
              </p>

              <div class="flex items-center gap-3 p-3 bg-slate-800/50 rounded-xl border border-white/5 mb-5">
                <div
                  class="w-10 h-10 rounded-full overflow-hidden border flex items-center justify-center text-xs font-bold shrink-0"
                  :class="
                    hasValidAvatar
                      ? 'bg-slate-800 border-white/10'
                      : `${avatarTone.surface} ${avatarTone.border}`
                  "
                >
                  <img
                    v-if="hasValidAvatar && safeAvatarUrl"
                    :src="safeAvatarUrl"
                    :alt="targetName"
                    decoding="async"
                    referrerpolicy="no-referrer"
                    draggable="false"
                    @error="avatarFailed = true"
                    class="w-full h-full object-cover"
                  />
                  <span v-else aria-hidden="true">{{ avatarInitials }}</span>
                </div>
                <div class="min-w-0">
                  <p class="text-sm font-bold text-white truncate">{{ targetName }}</p>
                  <p v-if="target?.role" class="text-xs text-indigo-400 font-medium truncate">
                    {{ target.role }}
                  </p>
                </div>
              </div>

              <div class="flex items-center justify-between mb-1.5">
                <label :for="textareaId" class="text-xs font-semibold text-slate-300">
                  Pitch message
                </label>
                <span class="text-[11px] text-slate-500 tabular-nums">
                  {{ pitchMessage.length }} / {{ MAX_PITCH_LENGTH }}
                </span>
              </div>

              <textarea
                :id="textareaId"
                ref="textareaRef"
                v-model="pitchMessage"
                rows="4"
                :maxlength="MAX_PITCH_LENGTH"
                :disabled="isSubmitting"
                required
                placeholder="Hi! I'm building a Quarkus & Vue project and noticed your experience. Would you like to collaborate?"
                class="w-full bg-slate-950/50 border border-slate-700 rounded-xl p-3 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/40 resize-none transition-colors disabled:opacity-60"
              />
            </div>

            <div class="px-6 py-4 border-t border-slate-800 flex justify-end gap-3 bg-slate-800/20">
              <button
                type="button"
                :disabled="isSubmitting"
                @click="requestClose"
                class="px-4 py-2 rounded-xl text-sm font-medium text-slate-300 hover:text-white hover:bg-slate-700 transition-colors outline-none focus-visible:ring-2 focus-visible:ring-slate-400 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
              >
                Cancel
              </button>

              <button
                type="submit"
                :disabled="!canSubmit"
                class="px-5 py-2 rounded-xl text-sm font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors shadow-[0_0_15px_rgba(79,70,229,0.3)] flex items-center gap-2 outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
              >
                <Loader2
                  v-if="isSubmitting"
                  :size="16"
                  class="motion-safe:animate-spin"
                  aria-hidden="true"
                />
                <Send v-else :size="16" aria-hidden="true" />
                <span>{{ isSubmitting ? 'Sending...' : 'Send Pitch' }}</span>
              </button>
            </div>
          </form>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.2s ease;
}
.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}
.modal-enter-active .modal-card,
.modal-leave-active .modal-card {
  transition: transform 0.24s cubic-bezier(0.25, 1, 0.5, 1);
}
.modal-enter-from .modal-card,
.modal-leave-to .modal-card {
  transform: scale(0.95) translateY(8px);
}

@media (prefers-reduced-motion: reduce) {
  .modal-enter-active,
  .modal-leave-active,
  .modal-enter-active .modal-card,
  .modal-leave-active .modal-card {
    transition: none;
  }
  .modal-enter-from .modal-card,
  .modal-leave-to .modal-card {
    transform: none;
  }
}
</style>