<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted, useId } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Sparkles,
  X,
  Check,
  CheckCircle2,
  Send,
  AlertCircle,
  RotateCcw,
  Shuffle,
  PartyPopper,
  Heart,
  MessageCircle,
  Users,
} from 'lucide-vue-next';
import { useChatStore } from '../../stores/useChatStore';
import { useDailyQuestionStore } from '../../stores/useDailyQuestionStore';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import {
  getChatRouteNameForLens,
  getLensTheme,
  type AppLens,
} from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import type { DailyQuestionCommunityAnswer } from '../../types/dailyQuestion';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const LENS_LABELS: Readonly<Record<AppLens, string>> = {
  PRO: 'Pro Daily Question',
  SOCIAL: 'Social Daily Question',
  DATE: 'Date Daily Question',
};

const router = useRouter();
const chatStore = useChatStore();
const dailyStore = useDailyQuestionStore();
const {
  isModalOpen,
  modalLens,
  activeQuestion,
  isActiveLoading,
  isActiveSubmitting,
  isActiveSkipping,
  activeError,
} = storeToRefs(dailyStore);

const generatedId = useId();
const titleId = `daily-q-title-${generatedId}`;
const descId = `daily-q-desc-${generatedId}`;

const dialogRef = ref<HTMLElement | null>(null);
const closeBtnRef = ref<HTMLButtonElement | null>(null);
const radioGroupRef = ref<HTMLElement | null>(null);

const selectedOptionId = ref<string | null>(null);
const liveAnnouncement = ref('');
const failedAvatarIds = ref<Set<string>>(new Set());

let hasScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const theme = computed(() => getLensTheme(modalLens.value));
const lensLabel = computed(() => LENS_LABELS[modalLens.value]);
const isAnswered = computed(() => Boolean(activeQuestion.value?.userAnswer));
const isBusy = computed(() => isActiveSubmitting.value || isActiveSkipping.value);
const canSkipQuestion = computed(
  () => Boolean(activeQuestion.value && !isAnswered.value && activeQuestion.value.canSkip !== false)
);

const minTextLength = computed(() => activeQuestion.value?.minLength ?? 3);
const maxTextLength = computed(() => activeQuestion.value?.maxLength ?? 240);

const textAnswer = computed({
  get: () => {
    const id = activeQuestion.value?.id;
    return id ? dailyStore.getDraft(id) : '';
  },
  set: (value: string) => {
    const id = activeQuestion.value?.id;
    if (id) dailyStore.setDraft(id, value);
  },
});

const trimmedText = computed(() => textAnswer.value.trim());

const isTooShort = computed(
  () => trimmedText.value.length > 0 && trimmedText.value.length < minTextLength.value
);

const communityAnswers = computed<DailyQuestionCommunityAnswer[]>(
  () => activeQuestion.value?.communityAnswers ?? []
);

const canSubmit = computed(() => {
  const q = activeQuestion.value;
  if (!q || isAnswered.value || isBusy.value) return false;
  if (q.type === 'multiple_choice') {
    return Boolean(selectedOptionId.value);
  }
  return (
    trimmedText.value.length >= minTextLength.value &&
    trimmedText.value.length <= maxTextLength.value
  );
});

const getOptionPercentage = (votesCount: number): number => {
  const total = activeQuestion.value?.totalResponses ?? 0;
  if (total <= 0) return 0;
  return Math.round((votesCount / total) * 100);
};

const getOptionTabIndex = (optionId: string, index: number): number => {
  if (selectedOptionId.value) {
    return selectedOptionId.value === optionId ? 0 : -1;
  }
  return index === 0 ? 0 : -1;
};

const handleRadioKeyDown = (event: KeyboardEvent, currentIndex: number) => {
  const options = activeQuestion.value?.options;
  if (!options || options.length === 0 || isBusy.value) return;

  let nextIndex = -1;
  if (event.key === 'ArrowDown' || event.key === 'ArrowRight') {
    nextIndex = (currentIndex + 1) % options.length;
  } else if (event.key === 'ArrowUp' || event.key === 'ArrowLeft') {
    nextIndex = (currentIndex - 1 + options.length) % options.length;
  } else if (event.key === 'Home') {
    nextIndex = 0;
  } else if (event.key === 'End') {
    nextIndex = options.length - 1;
  }

  if (nextIndex === -1) return;

  event.preventDefault();
  const nextOption = options[nextIndex];
  if (!nextOption) return;

  selectedOptionId.value = nextOption.id;
  nextTick(() => {
    const buttons = radioGroupRef.value?.querySelectorAll<HTMLButtonElement>('[role="radio"]');
    buttons?.[nextIndex]?.focus();
  });
};

