<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted, useId } from 'vue';
import {
  useRoute,
  useRouter,
  onBeforeRouteLeave,
  type RouteLocationNormalized,
} from 'vue-router';
import {
  ArrowLeft,
  Check,
  RotateCcw,
  Save,
  Loader2,
  AlertCircle,
  Eye,
  AlertTriangle,
  X,
} from 'lucide-vue-next';
import ProfileCommonSection from '../components/profile/ProfileCommonSection.vue';
import ProfileLensSwitcher from '../components/profile/ProfileLensSwitcher.vue';
import ProProfileForm from '../components/profile/ProProfileForm.vue';
import SocialProfileForm from '../components/profile/SocialProfileForm.vue';
import DateProfileForm from '../components/profile/DateProfileForm.vue';
import ProfileLivePreviewCard from '../components/profile/ProfileLivePreviewCard.vue';
import { useProfileStore } from '../stores/useProfileStore';
import {
  acquireScrollLock,
  getSafeScrollBehavior,
  releaseScrollLock,
} from '../utils/dom';
import { getLensTheme, normalizeLens } from '../utils/lensTheme';
import { createProfileItemId, validateProfileDraft } from '../utils/profile';
import type { ChatLens } from '../types/chat';
import {
  PROFILE_LIMITS,
  type CoreProfile,
  type DateLensProfile,
  type DatePhoto,
  type ProLensProfile,
  type ProfileValidationErrors,
  type SocialLensProfile,
  type UserProfileState,
} from '../types/profile';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), input:not([disabled]), textarea:not([disabled]), select:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])';

const generatedId = useId();
const lensSwitcherPrefix = `profile-lens-${generatedId}`;
const lensPanelId = `profile-lens-editor-panel-${generatedId}`;
const leaveModalTitleId = `leave-modal-title-${generatedId}`;
const leaveModalDescId = `leave-modal-desc-${generatedId}`;

const route = useRoute();
const router = useRouter();
const profileStore = useProfileStore();

const resolveLensFromRoute = (): ChatLens => {
  const rawQuery = Array.isArray(route.query.lens) ? route.query.lens[0] : route.query.lens;
  if (typeof rawQuery === 'string' && rawQuery.trim()) {
    return normalizeLens(rawQuery);
  }
  if (route.meta.lens) return normalizeLens(route.meta.lens);
  return 'PRO';
};

const draft = ref<UserProfileState>(profileStore.createDraftSnapshot());
const activeLens = ref<ChatLens>(resolveLensFromRoute());
const hasAttemptedSave = ref(false);
const showSavedBanner = ref(false);
const isMac = ref(false);

const coreAvatarError = ref<string | null>(null);
const proAvatarError = ref<string | null>(null);
const socialAvatarError = ref<string | null>(null);
const datePhotoError = ref<string | null>(null);

const scrollContainerRef = ref<HTMLElement | null>(null);
const previewSectionRef = ref<HTMLElement | null>(null);
const lensCardRef = ref<HTMLElement | null>(null);
const commonSectionRef = ref<InstanceType<typeof ProfileCommonSection> | null>(null);
const proFormRef = ref<InstanceType<typeof ProProfileForm> | null>(null);
const socialFormRef = ref<InstanceType<typeof SocialProfileForm> | null>(null);
const dateFormRef = ref<InstanceType<typeof DateProfileForm> | null>(null);

let savedBannerTimer: ReturnType<typeof setTimeout> | null = null;
let pendingLensErrorFocus = false;
let isUnmounted = false;

watch(
  () => route.query.lens,
  (nextQuery) => {
    const raw = Array.isArray(nextQuery) ? nextQuery[0] : nextQuery;
    if (typeof raw === 'string' && raw.trim()) {
      activeLens.value = normalizeLens(raw);
    }
  }
);

watch(
  () => profileStore.lastLoadedAt,
  () => {
    if (!dirty.value.any) {
      draft.value = profileStore.createDraftSnapshot();
    }
  }
);

const activeLensTheme = computed(() => getLensTheme(activeLens.value));
const activeTabId = computed(
  () => `${lensSwitcherPrefix}-tab-${activeLens.value.toLowerCase()}`
);
const saveShortcutLabel = computed(() => (isMac.value ? '⌘S' : 'Ctrl+S'));

