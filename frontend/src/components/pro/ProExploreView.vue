<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted, useId } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Briefcase,
  Code,
  ChevronRight,
  SlidersHorizontal,
  Plus,
  UserCheck,
  X,
  AlertCircle,
  RotateCcw,
  Loader2,
  Check,
  Search,
} from 'lucide-vue-next';
import { useProStore, type Talent } from '../../stores/useProStore';
import { useChatStore } from '../../stores/useChatStore';
import ConnectModal from './ConnectModal.vue';
import FilterSidebar from './FilterSidebar.vue';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { sanitizeSafeUrl } from '../../utils/url';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const DEFAULT_OPP_CATEGORY = 'Collaboration';

const router = useRouter();
const proStore = useProStore();
const chatStore = useChatStore();

const {
  projects,
  filteredTalents,
  opportunities,
  incomingConnections,
  isLoading,
  isTalentsLoading,
  isOpportunitiesLoading,
  error,
  talentsError,
  opportunitiesError,
  isCreatingOpportunity,
  proToastMessage,
  proToastType,
  activeFiltersCount,
} = storeToRefs(proStore);

const generatedId = useId();
const talentsTabId = `pro-tab-talents-${generatedId}`;
const jobsTabId = `pro-tab-jobs-${generatedId}`;
const talentsPanelId = `pro-panel-talents-${generatedId}`;
const jobsPanelId = `pro-panel-jobs-${generatedId}`;
const oppModalTitleId = `pro-opp-modal-title-${generatedId}`;
const oppTitleInputId = `pro-opp-title-${generatedId}`;
const oppCategorySelectId = `pro-opp-category-${generatedId}`;
const oppTagsInputId = `pro-opp-tags-${generatedId}`;
const oppDescTextareaId = `pro-opp-desc-${generatedId}`;

const activeTab = ref<'talents' | 'jobs'>('talents');
const talentsTabBtnRef = ref<HTMLButtonElement | null>(null);
const jobsTabBtnRef = ref<HTMLButtonElement | null>(null);

const isModalOpen = ref(false);
const isFilterDrawerOpen = ref(false);
const isOpportunityModalOpen = ref(false);
const selectedTalent = ref<Talent | null>(null);

const oppTitle = ref('');
const oppCategory = ref(DEFAULT_OPP_CATEGORY);
const oppDescription = ref('');
const oppTagsInput = ref('');
const oppDialogRef = ref<HTMLElement | null>(null);
const oppTitleInputRef = ref<HTMLInputElement | null>(null);

const failedAvatarKeys = ref<Set<string>>(new Set());

let hasOppScrollLock = false;
let previouslyFocusedBeforeOpp: HTMLElement | null = null;
let isUnmounted = false;

const isConnectingSelected = computed(() =>
  selectedTalent.value ? proStore.isConnecting(selectedTalent.value.id) : false
);

const canSubmitOpportunity = computed(
  () =>
    !isCreatingOpportunity.value &&
    oppTitle.value.trim().length > 0 &&
    oppDescription.value.trim().length > 0
);

const clampProgress = (value?: number): number => {
  if (typeof value !== 'number' || !Number.isFinite(value)) return 0;
  return Math.min(100, Math.max(0, Math.round(value)));
};

const getSafeAvatar = (url?: string | null): string | null =>
  sanitizeSafeUrl(url, { allowBlob: true, allowRelative: true });

const hasValidAvatar = (key: string, url?: string | null): boolean =>
  Boolean(getSafeAvatar(url)) && !failedAvatarKeys.value.has(key);

const markAvatarFailed = (key: string) => {
  if (failedAvatarKeys.value.has(key)) return;
  const next = new Set(failedAvatarKeys.value);
  next.add(key);
  failedAvatarKeys.value = next;
};

onMounted(() => {
  void proStore.fetchProData();
  void proStore.fetchTalents();
});

const openConnectModal = (talent: Talent) => {
  if (talent.connected) return;
  selectedTalent.value = talent;
  isModalOpen.value = true;
};

const closeConnectModal = () => {
  if (isConnectingSelected.value) return;
  isModalOpen.value = false;
};

const submitConnection = async (pitchMessage: string) => {
  if (!selectedTalent.value) return;
  const result = await proStore.sendConnection({
    targetProfileId: selectedTalent.value.id,
    targetName: selectedTalent.value.name,
    pitchMessage,
  });
  if (isUnmounted) return;
  if (result.success) {
    isModalOpen.value = false;
  }
};

