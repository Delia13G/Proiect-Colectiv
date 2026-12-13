<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { storeToRefs } from 'pinia';
import {
  Sparkles,
  X,
  Check,
  CheckCircle2,
  Send,
  AlertCircle,
  RotateCcw,
} from 'lucide-vue-next';
import { useDailyQuestionStore } from '../../stores/useDailyQuestionStore';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { getLensTheme, type AppLens } from '../../utils/lensTheme';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const LENS_LABELS: Readonly<Record<AppLens, string>> = {
  PRO: 'Pro Daily Question',
  SOCIAL: 'Social Daily Question',
  DATE: 'Date Daily Question',
};

const dailyStore = useDailyQuestionStore();
const {
  isModalOpen,
  modalLens,
  activeQuestion,
  isActiveLoading,
  isActiveSubmitting,
  activeError,
} = storeToRefs(dailyStore);

const generatedId = useId();
const titleId = `daily-q-title-${generatedId}`;
const descId = `daily-q-desc-${generatedId}`;

const dialogRef = ref<HTMLElement | null>(null);
const closeBtnRef = ref<HTMLButtonElement | null>(null);

const selectedOptionId = ref<string | null>(null);
const textAnswer = ref('');

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const theme = computed(() => getLensTheme(modalLens.value));
const lensLabel = computed(() => LENS_LABELS[modalLens.value]);
const isAnswered = computed(() => Boolean(activeQuestion.value?.userAnswer));
const maxTextLength = computed(() => activeQuestion.value?.maxLength ?? 240);
const trimmedText = computed(() => textAnswer.value.trim());

const canSubmit = computed(() => {
  const q = activeQuestion.value;
  if (!q || isAnswered.value || isActiveSubmitting.value) return false;
  if (q.type === 'multiple_choice') {
    return Boolean(selectedOptionId.value);
  }
  return trimmedText.value.length > 0 && trimmedText.value.length <= maxTextLength.value;
});

const getOptionPercentage = (votesCount: number): number => {
  const total = activeQuestion.value?.totalResponses ?? 0;
  if (total <= 0) return 0;
  return Math.round((votesCount / total) * 100);
};

const resetFormInputs = () => {
  selectedOptionId.value = null;
  textAnswer.value = '';
};

watch([isModalOpen, modalLens, () => activeQuestion.value?.id], () => {
  resetFormInputs();
});

const handleSubmit = async () => {
  const q = activeQuestion.value;
  if (!q || !canSubmit.value) return;

  if (q.type === 'multiple_choice' && selectedOptionId.value) {
    await dailyStore.submitAnswer(modalLens.value, {
      optionId: selectedOptionId.value,
    });
  } else if (q.type === 'open_text') {
    await dailyStore.submitAnswer(modalLens.value, {
      text: trimmedText.value,
    });
  }
};

const handleTextareaKeyDown = (event: KeyboardEvent) => {
  if ((event.ctrlKey || event.metaKey) && event.key === 'Enter' && canSubmit.value) {
    event.preventDefault();
    void handleSubmit();
  }
};

const handleRetry = () => {
  void dailyStore.ensureQuestionLoaded(modalLens.value, true);
};

const handleClose = () => {
  if (isActiveSubmitting.value) return;
  dailyStore.closeModal(true);
};