const verifiedEmail = computed(() =>
  profileStore.profile.core.emailVerified && profileStore.profile.core.email.trim()
    ? profileStore.profile.core.email
    : null
);

const dirty = computed(() => profileStore.computeDirtySections(draft.value));
const validation = computed(() => validateProfileDraft(draft.value));

const visibleErrors = computed<ProfileValidationErrors>(() =>
  hasAttemptedSave.value
    ? validation.value.errors
    : { core: {}, PRO: {}, SOCIAL: {}, DATE: {} }
);

const visibleErrorCounts = computed(() =>
  hasAttemptedSave.value
    ? validation.value.errorCounts
    : { core: 0, PRO: 0, SOCIAL: 0, DATE: 0 }
);

const lensActiveStates = computed<Record<ChatLens, boolean>>(() => ({
  PRO: draft.value.lenses.PRO.isActive,
  SOCIAL: draft.value.lenses.SOCIAL.isActive,
  DATE: draft.value.lenses.DATE.isActive,
}));

const activeCompletion = computed(() =>
  profileStore.getProfileCompletion(activeLens.value, draft.value)
);

const dirtySummaryText = computed(() => {
  const sections: string[] = [];
  if (dirty.value.core) sections.push('Shared');
  if (dirty.value.PRO) sections.push('PRO');
  if (dirty.value.SOCIAL) sections.push('SOCIAL');
  if (dirty.value.DATE) sections.push('DATE');
  return sections.length > 0 ? sections.join(' · ') : '';
});

const clearSaveError = () => {
  if (profileStore.saveError) {
    profileStore.saveError = null;
  }
};

const clearAllUploadErrors = () => {
  coreAvatarError.value = null;
  proAvatarError.value = null;
  socialAvatarError.value = null;
  datePhotoError.value = null;
};

const updateCore = (next: CoreProfile) => {
  clearSaveError();
  draft.value.core = next;
};

const updatePro = (next: ProLensProfile) => {
  clearSaveError();
  draft.value.lenses.PRO = next;
};

const updateSocial = (next: SocialLensProfile) => {
  clearSaveError();
  draft.value.lenses.SOCIAL = next;
};