const getSafeAuthorAvatar = (answer: DailyQuestionCommunityAnswer): string | null => {
  if (failedAvatarIds.value.has(answer.id)) return null;
  return (
    sanitizeSafeUrl(answer.authorAvatarUrl, { allowBlob: true, allowRelative: true }) ?? null
  );
};

const markAvatarFailed = (answerId: string) => {
  const next = new Set(failedAvatarIds.value);
  next.add(answerId);
  failedAvatarIds.value = next;
};

const formatRelativeTime = (isoDate: string): string => {
  const ms = Date.parse(isoDate);
  if (!Number.isFinite(ms)) return '';
  const diffMinutes = Math.max(0, Math.floor((Date.now() - ms) / 60_000));
  if (diffMinutes < 1) return 'Just now';
  if (diffMinutes < 60) return `${diffMinutes}m ago`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  return `${Math.floor(diffHours / 24)}d ago`;
};

watch(
  () => activeQuestion.value?.id,
  () => {
    selectedOptionId.value = null;
    failedAvatarIds.value = new Set();
  }
);

const handleSubmit = async () => {
  const q = activeQuestion.value;
  if (!q || !canSubmit.value) return;

  let ok = false;
  if (q.type === 'multiple_choice' && selectedOptionId.value) {
    ok = await dailyStore.submitAnswer(modalLens.value, {
      optionId: selectedOptionId.value,
    });
  } else if (q.type === 'open_text') {
    ok = await dailyStore.submitAnswer(modalLens.value, {
      text: trimmedText.value,
    });
  }

  if (ok) {
    liveAnnouncement.value = 'Answer submitted.';
  }
};

const handleSkipQuestion = async () => {
  if (!canSkipQuestion.value || isBusy.value) return;
  const switched = await dailyStore.skipCurrentQuestion(modalLens.value);
  if (switched && activeQuestion.value) {
    liveAnnouncement.value = `New question loaded: ${activeQuestion.value.prompt}`;
  }
};

const handleToggleLike = (answerId: string) => {
  void dailyStore.toggleCommunityAnswerLike(modalLens.value, answerId);
};