const handleAcceptConnection = async (connectionId: number) => {
  const accepted = await proStore.acceptIncomingConnection(connectionId);
  if (isUnmounted || !accepted) return;

  if (accepted.conversationId) {
    void router.push({
      name: 'pro-chats',
      params: { id: String(accepted.conversationId) },
    });
    return;
  }

  const fallbackChatId = await chatStore.openOrCreateDirectChat('PRO', {
    id: accepted.requesterId,
    name: accepted.requesterName,
    avatarUrl: accepted.requesterAvatar,
  });
  if (fallbackChatId !== null) {
    void router.push({
      name: 'pro-chats',
      params: { id: String(fallbackChatId) },
    });
  }
  
};

const handleTabKeyDown = (event: KeyboardEvent) => {
  if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
  if (
    event.key === 'ArrowRight' ||
    event.key === 'ArrowLeft' ||
    event.key === 'Home' ||
    event.key === 'End'
  ) {
    event.preventDefault();
    const nextTab: 'talents' | 'jobs' =
      event.key === 'Home'
        ? 'talents'
        : event.key === 'End'
          ? 'jobs'
          : activeTab.value === 'talents'
            ? 'jobs'
            : 'talents';
    activeTab.value = nextTab;
    (nextTab === 'talents' ? talentsTabBtnRef.value : jobsTabBtnRef.value)?.focus();
  }
};

const resetOpportunityForm = () => {
  oppTitle.value = '';
  oppCategory.value = DEFAULT_OPP_CATEGORY;
  oppDescription.value = '';
  oppTagsInput.value = '';
};

const requestCloseOpportunityModal = () => {
  if (isCreatingOpportunity.value) return;
  isOpportunityModalOpen.value = false;
};

const handleOppModalKeyDown = (event: KeyboardEvent) => {
  if (
    !isOpportunityModalOpen.value ||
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
    requestCloseOpportunityModal();
    return;
  }

  if (event.key === 'Tab' && oppDialogRef.value) {
    const focusables = Array.from(
      oppDialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !oppDialogRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !oppDialogRef.value.contains(active)) {
      event.preventDefault();
      first?.focus();
    }
  }
};

const detachOppListeners = () => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', handleOppModalKeyDown);
  }
};

watch(isOpportunityModalOpen, (open) => {
  if (open) {
    resetOpportunityForm();
    if (typeof document !== 'undefined') {
      previouslyFocusedBeforeOpp =
        document.activeElement instanceof HTMLElement ? document.activeElement : null;
      document.addEventListener('keydown', handleOppModalKeyDown);
    }
    if (!hasOppScrollLock) {
      acquireScrollLock();
      hasOppScrollLock = true;
    }
    nextTick(() => {
      if (!isUnmounted) oppTitleInputRef.value?.focus();
    });
  } else {
    detachOppListeners();
    if (hasOppScrollLock) {
      releaseScrollLock();
      hasOppScrollLock = false;
    }
    const toRestore = previouslyFocusedBeforeOpp;
    previouslyFocusedBeforeOpp = null;
    if (toRestore && typeof document !== 'undefined') {
      nextTick(() => {
        if (!isUnmounted && document.contains(toRestore)) {
          toRestore.focus();
        }
      });
    }
  }
});

const handleCreateOpportunity = async () => {
  if (!canSubmitOpportunity.value) return;

  const tags = oppTagsInput.value
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);

  const ok = await proStore.createOpportunity({
    title: oppTitle.value.trim(),
    category: oppCategory.value,
    description: oppDescription.value.trim(),
    tags,
  });

  if (!isUnmounted && ok) {
    isOpportunityModalOpen.value = false;
  }
};

onUnmounted(() => {
  isUnmounted = true;
  detachOppListeners();
  if (hasOppScrollLock) {
    releaseScrollLock();
    hasOppScrollLock = false;
  }
  previouslyFocusedBeforeOpp = null;
});
</script>