const updateDate = (next: DateLensProfile) => {
  clearSaveError();
  draft.value.lenses.DATE = next;
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleCoreAvatarUpload = (file: File) => {
  clearSaveError();
  coreAvatarError.value = null;
  const result = profileStore.createImageBlobUrl(file);
  if (!result.ok) {
    coreAvatarError.value = result.error;
    return;
  }
  draft.value.core = { ...draft.value.core, defaultAvatarUrl: result.url };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleCoreAvatarRemove = () => {
  clearSaveError();
  coreAvatarError.value = null;
  draft.value.core = { ...draft.value.core, defaultAvatarUrl: null };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleProAvatarUpload = (file: File) => {
  clearSaveError();
  proAvatarError.value = null;
  const result = profileStore.createImageBlobUrl(file);
  if (!result.ok) {
    proAvatarError.value = result.error;
    return;
  }
  draft.value.lenses.PRO = { ...draft.value.lenses.PRO, avatarOverrideUrl: result.url };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleProAvatarClear = () => {
  clearSaveError();
  proAvatarError.value = null;
  draft.value.lenses.PRO = { ...draft.value.lenses.PRO, avatarOverrideUrl: null };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleSocialAvatarUpload = (file: File) => {
  clearSaveError();
  socialAvatarError.value = null;
  const result = profileStore.createImageBlobUrl(file);
  if (!result.ok) {
    socialAvatarError.value = result.error;
    return;
  }
  draft.value.lenses.SOCIAL = { ...draft.value.lenses.SOCIAL, avatarOverrideUrl: result.url };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleSocialAvatarClear = () => {
  clearSaveError();
  socialAvatarError.value = null;
  draft.value.lenses.SOCIAL = { ...draft.value.lenses.SOCIAL, avatarOverrideUrl: null };
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const handleDatePhotosUpload = (files: File[]) => {
  clearSaveError();
  datePhotoError.value = null;
  const existing = draft.value.lenses.DATE.photos;
  const remaining = Math.max(0, PROFILE_LIMITS.MAX_DATE_PHOTOS - existing.length);
  if (remaining === 0) return;

  const added: DatePhoto[] = [];
  let firstError: string | null = null;

  for (const file of files.slice(0, remaining)) {
    const result = profileStore.createImageBlobUrl(file);
    if (result.ok) {
      added.push({
        id: createProfileItemId('date-photo'),
        url: result.url,
      });
    } else if (!firstError) {
      firstError = result.error;
    }
  }

  if (added.length > 0) {
    draft.value.lenses.DATE = {
      ...draft.value.lenses.DATE,
      photos: [...existing, ...added],
    };
    profileStore.revokeUnusedBlobUrls(draft.value);
  }

  if (firstError) {
    datePhotoError.value = firstError;
  }
};

const focusActiveLensError = () => {
  if (isUnmounted) return;
  let focused = false;
  if (activeLens.value === 'PRO') {
    focused = proFormRef.value?.focusFirstError() ?? false;
  } else if (activeLens.value === 'SOCIAL') {
    focused = socialFormRef.value?.focusFirstError() ?? false;
  } else {
    focused = dateFormRef.value?.focusFirstError() ?? false;
  }

  if (!focused) {
    lensCardRef.value?.scrollIntoView({
      behavior: getSafeScrollBehavior('smooth'),
      block: 'start',
    });
  }
};

const onLensFormAfterEnter = () => {
  if (!pendingLensErrorFocus) return;
  pendingLensErrorFocus = false;
  nextTick(focusActiveLensError);
};

const triggerSavedBanner = () => {
  showSavedBanner.value = true;
  if (savedBannerTimer) clearTimeout(savedBannerTimer);
  savedBannerTimer = setTimeout(() => {
    if (!isUnmounted) {
      showSavedBanner.value = false;
    }
    savedBannerTimer = null;
  }, 3500);
};

const handleSave = async () => {
  if (!dirty.value.any || profileStore.isSaving) return;
  hasAttemptedSave.value = true;

  const result = await profileStore.saveProfile(draft.value);
  if (isUnmounted) return;

  if (!result.ok) {
    if (validation.value.errorCounts.core > 0) {
      nextTick(() => {
        if (isUnmounted) return;
        const focused = commonSectionRef.value?.focusFirstError() ?? false;
        if (!focused) {
          scrollContainerRef.value?.scrollTo({
            top: 0,
            behavior: getSafeScrollBehavior('smooth'),
          });
        }
      });
    } else if (result.firstInvalidLens) {
      if (activeLens.value !== result.firstInvalidLens) {
        pendingLensErrorFocus = true;
        activeLens.value = result.firstInvalidLens;
      } else {
        nextTick(focusActiveLensError);
      }
    }
    return;
  }

  draft.value = profileStore.createDraftSnapshot();
  hasAttemptedSave.value = false;
  pendingLensErrorFocus = false;
  clearAllUploadErrors();
  triggerSavedBanner();
};

const handleDiscard = () => {
  if (profileStore.isSaving) return;
  draft.value = profileStore.createDraftSnapshot();
  hasAttemptedSave.value = false;
  pendingLensErrorFocus = false;
  clearAllUploadErrors();
  clearSaveError();
  profileStore.revokeUnusedBlobUrls(draft.value);
};

const scrollToMobilePreview = () => {
  previewSectionRef.value?.scrollIntoView({
    behavior: getSafeScrollBehavior('smooth'),
    block: 'start',
  });
};

const goBack = () => {
  if (typeof window !== 'undefined' && Boolean(window.history.state?.back)) {
    router.back();
    return;
  }
  const fallbackName =
    activeLens.value === 'SOCIAL'
      ? 'Social'
      : activeLens.value === 'DATE'
        ? 'dating'
        : 'pro-home';
  void router.push({ name: fallbackName });
};

const isLeaveModalOpen = ref(false);
const pendingRoute = ref<RouteLocationNormalized | null>(null);
const leaveDialogRef = ref<HTMLElement | null>(null);
const leaveStayBtnRef = ref<HTMLButtonElement | null>(null);
let bypassLeaveGuard = false;
let hasLeaveModalScrollLock = false;
let previouslyFocusedBeforeLeaveModal: HTMLElement | null = null;

const closeLeaveModal = (restoreFocus: boolean) => {
  isLeaveModalOpen.value = false;
  pendingRoute.value = null;
  if (hasLeaveModalScrollLock) {
    releaseScrollLock();
    hasLeaveModalScrollLock = false;
  }

  const toRestore = previouslyFocusedBeforeLeaveModal;
  previouslyFocusedBeforeLeaveModal = null;
  if (restoreFocus && toRestore && typeof document !== 'undefined') {
    nextTick(() => {
      if (!isUnmounted && document.contains(toRestore)) {
        toRestore.focus();
      }
    });
  }
};

onBeforeRouteLeave((to) => {
  if (bypassLeaveGuard || !dirty.value.any) {
    return true;
  }
  if (typeof document !== 'undefined') {
    previouslyFocusedBeforeLeaveModal =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
  }
  pendingRoute.value = to;
  isLeaveModalOpen.value = true;
  if (!hasLeaveModalScrollLock) {
    acquireScrollLock();
    hasLeaveModalScrollLock = true;
  }
  nextTick(() => {
    if (!isUnmounted) leaveStayBtnRef.value?.focus();
  });
  return false;
});

const cancelLeave = () => {
  closeLeaveModal(true);
};

const confirmDiscardAndLeave = async () => {
  const target = pendingRoute.value;
  closeLeaveModal(false);
  bypassLeaveGuard = true;
  profileStore.revokeUnusedBlobUrls();
  try {
    if (target) {
      await router.push(target.fullPath);
    }
  } finally {
    bypassLeaveGuard = false;
  }
};

const handleBeforeUnload = (event: BeforeUnloadEvent) => {
  if (!dirty.value.any) return;
  event.preventDefault();
  event.returnValue = '';
};

const handleGlobalKeyDown = (event: KeyboardEvent) => {
  if (event.defaultPrevented || event.isComposing || event.key === 'Process') return;

  if (isLeaveModalOpen.value) {
    if (event.key === 'Escape') {
      if (event.repeat) return;
      event.preventDefault();
      event.stopPropagation();
      cancelLeave();
      return;
    }

    if (event.key === 'Tab' && leaveDialogRef.value) {
      const focusables = Array.from(
        leaveDialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
      ).filter((el) => el.getClientRects().length > 0);
      if (focusables.length === 0) {
        event.preventDefault();
        return;
      }

      const first = focusables[0];
      const last = focusables[focusables.length - 1];
      const active = document.activeElement as HTMLElement | null;

      if (event.shiftKey) {
        if (!active || active === first || !leaveDialogRef.value.contains(active)) {
          event.preventDefault();
          last?.focus();
        }
      } else if (!active || active === last || !leaveDialogRef.value.contains(active)) {
        event.preventDefault();
        first?.focus();
      }
    }
    return;
  }

  if (event.repeat) return;

  const isSaveModifier = isMac.value
    ? event.metaKey && !event.ctrlKey
    : event.ctrlKey && !event.metaKey;

  if (isSaveModifier && !event.altKey && !event.shiftKey && event.key.toLowerCase() === 's') {
    event.preventDefault();
    if (dirty.value.any && !profileStore.isSaving) {
      void handleSave();
    }
  }
};

onMounted(() => {
  if (typeof navigator !== 'undefined') {
    isMac.value = /Mac|iPhone|iPad|iPod/i.test(navigator.userAgent);
  }
  if (typeof window !== 'undefined') {
    window.addEventListener('beforeunload', handleBeforeUnload);
    window.addEventListener('keydown', handleGlobalKeyDown);
  }
  void profileStore.fetchProfile().then((ok) => {
    if (ok && !isUnmounted && !dirty.value.any) {
      draft.value = profileStore.createDraftSnapshot();
    }
  });
});

onUnmounted(() => {
  isUnmounted = true;
  if (typeof window !== 'undefined') {
    window.removeEventListener('beforeunload', handleBeforeUnload);
    window.removeEventListener('keydown', handleGlobalKeyDown);
  }
  if (savedBannerTimer) {
    clearTimeout(savedBannerTimer);
    savedBannerTimer = null;
  }
  if (hasLeaveModalScrollLock) {
    releaseScrollLock();
    hasLeaveModalScrollLock = false;
  }
  previouslyFocusedBeforeLeaveModal = null;
  clearSaveError();
  profileStore.revokeUnusedBlobUrls();
});
</script>

<template>
  <div
    ref="scrollContainerRef"
    class="h-full min-h-0 w-full overflow-y-auto bg-slate-950/50"
  >
    <div class="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-8 pb-28 space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div class="flex items-center gap-3 min-w-0">
          <button
            type="button"
            @click="goBack"
            aria-label="Go back"
            class="w-10 h-10 rounded-xl bg-slate-900/80 hover:bg-slate-800 border border-white/10 text-slate-300 hover:text-white flex items-center justify-center transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
          >
            <ArrowLeft :size="18" aria-hidden="true" />
          </button>

          <div class="min-w-0">
            <h1 class="text-xl sm:text-2xl font-extrabold text-white tracking-tight truncate">
              Edit Profile
            </h1>
            <p class="text-xs text-slate-400 mt-0.5">
              One shared account, three tailored identities for PRO, SOCIAL, and DATE.
            </p>
          </div>
        </div>

        <div class="flex items-center gap-2.5">
          <button
            type="button"
            @click="scrollToMobilePreview"
            class="lg:hidden inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-semibold text-slate-200 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
          >
            <Eye :size="14" :class="activeLensTheme.text" aria-hidden="true" />
            <span>Preview</span>
          </button>

          <button
            type="button"
            :disabled="!dirty.any || profileStore.isSaving"
            @click="handleSave"
            class="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold text-white shadow-lg transition-all motion-reduce:transition-none motion-reduce:transform-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-white/60 disabled:opacity-40 disabled:cursor-not-allowed enabled:active:scale-95"
            :class="activeLensTheme.bg"
          >
            <Loader2
              v-if="profileStore.isSaving"
              :size="15"
              class="motion-safe:animate-spin"
              aria-hidden="true"
            />
            <Save v-else :size="15" aria-hidden="true" />
            <span>{{ profileStore.isSaving ? 'Saving...' : 'Save changes' }}</span>
          </button>
        </div>
      </div>

      <transition name="fade-slide">
        <div
          v-if="showSavedBanner"
          role="status"
          aria-live="polite"
          class="flex items-center justify-between gap-3 px-4 py-3 rounded-2xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-200"
        >
          <div class="flex items-center gap-2">
            <Check :size="16" class="text-emerald-400 shrink-0" aria-hidden="true" />
            <span class="font-medium">Profile saved and synced across your workspaces.</span>
          </div>
          <button
            type="button"
            @click="showSavedBanner = false"
            aria-label="Dismiss notification"
            class="text-emerald-300/70 hover:text-emerald-200 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 rounded-md p-0.5"
          >
            <X :size="15" aria-hidden="true" />
          </button>
        </div>
      </transition>

      <transition name="fade-slide">
        <div
          v-if="hasAttemptedSave && (!validation.isValid || profileStore.saveError)"
          role="alert"
          class="flex items-center gap-2.5 px-4 py-3 rounded-2xl bg-rose-500/15 border border-rose-500/30 text-xs text-rose-200"
        >
          <AlertCircle :size="16" class="text-rose-400 shrink-0" aria-hidden="true" />
          <span>
            {{ profileStore.saveError || 'Please fix the highlighted fields before saving.' }}
          </span>
        </div>
      </transition>

      <div class="grid grid-cols-1 lg:grid-cols-[minmax(0,1fr)_360px] xl:grid-cols-[minmax(0,1fr)_380px] gap-6 items-start">
        <form class="space-y-6 min-w-0" novalidate @submit.prevent="handleSave">
          <ProfileCommonSection
            ref="commonSectionRef"
            :model-value="draft.core"
            :active-lens="activeLens"
            :errors="visibleErrors.core"
            :avatar-error="coreAvatarError"
            :verified-email="verifiedEmail"
            :is-dirty="dirty.core"
            :disabled="profileStore.isSaving"
            @update:model-value="updateCore"
            @upload-avatar="handleCoreAvatarUpload"
            @remove-avatar="handleCoreAvatarRemove"
          />

          <section
            ref="lensCardRef"
            aria-label="Lens-specific profile settings"
            class="rounded-2xl bg-slate-900/70 backdrop-blur-xl border p-5 sm:p-6 shadow-xl space-y-6 transition-colors duration-300 motion-reduce:transition-none"
            :class="activeLensTheme.chatTheme.border"
          >
            <div class="space-y-3">
              <div>
                <h2 class="text-base font-bold text-white">Lens-Specific Profiles</h2>
                <p class="text-xs text-slate-400 mt-0.5">
                  Switch between lenses to tailor what people see in each space. Unsaved edits stay preserved across tabs.
                </p>
              </div>

              <ProfileLensSwitcher
                v-model="activeLens"
                :active-states="lensActiveStates"
                :dirty-sections="dirty"
                :error-counts="visibleErrorCounts"
                :panel-id="lensPanelId"
                :id-prefix="lensSwitcherPrefix"
                :disabled="profileStore.isSaving"
              />
            </div>

            <div
              :id="lensPanelId"
              role="tabpanel"
              :aria-labelledby="activeTabId"
              class="pt-1"
            >
              <transition name="tab-fade" mode="out-in" @after-enter="onLensFormAfterEnter">
                <ProProfileForm
                  v-if="activeLens === 'PRO'"
                  ref="proFormRef"
                  key="pro-form"
                  :model-value="draft.lenses.PRO"
                  :default-avatar-url="draft.core.defaultAvatarUrl"
                  :display-name="draft.core.fullName"
                  :errors="visibleErrors.PRO"
                  :avatar-error="proAvatarError"
                  :disabled="profileStore.isSaving"
                  @update:model-value="updatePro"
                  @upload-avatar="handleProAvatarUpload"
                  @clear-avatar="handleProAvatarClear"
                />

                <SocialProfileForm
                  v-else-if="activeLens === 'SOCIAL'"
                  ref="socialFormRef"
                  key="social-form"
                  :model-value="draft.lenses.SOCIAL"
                  :default-avatar-url="draft.core.defaultAvatarUrl"
                  :display-name="draft.core.fullName"
                  :errors="visibleErrors.SOCIAL"
                  :avatar-error="socialAvatarError"
                  :disabled="profileStore.isSaving"
                  @update:model-value="updateSocial"
                  @upload-avatar="handleSocialAvatarUpload"
                  @clear-avatar="handleSocialAvatarClear"
                />

                <DateProfileForm
                  v-else
                  ref="dateFormRef"
                  key="date-form"
                  :model-value="draft.lenses.DATE"
                  :university="draft.core.university"
                  :errors="visibleErrors.DATE"
                  :photo-error="datePhotoError"
                  :disabled="profileStore.isSaving"
                  @update:model-value="updateDate"
                  @upload-photos="handleDatePhotosUpload"
                />
              </transition>
            </div>
          </section>
        </form>

        <aside
          ref="previewSectionRef"
          aria-label="Live profile preview"
          class="lg:sticky lg:top-6 min-w-0"
        >
          <ProfileLivePreviewCard
            :profile="draft"
            :active-lens="activeLens"
            :completion="activeCompletion"
          />
        </aside>
      </div>
    </div>

    <transition name="bar-slide">
      <div
        v-if="dirty.any"
        class="sticky bottom-4 z-40 px-4 sm:px-6 lg:px-8 pointer-events-none"
      >
        <div
          class="max-w-3xl mx-auto pointer-events-auto rounded-2xl bg-slate-900/95 backdrop-blur-xl border border-white/15 shadow-[0_12px_40px_rgba(0,0,0,0.65)] px-4 py-3 flex flex-wrap items-center justify-between gap-3"
        >
          <div class="flex items-center gap-2.5 min-w-0">
            <span
              class="w-2.5 h-2.5 rounded-full shrink-0 motion-safe:animate-pulse"
              :class="activeLensTheme.bg"
              aria-hidden="true"
            />
            <div class="min-w-0">
              <p class="text-xs font-bold text-white">You have unsaved changes</p>
              <p class="text-[11px] text-slate-400 truncate">
                Modified: {{ dirtySummaryText }}
              </p>
            </div>
          </div>

          <div class="flex items-center gap-2 shrink-0">
            <button
              type="button"
              :disabled="profileStore.isSaving"
              @click="handleDiscard"
              class="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 border border-white/10 text-xs font-semibold text-slate-200 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              <RotateCcw :size="14" aria-hidden="true" />
              <span>Discard</span>
            </button>

            <button
              type="button"
              :disabled="profileStore.isSaving"
              @click="handleSave"
              class="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold text-white shadow-lg transition-all motion-reduce:transition-none motion-reduce:transform-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-white/60 disabled:opacity-50 disabled:cursor-not-allowed enabled:active:scale-95"
              :class="activeLensTheme.bg"
            >
              <Loader2
                v-if="profileStore.isSaving"
                :size="14"
                class="motion-safe:animate-spin"
                aria-hidden="true"
              />
              <Save v-else :size="14" aria-hidden="true" />
              <span>{{ profileStore.isSaving ? 'Saving...' : 'Save changes' }}</span>
              <kbd
                class="hidden sm:inline px-1.5 py-0.5 rounded bg-black/25 text-[10px] font-mono text-white/90"
              >
                {{ saveShortcutLabel }}
              </kbd>
            </button>
          </div>
        </div>
      </div>
    </transition>

    <Teleport to="body">
      <transition name="fade-slide">
        <div
          v-if="isLeaveModalOpen"
          class="fixed inset-0 z-[120] bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4"
          @click.self="cancelLeave"
        >
          <div
            ref="leaveDialogRef"
            role="dialog"
            aria-modal="true"
            :aria-labelledby="leaveModalTitleId"
            :aria-describedby="leaveModalDescId"
            class="w-full max-w-sm rounded-2xl bg-slate-900 border border-white/15 shadow-2xl p-5 space-y-4"
          >
            <div class="flex items-start gap-3">
              <div
                class="w-10 h-10 rounded-xl bg-amber-500/15 border border-amber-500/30 text-amber-400 flex items-center justify-center shrink-0"
              >
                <AlertTriangle :size="20" aria-hidden="true" />
              </div>
              <div class="space-y-1">
                <h2 :id="leaveModalTitleId" class="text-sm font-bold text-white">
                  Discard unsaved changes?
                </h2>
                <p :id="leaveModalDescId" class="text-xs text-slate-400 leading-relaxed">
                  You edited <strong class="text-slate-200">{{ dirtySummaryText }}</strong>. If you
                  leave now, your changes will be lost.
                </p>
              </div>
            </div>

            <div class="flex items-center justify-end gap-2 pt-1">
              <button
                ref="leaveStayBtnRef"
                type="button"
                @click="cancelLeave"
                class="px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 border border-white/10 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
              >
                Keep editing
              </button>
              <button
                type="button"
                @click="confirmDiscardAndLeave"
                class="px-3.5 py-2 rounded-xl bg-rose-600 hover:bg-rose-500 text-xs font-semibold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
              >
                Discard &amp; leave
              </button>
            </div>
          </div>
        </div>
      </transition>
    </Teleport>
  </div>
</template>

<style scoped>
.tab-fade-enter-active,
.tab-fade-leave-active {
  transition: opacity 0.16s ease, transform 0.16s ease;
}
.tab-fade-enter-from {
  opacity: 0;
  transform: translateY(6px);
}
.tab-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

.fade-slide-enter-active,
.fade-slide-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}
.fade-slide-enter-from,
.fade-slide-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

.bar-slide-enter-active,
.bar-slide-leave-active {
  transition: opacity 0.2s ease, transform 0.2s cubic-bezier(0.25, 1, 0.5, 1);
}
.bar-slide-enter-from,
.bar-slide-leave-to {
  opacity: 0;
  transform: translateY(16px);
}

@media (prefers-reduced-motion: reduce) {
  .tab-fade-enter-active,
  .tab-fade-leave-active,
  .fade-slide-enter-active,
  .fade-slide-leave-active,
  .bar-slide-enter-active,
  .bar-slide-leave-active {
    transition: none;
  }
  .tab-fade-enter-from,
  .tab-fade-leave-to,
  .fade-slide-enter-from,
  .fade-slide-leave-to,
  .bar-slide-enter-from,
  .bar-slide-leave-to {
    transform: none;
  }
}
</style>