const handleStartChat = async (answer: DailyQuestionCommunityAnswer) => {
  const lens = modalLens.value;
  const safeAvatar = getSafeAuthorAvatar(answer);

  const targetChatId = await chatStore.openOrCreateDirectChat(lens, {
    id: answer.authorId,
    name: answer.authorName,
    avatarUrl: safeAvatar,
  });
  if (targetChatId === null) return;

  dailyStore.closeModal(true);

  void router.push({
    name: getChatRouteNameForLens(lens),
    params: { id: String(targetChatId) },
  });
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
  if (isBusy.value) return;
  const shouldRememberDismissal = Boolean(activeQuestion.value);
  dailyStore.closeModal(shouldRememberDismissal);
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
    liveAnnouncement.value = '';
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
          :aria-describedby="activeQuestion?.subtitle ? descId : undefined"
          class="relative w-full max-w-lg max-h-[90vh] flex flex-col overflow-hidden rounded-2xl bg-slate-900 border border-white/10 shadow-2xl text-white"
        >
          <div class="sr-only" aria-live="polite" aria-atomic="true">
            {{ liveAnnouncement }}
          </div>

          <div
            class="shrink-0 bg-gradient-to-r px-6 pt-5 pb-4 border-b border-white/10"
            :class="theme.banner"
          >
            <div class="flex items-start justify-between gap-3">
              <div class="flex flex-wrap items-center gap-2">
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

              <div class="flex items-center gap-1 shrink-0">
                <button
                  v-if="canSkipQuestion"
                  type="button"
                  :disabled="isBusy"
                  @click="handleSkipQuestion"
                  title="Pick another question"
                  aria-label="Pick another question"
                  class="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold text-slate-300 hover:text-white hover:bg-white/10 transition-colors cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed outline-none focus-visible:ring-2"
                  :class="theme.focusVisibleRing"
                >
                  <Shuffle
                    :size="13"
                    :class="isActiveSkipping ? 'animate-spin' : ''"
                    aria-hidden="true"
                  />
                  <span>{{ isActiveSkipping ? 'Switching...' : 'Another' }}</span>
                </button>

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
          </div>

          <div class="p-6 overflow-y-auto scrollbar-hide">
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

            <!-- Error state -->
            <div
              v-else-if="activeError && !activeQuestion"
              class="py-6 flex flex-col items-center text-center gap-3"
            >
              <div
                class="h-12 w-12 rounded-2xl bg-rose-500/10 border border-rose-500/20 flex items-center justify-center text-rose-400"
              >
                <AlertCircle :size="24" aria-hidden="true" />
              </div>
              <h2 :id="titleId" class="text-base font-bold text-white">
                Couldn’t load a question
              </h2>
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
            <form
              v-else-if="activeQuestion"
              @submit.prevent="handleSubmit"
              class="space-y-5 transition-opacity duration-150"
              :class="isActiveSkipping ? 'opacity-60 pointer-events-none' : 'opacity-100'"
            >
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
                ref="radioGroupRef"
                role="radiogroup"
                :aria-labelledby="titleId"
                class="space-y-2.5"
              >
                <template v-if="!isAnswered">
                  <button
                    v-for="(option, index) in activeQuestion.options"
                    :key="option.id"
                    type="button"
                    role="radio"
                    :tabindex="getOptionTabIndex(option.id, index)"
                    :aria-checked="selectedOptionId === option.id"
                    :disabled="isBusy"
                    @click="selectedOptionId = option.id"
                    @keydown="handleRadioKeyDown($event, index)"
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
              <div v-else-if="activeQuestion.type === 'open_text'" class="space-y-4">
                <template v-if="!isAnswered">
                  <div class="space-y-2">
                    <textarea
                      v-model="textAnswer"
                      rows="4"
                      :maxlength="maxTextLength"
                      :disabled="isBusy"
                      :placeholder="activeQuestion.placeholder || 'Write your answer...'"
                      @keydown="handleTextareaKeyDown"
                      class="w-full resize-none rounded-xl border border-white/10 bg-slate-950/70 px-4 py-3 text-sm text-white placeholder:text-slate-500 outline-none focus:ring-2 transition-colors"
                      :class="theme.ring"
                    />
                    <div class="flex items-center justify-between text-[11px] text-slate-400">
                      <span v-if="isTooShort" class="text-amber-400">
                        Write at least {{ minTextLength }} characters
                      </span>
                      <span v-else>Press Ctrl + Enter to submit</span>
                      <span
                        class="tabular-nums"
                        :class="
                          textAnswer.length >= maxTextLength ? 'text-amber-400 font-semibold' : ''
                        "
                      >
                        {{ textAnswer.length }} / {{ maxTextLength }}
                      </span>
                    </div>
                  </div>
                </template>

                <template v-else>
                  <!-- User's own answer -->
                  <div class="rounded-xl border p-4 space-y-1.5" :class="theme.activeRow">
                    <p
                      class="text-[11px] font-semibold uppercase tracking-wider"
                      :class="theme.text"
                    >
                      Your answer
                    </p>
                    <p
                      class="text-sm text-slate-100 leading-relaxed whitespace-pre-wrap break-words"
                    >
                      {{ activeQuestion.userAnswer?.text }}
                    </p>
                  </div>

                  <!-- Community answers feed -->
                  <div v-if="communityAnswers.length > 0" class="space-y-2.5">
                    <div class="flex items-center justify-between">
                      <span
                        class="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-300"
                      >
                        <Users :size="14" :class="theme.text" aria-hidden="true" />
                        <span>Community answers</span>
                      </span>
                      <span class="text-[11px] text-slate-500">
                        Spark a conversation
                      </span>
                    </div>

                    <div class="space-y-2.5 max-h-60 overflow-y-auto pr-1 scrollbar-hide">
                      <article
                        v-for="answer in communityAnswers"
                        :key="answer.id"
                        class="rounded-xl border border-white/10 bg-white/[0.03] p-3.5 space-y-2.5"
                      >
                        <div class="flex items-center justify-between gap-2">
                          <div class="flex items-center gap-2.5 min-w-0">
                            <div
                              class="h-8 w-8 shrink-0 rounded-full overflow-hidden border flex items-center justify-center text-[11px] font-bold"
                              :class="
                                getSafeAuthorAvatar(answer)
                                  ? 'border-white/15 bg-slate-800'
                                  : `${getAvatarTone(answer.authorName).surface} ${getAvatarTone(answer.authorName).border}`
                              "
                            >
                              <img
                                v-if="getSafeAuthorAvatar(answer)"
                                :src="getSafeAuthorAvatar(answer)!"
                                width="32"
                                height="32"
                                loading="lazy"
                                decoding="async"
                                referrerpolicy="no-referrer"
                                alt=""
                                @error="markAvatarFailed(answer.id)"
                                class="h-full w-full object-cover"
                              />
                              <span v-else aria-hidden="true">
                                {{ getAvatarInitials(answer.authorName, 2) || '?' }}
                              </span>
                            </div>

                            <div class="min-w-0">
                              <p class="text-xs font-semibold text-white truncate">
                                {{ answer.authorName }}
                              </p>
                              <p
                                v-if="answer.authorMeta"
                                class="text-[11px] text-slate-400 truncate"
                              >
                                {{ answer.authorMeta }}
                              </p>
                            </div>
                          </div>

                          <span class="shrink-0 text-[10px] text-slate-500 tabular-nums">
                            {{ formatRelativeTime(answer.createdAt) }}
                          </span>
                        </div>

                        <p
                          class="text-xs sm:text-[13px] text-slate-200 leading-relaxed whitespace-pre-wrap break-words"
                        >
                          {{ answer.text }}
                        </p>

                        <div class="flex items-center justify-between gap-2 pt-0.5">
                          <button
                            type="button"
                            :disabled="dailyStore.isLikingAnswer(answer.id)"
                            :aria-pressed="answer.likedByMe"
                            :aria-label="
                              answer.likedByMe
                                ? `Unlike ${answer.authorName}'s answer`
                                : `Like ${answer.authorName}'s answer`
                            "
                            @click="handleToggleLike(answer.id)"
                            class="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-[11px] font-semibold transition-colors cursor-pointer disabled:opacity-60 outline-none focus-visible:ring-2"
                            :class="[
                              theme.focusVisibleRing,
                              answer.likedByMe
                                ? 'bg-rose-500/15 text-rose-400 border border-rose-500/30'
                                : 'bg-white/[0.04] text-slate-400 hover:text-white hover:bg-white/10 border border-transparent',
                            ]"
                          >
                            <Heart
                              :size="13"
                              :class="answer.likedByMe ? 'fill-current' : ''"
                              aria-hidden="true"
                            />
                            <span class="tabular-nums">{{ answer.likesCount }}</span>
                          </button>

                          <button
                            type="button"
                            @click="handleStartChat(answer)"
                            class="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/[0.04] hover:bg-white/10 px-2.5 py-1 text-[11px] font-semibold text-slate-200 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2"
                            :class="theme.focusVisibleRing"
                          >
                            <MessageCircle :size="13" :class="theme.text" aria-hidden="true" />
                            <span>Reply in chat</span>
                          </button>
                        </div>
                      </article>
                    </div>
                  </div>
                </template>
              </div>

              <p
                v-if="activeError"
                role="alert"
                class="flex items-center gap-1.5 text-xs text-rose-400"
              >
                <AlertCircle :size="14" class="shrink-0" aria-hidden="true" />
                <span>{{ activeError }}</span>
              </p>

              <div class="flex items-center justify-between gap-3 pt-2 border-t border-white/10">
                <span class="text-xs text-slate-400 tabular-nums">
                  {{ activeQuestion.totalResponses }}
                  {{ activeQuestion.totalResponses === 1 ? 'response' : 'responses' }}
                </span>

                <div class="flex items-center gap-2">
                  <button
                    v-if="!isAnswered"
                    type="button"
                    :disabled="isBusy"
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

            <!-- Empty state: user answered all questions in this lens's pool -->
            <div v-else class="py-8 flex flex-col items-center text-center gap-3">
              <div
                class="h-12 w-12 rounded-2xl border flex items-center justify-center"
                :class="theme.soft"
              >
                <PartyPopper :size="22" aria-hidden="true" />
              </div>
              <h2 :id="titleId" class="text-base font-bold text-white">
                You’re all caught up
              </h2>
              <p class="text-xs text-slate-400 max-w-xs leading-relaxed">
                You’ve answered every question available for this lens. Check back when new prompts are added!
              </p>
              <button
                type="button"
                @click="handleClose"
                class="mt-1 px-4 py-2 rounded-xl text-xs font-semibold text-white bg-white/10 hover:bg-white/15 border border-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2"
                :class="theme.focusVisibleRing"
              >
                Got it
              </button>
            </div>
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