<template>
  <div class="flex-1 h-full overflow-y-auto bg-slate-950 p-4 sm:p-6 md:p-8 pb-24 md:pb-8 scrollbar-hide flex flex-col gap-6">
    <header class="flex items-start justify-between gap-4">
      <div>
        <h1 class="text-2xl sm:text-3xl font-extrabold text-white tracking-tight flex items-center gap-3 mb-2">
          <Briefcase class="text-indigo-500 shrink-0" :size="30" aria-hidden="true" />
          <span>Professional Workspace</span>
        </h1>
        <p class="text-slate-400 text-sm max-w-xl">
          Discover active projects, find verified student talents, and manage your team collaborations.
        </p>
      </div>

      <button
        type="button"
        @click="isFilterDrawerOpen = true"
        class="shrink-0 flex items-center gap-2 px-4 py-2.5 rounded-2xl bg-slate-900/90 border border-white/10 text-xs font-bold text-slate-200 hover:text-white hover:bg-indigo-950/60 hover:border-indigo-500 hover:shadow-[0_0_16px_rgba(99,102,241,0.4)] transition-colors duration-200 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
        :class="
          activeFiltersCount > 0
            ? 'border-indigo-500/60 bg-indigo-950/40 text-white shadow-[0_0_12px_rgba(99,102,241,0.25)]'
            : ''
        "
      >
        <SlidersHorizontal :size="15" class="text-indigo-400" aria-hidden="true" />
        <span>Filters</span>
        <span
          v-if="activeFiltersCount > 0"
          class="ml-0.5 px-1.5 py-0.5 rounded-full text-[10px] font-bold tabular-nums bg-indigo-600 text-white leading-none"
        >
          {{ activeFiltersCount }}
        </span>
      </button>
    </header>

    <transition name="fade">
      <div
        v-if="proToastMessage"
        :role="proToastType === 'error' ? 'alert' : 'status'"
        :aria-live="proToastType === 'error' ? 'assertive' : 'polite'"
        class="p-3 rounded-xl border text-xs flex items-center justify-between gap-3"
        :class="
          proToastType === 'error'
            ? 'bg-rose-500/15 border-rose-500/30 text-rose-200'
            : 'bg-emerald-500/15 border-emerald-500/30 text-emerald-300'
        "
      >
        <span>{{ proToastMessage }}</span>
        <button
          type="button"
          aria-label="Dismiss notification"
          @click="proStore.clearToast()"
          class="p-1 rounded-md hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-white/60 shrink-0"
        >
          <X :size="14" aria-hidden="true" />
        </button>
      </div>
    </transition>

    <div
      v-if="error"
      role="alert"
      class="flex items-center justify-between gap-3 px-4 py-3 rounded-2xl bg-rose-500/10 border border-rose-500/25 text-xs text-rose-200"
    >
      <span class="flex items-center gap-2 min-w-0">
        <AlertCircle :size="15" class="text-rose-400 shrink-0" aria-hidden="true" />
        <span class="truncate">{{ error }}</span>
      </span>
      <button
        type="button"
        @click="void proStore.fetchProData()"
        class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[11px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
      >
        <RotateCcw :size="12" aria-hidden="true" />
        <span>Retry</span>
      </button>
    </div>

    <section
      v-if="incomingConnections.length > 0"
      aria-label="Incoming collaboration requests"
      class="flex flex-col gap-3"
    >
      <h2 class="text-sm font-bold text-indigo-300 flex items-center gap-2">
        <UserCheck :size="17" class="text-indigo-400" aria-hidden="true" />
        <span>Incoming Collaboration Requests ({{ incomingConnections.length }})</span>
      </h2>
      <div class="grid grid-cols-1 md:grid-cols-2 gap-3">
        <article
          v-for="conn in incomingConnections"
          :key="conn.id"
          class="p-4 rounded-2xl bg-indigo-950/25 border border-indigo-500/30 flex flex-col justify-between gap-3"
        >
          <div class="flex items-center gap-3">
            <div
              class="w-10 h-10 rounded-xl overflow-hidden border flex items-center justify-center text-xs font-bold shrink-0"
              :class="
                hasValidAvatar(`conn-${conn.id}`, conn.requesterAvatar)
                  ? 'bg-slate-800 border-white/10'
                  : `${getAvatarTone(conn.requesterName).surface} ${getAvatarTone(conn.requesterName).border}`
              "
            >
              <img
                v-if="hasValidAvatar(`conn-${conn.id}`, conn.requesterAvatar)"
                :src="getSafeAvatar(conn.requesterAvatar)!"
                :alt="conn.requesterName"
                loading="lazy"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="markAvatarFailed(`conn-${conn.id}`)"
                class="w-full h-full object-cover"
              />
              <span v-else aria-hidden="true">{{ getAvatarInitials(conn.requesterName) }}</span>
            </div>
            <div class="min-w-0">
              <h3 class="text-sm font-bold text-white truncate">{{ conn.requesterName }}</h3>
              <span class="text-xs text-indigo-300 block truncate">
                {{ conn.requesterRole || 'Student' }}
              </span>
            </div>
          </div>

          <p class="text-xs text-slate-300 bg-slate-900/70 rounded-xl p-3 border border-white/5 leading-relaxed">
            “{{ conn.pitchMessage }}”
          </p>

          <div class="flex items-center justify-end gap-2">
            <button
              type="button"
              :disabled="proStore.isRespondingToConnection(conn.id)"
              @click="void proStore.declineIncomingConnection(conn.id)"
              class="px-3.5 py-1.5 rounded-xl text-xs font-semibold text-slate-300 hover:text-white bg-white/5 hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              Decline
            </button>
            <button
              type="button"
              :disabled="proStore.isRespondingToConnection(conn.id)"
              @click="handleAcceptConnection(conn.id)"
              class="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <Loader2
                v-if="proStore.isRespondingToConnection(conn.id)"
                :size="13"
                class="motion-safe:animate-spin"
                aria-hidden="true"
              />
              <span>Accept &amp; Open Chat</span>
            </button>
          </div>
        </article>
      </div>
    </section>

    <section aria-label="Your Projects">
      <div class="flex items-center justify-between mb-4">
        <h2 class="text-lg font-bold text-white flex items-center gap-2">
          <Code class="text-indigo-400" :size="20" aria-hidden="true" />
          <span>Your Projects</span>
        </h2>
        <button
          type="button"
          @click="proStore.openAllProjectsModal()"
          class="text-xs font-bold text-indigo-400 hover:text-indigo-300 transition-colors flex items-center gap-1 rounded-md px-1.5 py-1 outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 cursor-pointer"
        >
          <span>View All ({{ projects.length }})</span>
          <ChevronRight :size="14" aria-hidden="true" />
        </button>
      </div>

      <div
        v-if="isLoading"
        aria-busy="true"
        aria-label="Loading projects"
        class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <div
          v-for="i in 3"
          :key="i"
          class="bg-slate-900 border border-slate-800 p-5 rounded-2xl space-y-3"
        >
          <div class="w-9 h-9 rounded-xl bg-slate-800 motion-safe:animate-pulse" />
          <div class="h-4 w-32 rounded bg-slate-800 motion-safe:animate-pulse" />
          <div class="h-3 w-20 rounded bg-slate-800/70 motion-safe:animate-pulse" />
          <div class="h-1.5 w-full rounded-full bg-slate-800 motion-safe:animate-pulse" />
        </div>
      </div>

      <div
        v-else-if="projects.length > 0"
        class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <button
          v-for="project in projects.slice(0, 3)"
          :key="project.id"
          type="button"
          @click="proStore.openProjectModal(project.id)"
          class="bg-slate-900 border border-slate-800 p-5 rounded-2xl hover:border-indigo-500/50 transition-colors motion-reduce:transition-none group cursor-pointer text-left outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 flex flex-col"
        >
          <span class="flex justify-between items-start mb-4 w-full">
            <span class="text-2xl" aria-hidden="true">{{ project.icon || '📁' }}</span>
            <span class="flex items-center gap-1.5">
              <span
                v-if="project.isNew"
                class="px-2 py-1 bg-indigo-500/20 text-indigo-400 text-[9px] font-bold uppercase rounded-md border border-indigo-500/20"
              >
                New
              </span>
              <span
                v-if="project.dueSoon"
                class="px-2 py-1 bg-amber-500/20 text-amber-400 text-[9px] font-bold uppercase rounded-md border border-amber-500/20"
              >
                Due Soon
              </span>
            </span>
          </span>
          <span class="font-bold text-white mb-1 group-hover:text-indigo-400 transition-colors truncate w-full">
            {{ project.title }}
          </span>
          <span class="text-xs text-slate-500 mb-4 truncate w-full">{{ project.category }}</span>
          <span
            role="progressbar"
            :aria-valuenow="clampProgress(project.progress)"
            aria-valuemin="0"
            aria-valuemax="100"
            :aria-label="`${project.title} progress`"
            class="block w-full bg-slate-800 rounded-full h-1.5 mb-1 relative overflow-hidden"
          >
            <span
              class="block h-1.5 rounded-full transition-[width] duration-300 motion-reduce:transition-none"
              :class="clampProgress(project.progress) === 100 ? 'bg-emerald-500' : 'bg-indigo-500'"
              :style="{ width: `${clampProgress(project.progress)}%` }"
            />
          </span>
          <span class="text-right text-[10px] text-slate-400 font-medium tabular-nums w-full">
            {{ clampProgress(project.progress) }}% done
          </span>
        </button>
      </div>

      <div
        v-else
        class="p-8 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-2"
      >
        <p class="text-xs text-slate-400">You don't have any active projects yet.</p>
        <button
          type="button"
          @click="proStore.openCreateModal()"
          class="mt-1 inline-flex items-center gap-1.5 px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>Create your first project</span>
        </button>
      </div>
    </section>

    <section aria-label="Explore talents and opportunities" class="flex flex-col gap-4 mt-2">
      <div class="flex items-center justify-between gap-4 border-b border-white/10 pb-3">
        <div
          role="tablist"
          aria-label="Explore sections"
          class="flex items-center gap-6"
          @keydown="handleTabKeyDown"
        >
          <button
            :id="talentsTabId"
            ref="talentsTabBtnRef"
            type="button"
            role="tab"
            :aria-selected="activeTab === 'talents'"
            :aria-controls="talentsPanelId"
            :tabindex="activeTab === 'talents' ? 0 : -1"
            @click="activeTab = 'talents'"
            :class="
              activeTab === 'talents'
                ? 'text-white font-bold border-b-2 border-indigo-500 -mb-3 pb-3'
                : 'text-slate-400 hover:text-slate-200 font-medium'
            "
            class="text-sm transition-colors flex items-center gap-2 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 rounded-t-md"
          >
            <span>Talents &amp; Students</span>
            <span class="px-1.5 py-0.5 rounded-full text-[10px] tabular-nums bg-indigo-500/20 text-indigo-300 font-semibold">
              {{ filteredTalents.length }}
            </span>
          </button>

          <button
            :id="jobsTabId"
            ref="jobsTabBtnRef"
            type="button"
            role="tab"
            :aria-selected="activeTab === 'jobs'"
            :aria-controls="jobsPanelId"
            :tabindex="activeTab === 'jobs' ? 0 : -1"
            @click="activeTab = 'jobs'"
            :class="
              activeTab === 'jobs'
                ? 'text-white font-bold border-b-2 border-indigo-500 -mb-3 pb-3'
                : 'text-slate-400 hover:text-slate-200 font-medium'
            "
            class="text-sm transition-colors flex items-center gap-2 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 rounded-t-md"
          >
            <span>Opportunities &amp; Roles</span>
            <span class="px-1.5 py-0.5 rounded-full text-[10px] tabular-nums bg-indigo-500/20 text-indigo-300 font-semibold">
              {{ opportunities.length }}
            </span>
          </button>
        </div>

        <button
          v-if="activeTab === 'jobs'"
          type="button"
          @click="isOpportunityModalOpen = true"
          class="flex items-center gap-1 px-3 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 shrink-0"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>Post Opportunity</span>
        </button>
      </div>

      <div
        v-if="activeTab === 'talents'"
        :id="talentsPanelId"
        role="tabpanel"
        :aria-labelledby="talentsTabId"
      >
        <div
          v-if="talentsError"
          role="alert"
          class="mb-4 flex items-center justify-between gap-3 px-4 py-3 rounded-2xl bg-rose-500/10 border border-rose-500/25 text-xs text-rose-200"
        >
          <span class="flex items-center gap-2 min-w-0">
            <AlertCircle :size="15" class="text-rose-400 shrink-0" aria-hidden="true" />
            <span class="truncate">{{ talentsError }}</span>
          </span>
          <button
            type="button"
            @click="void proStore.fetchTalents()"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[11px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
          >
            <RotateCcw :size="12" aria-hidden="true" />
            <span>Retry</span>
          </button>
        </div>

        <div
          v-if="isTalentsLoading"
          aria-busy="true"
          aria-label="Loading talents"
          class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
        >
          <div
            v-for="i in 6"
            :key="i"
            class="p-4 rounded-2xl bg-white/5 border border-white/10 space-y-3"
          >
            <div class="flex items-center gap-3">
              <div class="w-14 h-14 rounded-2xl bg-slate-800 motion-safe:animate-pulse shrink-0" />
              <div class="flex-1 space-y-2">
                <div class="h-3.5 w-28 rounded bg-slate-800 motion-safe:animate-pulse" />
                <div class="h-3 w-20 rounded bg-slate-800/70 motion-safe:animate-pulse" />
              </div>
            </div>
            <div class="h-8 w-full rounded-xl bg-slate-800/60 motion-safe:animate-pulse" />
          </div>
        </div>

        <div
          v-else-if="filteredTalents.length > 0"
          class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
        >
          <article
            v-for="talent in filteredTalents"
            :key="talent.id"
            class="p-4 rounded-2xl bg-white/5 hover:bg-white/[0.07] border border-white/10 hover:border-indigo-500/40 transition-colors motion-reduce:transition-none flex flex-col justify-between gap-4 relative group"
          >
            <span class="absolute top-4 right-4 px-2 py-0.5 rounded text-[10px] font-bold bg-indigo-500/20 text-indigo-300 border border-indigo-500/30">
              PRO
            </span>

            <div class="flex items-start gap-3">
              <div
                class="w-14 h-14 rounded-2xl overflow-hidden border flex items-center justify-center text-base font-bold shrink-0"
                :class="
                  hasValidAvatar(`talent-${talent.id}`, talent.avatar)
                    ? 'bg-slate-800 border-white/10'
                    : `${getAvatarTone(talent.name).surface} ${getAvatarTone(talent.name).border}`
                "
              >
                <img
                  v-if="hasValidAvatar(`talent-${talent.id}`, talent.avatar)"
                  :src="getSafeAvatar(talent.avatar)!"
                  :alt="talent.name"
                  loading="lazy"
                  decoding="async"
                  referrerpolicy="no-referrer"
                  draggable="false"
                  @error="markAvatarFailed(`talent-${talent.id}`)"
                  class="w-full h-full object-cover"
                />
                <span v-else aria-hidden="true">{{ getAvatarInitials(talent.name) }}</span>
              </div>

              <div class="flex flex-col min-w-0 pr-10">
                <div class="flex items-center gap-1.5 flex-wrap">
                  <h3 class="text-sm font-bold text-white truncate">
                    {{ talent.age ? `${talent.name}, ${talent.age}` : talent.name }}
                  </h3>
                  <span
                    v-if="talent.verified"
                    class="flex items-center gap-1 text-[10px] text-sky-400 bg-sky-500/10 border border-sky-500/20 px-1.5 py-0.5 rounded-md font-medium shrink-0"
                  >
                    Verified
                  </span>
                </div>
                <span class="text-xs text-slate-300 font-medium truncate">{{ talent.role }}</span>
              </div>
            </div>

            <div v-if="talent.skills.length > 0" class="flex flex-wrap gap-1.5">
              <span
                v-for="skill in talent.skills.slice(0, 4)"
                :key="skill"
                class="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-slate-800/80 text-slate-300 border border-white/5"
              >
                {{ skill }}
              </span>
            </div>

            <button
              type="button"
              :disabled="Boolean(talent.connected) || proStore.isConnecting(talent.id)"
              @click="openConnectModal(talent)"
              :class="
                talent.connected
                  ? 'bg-white/10 text-emerald-400 border border-emerald-500/30 cursor-default'
                  : 'bg-indigo-600 hover:bg-indigo-500 text-white shadow-[0_0_14px_rgba(79,70,229,0.35)] cursor-pointer'
              "
              class="w-full py-2 rounded-xl text-xs font-bold transition-colors outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 inline-flex items-center justify-center gap-1.5 disabled:opacity-70"
            >
              <Check v-if="talent.connected" :size="13" aria-hidden="true" />
              <span>
                {{
                  talent.connectionStatus === 'ACCEPTED'
                    ? 'Connected'
                    : talent.connected
                      ? 'Request Sent'
                      : 'Connect'
                }}
              </span>
            </button>
          </article>
        </div>

        <div
          v-else
          class="p-12 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-3"
        >
          <Search :size="24" class="text-slate-600" aria-hidden="true" />
          <h3 class="text-sm font-bold text-white">No profiles found</h3>
          <p class="text-xs text-slate-400 max-w-sm">
            No students match your selected criteria. Try adjusting or resetting your filters.
          </p>
          <button
            v-if="activeFiltersCount > 0"
            type="button"
            @click="proStore.resetFilters()"
            class="px-4 py-1.5 rounded-xl text-xs font-bold text-indigo-300 bg-indigo-500/15 hover:bg-indigo-500/25 border border-indigo-500/30 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
          >
            Reset filters
          </button>
        </div>
      </div>

      <div
        v-else
        :id="jobsPanelId"
        role="tabpanel"
        :aria-labelledby="jobsTabId"
      >
        <div
          v-if="opportunitiesError"
          role="alert"
          class="mb-4 flex items-center justify-between gap-3 px-4 py-3 rounded-2xl bg-rose-500/10 border border-rose-500/25 text-xs text-rose-200"
        >
          <span class="flex items-center gap-2 min-w-0">
            <AlertCircle :size="15" class="text-rose-400 shrink-0" aria-hidden="true" />
            <span class="truncate">{{ opportunitiesError }}</span>
          </span>
          <button
            type="button"
            @click="void proStore.fetchOpportunities()"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[11px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
          >
            <RotateCcw :size="12" aria-hidden="true" />
            <span>Retry</span>
          </button>
        </div>

        <div
          v-if="isOpportunitiesLoading"
          aria-busy="true"
          aria-label="Loading opportunities"
          class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
        >
          <div
            v-for="i in 3"
            :key="i"
            class="p-4 rounded-2xl bg-white/5 border border-white/10 space-y-3"
          >
            <div class="flex items-center gap-3">
              <div class="w-14 h-14 rounded-2xl bg-slate-800 motion-safe:animate-pulse shrink-0" />
              <div class="flex-1 space-y-2">
                <div class="h-3.5 w-32 rounded bg-slate-800 motion-safe:animate-pulse" />
                <div class="h-3 w-20 rounded bg-slate-800/70 motion-safe:animate-pulse" />
              </div>
            </div>
            <div class="h-8 w-full rounded-xl bg-slate-800/60 motion-safe:animate-pulse" />
          </div>
        </div>

        <div
          v-else-if="opportunities.length > 0"
          class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
        >
          <article
            v-for="job in opportunities"
            :key="job.id"
            class="p-4 rounded-2xl bg-white/5 hover:bg-white/[0.07] border border-white/10 hover:border-indigo-500/40 transition-colors motion-reduce:transition-none flex flex-col justify-between gap-4 relative group"
          >
            <span class="absolute top-4 right-4 px-2 py-0.5 rounded text-[10px] font-bold bg-indigo-500/20 text-indigo-300 border border-indigo-500/30">
              PRO
            </span>

            <div class="flex items-start gap-3">
              <div
                class="w-14 h-14 rounded-2xl overflow-hidden border flex items-center justify-center text-base font-bold shrink-0"
                :class="
                  hasValidAvatar(`job-${job.id}`, job.avatar)
                    ? 'bg-slate-800 border-white/10'
                    : `${getAvatarTone(job.authorName || job.title).surface} ${getAvatarTone(job.authorName || job.title).border}`
                "
              >
                <img
                  v-if="hasValidAvatar(`job-${job.id}`, job.avatar)"
                  :src="getSafeAvatar(job.avatar)!"
                  :alt="job.title"
                  loading="lazy"
                  decoding="async"
                  referrerpolicy="no-referrer"
                  draggable="false"
                  @error="markAvatarFailed(`job-${job.id}`)"
                  class="w-full h-full object-cover"
                />
                <span v-else aria-hidden="true">
                  {{ getAvatarInitials(job.authorName || job.title) }}
                </span>
              </div>

              <div class="flex flex-col min-w-0 pr-10">
                <h3 class="text-sm font-bold text-white line-clamp-1">{{ job.title }}</h3>
                <span class="text-xs text-indigo-300 font-medium truncate">{{ job.category }}</span>
              </div>
            </div>

            <p class="text-xs text-slate-400 line-clamp-2 leading-relaxed">{{ job.description }}</p>

            <div v-if="job.tags.length > 0" class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in job.tags"
                :key="tag"
                class="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-slate-800/80 text-slate-300 border border-white/5"
              >
                {{ tag }}
              </span>
            </div>

            <button
              type="button"
              :disabled="job.applied || proStore.isApplyingToOpportunity(job.id)"
              @click="void proStore.applyToOpportunity(job.id)"
              :class="
                job.applied
                  ? 'bg-white/10 text-emerald-400 border border-emerald-500/30 cursor-default'
                  : 'bg-indigo-600 hover:bg-indigo-500 text-white shadow-[0_0_14px_rgba(79,70,229,0.35)] cursor-pointer'
              "
              class="w-full py-2 rounded-xl text-xs font-bold transition-colors outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 inline-flex items-center justify-center gap-1.5 disabled:opacity-70"
            >
              <Loader2
                v-if="proStore.isApplyingToOpportunity(job.id)"
                :size="13"
                class="motion-safe:animate-spin"
                aria-hidden="true"
              />
              <Check v-else-if="job.applied" :size="13" aria-hidden="true" />
              <span>{{ job.applied ? 'Applied' : 'Apply' }}</span>
            </button>
          </article>
        </div>

        <div
          v-else
          class="p-12 rounded-2xl border border-dashed border-white/10 flex flex-col items-center justify-center text-center gap-3"
        >
          <p class="text-xs text-slate-400">No opportunities posted yet.</p>
          <button
            type="button"
            @click="isOpportunityModalOpen = true"
            class="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
          >
            <Plus :size="14" aria-hidden="true" />
            <span>Post the first opportunity</span>
          </button>
        </div>
      </div>
    </section>

    <Teleport to="body">
      <Transition name="modal">
        <div
          v-if="isOpportunityModalOpen"
          class="fixed inset-0 z-[120] flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm"
          @click.self="requestCloseOpportunityModal"
        >
          <div
            ref="oppDialogRef"
            role="dialog"
            aria-modal="true"
            :aria-labelledby="oppModalTitleId"
            class="modal-card w-full max-w-lg rounded-2xl bg-slate-900 border border-white/10 p-6 shadow-2xl flex flex-col gap-4"
          >
            <div class="flex items-center justify-between border-b border-white/10 pb-3">
              <h2 :id="oppModalTitleId" class="text-sm font-bold text-white">
                Post Opportunity / Team Role
              </h2>
              <button
                type="button"
                :disabled="isCreatingOpportunity"
                aria-label="Close post opportunity modal"
                @click="requestCloseOpportunityModal"
                class="p-1 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-40 disabled:cursor-not-allowed"
              >
                <X :size="18" aria-hidden="true" />
              </button>
            </div>

            <form @submit.prevent="handleCreateOpportunity" class="flex flex-col gap-3.5">
              <div class="flex flex-col gap-1">
                <label :for="oppTitleInputId" class="text-xs font-semibold text-slate-300">
                  Title
                </label>
                <input
                  :id="oppTitleInputId"
                  ref="oppTitleInputRef"
                  v-model="oppTitle"
                  required
                  maxlength="90"
                  :disabled="isCreatingOpportunity"
                  type="text"
                  placeholder="e.g. Backend Quarkus Intern — UBB Startup"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 disabled:opacity-60"
                />
              </div>

              <div class="flex flex-col gap-1">
                <label :for="oppCategorySelectId" class="text-xs font-semibold text-slate-300">
                  Category
                </label>
                <select
                  :id="oppCategorySelectId"
                  v-model="oppCategory"
                  :disabled="isCreatingOpportunity"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-slate-200 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 disabled:opacity-60"
                >
                  <option value="Collaboration" class="bg-slate-900 text-white">
                    Collaboration
                  </option>
                  <option value="Semester Internship" class="bg-slate-900 text-white">
                    Semester Internship
                  </option>
                  <option value="Hackathon" class="bg-slate-900 text-white">
                    Hackathon
                  </option>
                </select>
              </div>

              <div class="flex flex-col gap-1">
                <label :for="oppTagsInputId" class="text-xs font-semibold text-slate-300">
                  Technologies / Tags (comma-separated)
                </label>
                <input
                  :id="oppTagsInputId"
                  v-model="oppTagsInput"
                  :disabled="isCreatingOpportunity"
                  type="text"
                  placeholder="Quarkus, PostgreSQL, Vue 3"
                  class="w-full px-3.5 py-2.5 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 disabled:opacity-60"
                />
              </div>

              <div class="flex flex-col gap-1">
                <label :for="oppDescTextareaId" class="text-xs font-semibold text-slate-300">
                  Description
                </label>
                <textarea
                  :id="oppDescTextareaId"
                  v-model="oppDescription"
                  rows="3"
                  maxlength="400"
                  required
                  :disabled="isCreatingOpportunity"
                  placeholder="Describe the responsibilities and project context..."
                  class="w-full p-3 rounded-xl bg-white/5 border border-white/10 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-indigo-500/60 focus:ring-2 focus:ring-indigo-500/30 resize-none disabled:opacity-60"
                />
              </div>

              <div class="flex justify-end gap-2 pt-2 border-t border-white/10">
                <button
                  type="button"
                  :disabled="isCreatingOpportunity"
                  @click="requestCloseOpportunityModal"
                  class="px-4 py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  :disabled="!canSubmitOpportunity"
                  class="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-500 transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  <Loader2
                    v-if="isCreatingOpportunity"
                    :size="13"
                    class="motion-safe:animate-spin"
                    aria-hidden="true"
                  />
                  <span>{{ isCreatingOpportunity ? 'Publishing...' : 'Publish' }}</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      </Transition>
    </Teleport>

    <ConnectModal
      :is-open="isModalOpen"
      :target="selectedTalent"
      :is-submitting="isConnectingSelected"
      @close="closeConnectModal"
      @submit="submitConnection"
    />

    <FilterSidebar :is-open="isFilterDrawerOpen" @close="isFilterDrawerOpen = false" />
  </div>
</template>

<style scoped>
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.25s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.18s ease;
}
.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}
.modal-enter-active .modal-card,
.modal-leave-active .modal-card {
  transition: transform 0.22s cubic-bezier(0.25, 1, 0.5, 1);
}
.modal-enter-from .modal-card,
.modal-leave-to .modal-card {
  transform: scale(0.96) translateY(8px);
}

@media (prefers-reduced-motion: reduce) {
  .fade-enter-active,
  .fade-leave-active,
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