const handleKeyDown = (event: KeyboardEvent) => {
  if (
    !isModalOpen.value ||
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
    handleClose();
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

watch(isModalOpen, (open) => {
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
});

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
    <Transition name="daily-modal">
      <div
        v-if="isModalOpen"
        class="fixed inset-0 z-[140] flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm"
        @click.self="handleClose"
      >
        <div
          ref="dialogRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          :aria-describedby="descId"
          class="relative w-full max-w-lg overflow-hidden rounded-2xl bg-slate-900 border border-white/10 shadow-2xl text-white"
        >
          <!-- Top lens-colored banner -->
          <div
            class="bg-gradient-to-r px-6 pt-5 pb-4 border-b border-white/10"
            :class="theme.banner"
          >
            <div class="flex items-start justify-between gap-3">
              <div class="flex items-center gap-2">
                <span
                  class="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-semibold tracking-wide"
                  :class="theme.soft"
                >
                  <Sparkles :size="13" aria-hidden="true" />
                  <span>{{ lensLabel }}</span>
                </span>

                <span
                  v-if="isAnswered"
                  class="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 border border-emerald-500/30 px-2 py-0.5 text-[11px] font-semibold text-emerald-300"
                >
                  <CheckCircle2 :size="12" aria-hidden="true" />
                  <span>Answered</span>
                </span>
              </div>

              <button
                ref="closeBtnRef"
                type="button"
                aria-label="Close daily question"
                @click="handleClose"
                class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2"
                :class="theme.focusVisibleRing"
              >
                <X :size="18" aria-hidden="true" />
              </button>
            </div>
          </div>

          <!-- Body -->
          <div class="p-6">
            <!-- Loading state -->
            <div v-if="isActiveLoading && !activeQuestion" class="space-y-4 animate-pulse">
              <div class="h-6 w-4/5 rounded-lg bg-white/10" />
              <div class="h-4 w-3/5 rounded-lg bg-white/5" />
              <div class="space-y-2.5 pt-2">
                <div class="h-12 w-full rounded-xl bg-white/5" />
                <div class="h-12 w-full rounded-xl bg-white/5" />
                <div class="h-12 w-full rounded-xl bg-white/5" />
              </div>
            </div>

            <!-- Error state (when no question loaded) -->
            <div
              v-else-if="activeError && !activeQuestion"
              class="py-6 flex flex-col items-center text-center gap-3"
            >
              <div
                class="h-12 w-12 rounded-2xl bg-rose-500/10 border border-rose-500/20 flex items-center justify-center text-rose-400"
              >
                <AlertCircle :size="24" aria-hidden="true" />
              </div>
              <p class="text-sm text-slate-300 max-w-xs">{{ activeError }}</p>
              <button
                type="button"
                @click="handleRetry"
                class="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-semibold text-white bg-white/10 hover:bg-white/15 border border-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2"
                :class="theme.focusVisibleRing"
              >
                <RotateCcw :size="14" aria-hidden="true" />
                <span>Try again</span>
              </button>
            </div>

            <!-- Question content -->
            <form v-else-if="activeQuestion" @submit.prevent="handleSubmit" class="space-y-5">
              <div>
                <h2 :id="titleId" class="text-lg font-bold leading-snug text-white">
                  {{ activeQuestion.prompt }}
                </h2>
                <p
                  :id="descId"
                  v-if="activeQuestion.subtitle"
                  class="mt-1.5 text-xs text-slate-400 leading-relaxed"
                >
                  {{ activeQuestion.subtitle }}
                </p>
              </div>

              <!-- MULTIPLE CHOICE -->
              <div
                v-if="activeQuestion.type === 'multiple_choice' && activeQuestion.options"
                role="radiogroup"
                :aria-labelledby="titleId"
                class="space-y-2.5"
              >
                <template v-if="!isAnswered">
                  <button
                    v-for="option in activeQuestion.options"
                    :key="option.id"
                    type="button"
                    role="radio"
                    :aria-checked="selectedOptionId === option.id"
                    :disabled="isActiveSubmitting"
                    @click="selectedOptionId = option.id"
                    class="w-full flex items-center justify-between gap-3 rounded-xl border px-4 py-3 text-left text-sm transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2"
                    :class="[
                      theme.focusVisibleRing,
                      selectedOptionId === option.id
                        ? theme.active
                        : 'border-white/10 bg-white/[0.03] text-slate-200 hover:bg-white/[0.07] hover:border-white/20',
                    ]"
                  >
                    <span class="font-medium">{{ option.label }}</span>
                    <span
                      aria-hidden="true"
                      class="h-5 w-5 shrink-0 rounded-full border flex items-center justify-center transition-colors"
                      :class="
                        selectedOptionId === option.id
                          ? `${theme.check} text-white`
                          : 'border-white/25 bg-transparent'
                      "
                    >
                      <Check v-if="selectedOptionId === option.id" :size="12" :stroke-width="3" />
                    </span>
                  </button>
                </template>

                <!-- Results view after answering -->
                <template v-else>
                  <div
                    v-for="option in activeQuestion.options"
                    :key="option.id"
                    class="relative overflow-hidden rounded-xl border px-4 py-3"
                    :class="
                      activeQuestion.userAnswer?.optionId === option.id
                        ? theme.activeRow
                        : 'border-white/10 bg-white/[0.02]'
                    "
                  >
                    <div
                      aria-hidden="true"
                      class="absolute inset-y-0 left-0 opacity-20 transition-[width] duration-500 motion-reduce:transition-none"
                      :class="
                        activeQuestion.userAnswer?.optionId === option.id
                          ? theme.bg
                          : 'bg-slate-400'
                      "
                      :style="{ width: `${getOptionPercentage(option.votesCount)}%` }"
                    />
                    <div class="relative flex items-center justify-between gap-3 text-sm">
                      <div class="flex items-center gap-2 min-w-0">
                        <CheckCircle2
                          v-if="activeQuestion.userAnswer?.optionId === option.id"
                          :size="15"
                          class="shrink-0"
                          :class="theme.text"
                          aria-hidden="true"
                        />
                        <span
                          class="truncate"
                          :class="
                            activeQuestion.userAnswer?.optionId === option.id
                              ? 'font-semibold text-white'
                              : 'text-slate-300'
                          "
                        >
                          {{ option.label }}
                        </span>
                      </div>
                      <span class="shrink-0 text-xs font-bold tabular-nums text-slate-200">
                        {{ getOptionPercentage(option.votesCount) }}%
                      </span>
                    </div>
                  </div>
                </template>
              </div>

              <!-- OPEN TEXT -->
              <div v-else-if="activeQuestion.type === 'open_text'" class="space-y-2">
                <template v-if="!isAnswered">
                  <textarea
                    v-model="textAnswer"
                    rows="4"
                    :maxlength="maxTextLength"
                    :disabled="isActiveSubmitting"
                    :placeholder="activeQuestion.placeholder || 'Write your answer...'"
                    @keydown="handleTextareaKeyDown"
                    class="w-full resize-none rounded-xl border border-white/10 bg-slate-950/70 px-4 py-3 text-sm text-white placeholder:text-slate-500 outline-none focus:ring-2 transition-colors"
                    :class="theme.ring"
                  />
                  <div class="flex items-center justify-between text-[11px] text-slate-400">
                    <span>Press Ctrl + Enter to submit</span>
                    <span
                      class="tabular-nums"
                      :class="
                        textAnswer.length >= maxTextLength ? 'text-amber-400 font-semibold' : ''
                      "
                    >
                      {{ textAnswer.length }} / {{ maxTextLength }}
                    </span>
                  </div>
                </template>

                <!-- Submitted open-text answer -->
                <div
                  v-else
                  class="rounded-xl border p-4 space-y-2"
                  :class="theme.activeRow"
                >
                  <p class="text-[11px] font-semibold uppercase tracking-wider" :class="theme.text">
                    Your answer
                  </p>
                  <p class="text-sm text-slate-100 leading-relaxed whitespace-pre-wrap break-words">
                    {{ activeQuestion.userAnswer?.text }}
                  </p>
                </div>
              </div>

              <!-- Inline submission error -->
              <p
                v-if="activeError"
                role="alert"
                class="flex items-center gap-1.5 text-xs text-rose-400"
              >
                <AlertCircle :size="14" class="shrink-0" aria-hidden="true" />
                <span>{{ activeError }}</span>
              </p>

              <!-- Footer -->
              <div class="flex items-center justify-between gap-3 pt-2 border-t border-white/10">
                <span class="text-xs text-slate-400 tabular-nums">
                  {{ activeQuestion.totalResponses }}
                  {{ activeQuestion.totalResponses === 1 ? 'response' : 'responses' }} today
                </span>

                <div class="flex items-center gap-2">
                  <button
                    v-if="!isAnswered"
                    type="button"
                    :disabled="isActiveSubmitting"
                    @click="handleClose"
                    class="px-3.5 py-2 rounded-xl text-xs font-semibold text-slate-300 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2"
                    :class="theme.focusVisibleRing"
                  >
                    Maybe later
                  </button>

                  <button
                    v-if="!isAnswered"
                    type="submit"
                    :disabled="!canSubmit"
                    class="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white transition-colors cursor-pointer disabled:opacity-45 disabled:cursor-not-allowed outline-none focus-visible:ring-2"
                    :class="[theme.bg, theme.bgHover, theme.focusVisibleRing]"
                  >
                    <Send :size="13" aria-hidden="true" />
                    <span>{{ isActiveSubmitting ? 'Submitting...' : 'Submit answer' }}</span>
                  </button>

                  <button
                    v-else
                    type="button"
                    @click="handleClose"
                    class="px-4 py-2 rounded-xl text-xs font-bold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2"
                    :class="[theme.bg, theme.bgHover, theme.focusVisibleRing]"
                  >
                    Done
                  </button>
                </div>
              </div>
            </form>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.daily-modal-enter-active,
.daily-modal-leave-active {
  transition: opacity 0.18s ease;
}
.daily-modal-enter-from,
.daily-modal-leave-to {
  opacity: 0;
}

@media (prefers-reduced-motion: reduce) {
  .daily-modal-enter-active,
  .daily-modal-leave-active {
    transition: none;
  }
}
</style>