<script setup lang="ts">
import { ref, computed, nextTick, onMounted, onUnmounted, useId } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  ArrowLeft,
  Search,
  Users,
  Plus,
  Check,
  MessageSquare,
  Sparkles,
  X,
  AlertCircle,
  RotateCcw,
} from 'lucide-vue-next';
import { useSocialStore, type Squad } from '../stores/useSocialStore';
import { useChatStore } from '../stores/useChatStore';
import { getAvatarInitials, getAvatarTone } from '../utils/avatar';
import { acquireScrollLock, releaseScrollLock } from '../utils/dom';
import { foldText } from '../utils/text';
import { sanitizeSafeUrl } from '../utils/url';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const router = useRouter();
const socialStore = useSocialStore();
const chatStore = useChatStore();
const { squads, isLoading, error } = storeToRefs(socialStore);

const generatedId = useId();
const modalTitleId = `create-group-title-${generatedId}`;
const nameInputId = `create-group-name-${generatedId}`;
const categorySelectId = `create-group-category-${generatedId}`;
const descTextareaId = `create-group-desc-${generatedId}`;
const tagsInputId = `create-group-tags-${generatedId}`;

const searchQuery = ref('');
const membershipFilter = ref<'all' | 'joined' | 'discover'>('all');
const selectedCategory = ref<'All' | 'Academic' | 'Tech' | 'Hobbies' | 'Sports'>('All');

const showCreateModal = ref(false);
const createModalRef = ref<HTMLElement | null>(null);
const groupNameInputRef = ref<HTMLInputElement | null>(null);
const newGroupName = ref('');
const newGroupDescription = ref('');
const newGroupCategory = ref<'Academic' | 'Tech' | 'Hobbies' | 'Sports'>('Tech');
const newGroupTags = ref('');

const failedImageIds = ref<Set<number>>(new Set());

let hasModalScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const categories: ReadonlyArray<'All' | 'Academic' | 'Tech' | 'Hobbies' | 'Sports'> = [
  'All',
  'Academic',
  'Tech',
  'Hobbies',
  'Sports',
];

const membershipTabs = [
  { key: 'all', label: 'All Groups' },
  { key: 'joined', label: 'Joined' },
  { key: 'discover', label: 'Discover' },
] as const;

onMounted(() => {
  void socialStore.fetchSocialData();
});

const joinedCount = computed(() => squads.value.filter((s) => s.isJoined).length);

const hasActiveFilters = computed(
  () =>
    searchQuery.value.trim().length > 0 ||
    membershipFilter.value !== 'all' ||
    selectedCategory.value !== 'All'
);

const filteredSquads = computed(() => {
  const q = foldText(searchQuery.value.trim());

  return squads.value.filter((squad) => {
    if (membershipFilter.value === 'joined' && !squad.isJoined) return false;
    if (membershipFilter.value === 'discover' && squad.isJoined) return false;
    if (selectedCategory.value !== 'All' && squad.category !== selectedCategory.value) {
      return false;
    }

    if (!q) return true;
    const inName = foldText(squad.name).includes(q);
    const inDesc = squad.description ? foldText(squad.description).includes(q) : false;
    const inTags = squad.tags?.some((t) => foldText(t).includes(q)) ?? false;
    return inName || inDesc || inTags;
  });
});

const getSafeSquadImage = (url?: string | null): string | null =>
  sanitizeSafeUrl(url, { allowBlob: true, allowRelative: true });

const hasValidImage = (squad: Squad): boolean =>
  Boolean(getSafeSquadImage(squad.image)) && !failedImageIds.value.has(squad.id);

const markImageFailed = (id: number) => {
  if (failedImageIds.value.has(id)) return;
  const next = new Set(failedImageIds.value);
  next.add(id);
  failedImageIds.value = next;
};

const resetFilters = () => {
  searchQuery.value = '';
  membershipFilter.value = 'all';
  selectedCategory.value = 'All';
};

const handleOpenGroupChat = async (squad: Squad) => {
  if (squad.chatRoomId) {
    void router.push({ name: 'social-chats', params: { id: String(squad.chatRoomId) } });
    return;
  }
  const targetChatId = await chatStore.openOrCreateFromSocialChat({
    id: squad.id,
    name: squad.name,
    avatar: squad.image,
    isGroup: true,
  });
  if (targetChatId !== null) {
    void router.push({ name: 'social-chats', params: { id: String(targetChatId) } });
  }
};

const handleModalKeyDown = (event: KeyboardEvent) => {
  if (
    !showCreateModal.value ||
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
    closeCreateModal(true);
    return;
  }

  if (event.key === 'Tab' && createModalRef.value) {
    const focusables = Array.from(
      createModalRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !createModalRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !createModalRef.value.contains(active)) {
      event.preventDefault();
      first?.focus();
    }
  }
};

const detachModalListeners = () => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', handleModalKeyDown);
  }
};

const openCreateModal = () => {
  if (typeof document !== 'undefined') {
    previouslyFocusedEl =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    document.addEventListener('keydown', handleModalKeyDown);
  }

  showCreateModal.value = true;
  if (!hasModalScrollLock) {
    acquireScrollLock();
    hasModalScrollLock = true;
  }

  nextTick(() => {
    if (!isUnmounted) groupNameInputRef.value?.focus();
  });
};

const closeCreateModal = (restoreFocus = true) => {
  if (!showCreateModal.value) return;
  showCreateModal.value = false;
  detachModalListeners();

  if (hasModalScrollLock) {
    releaseScrollLock();
    hasModalScrollLock = false;
  }

  const toRestore = previouslyFocusedEl;
  previouslyFocusedEl = null;
  if (restoreFocus && toRestore && typeof document !== 'undefined') {
    nextTick(() => {
      if (!isUnmounted && document.contains(toRestore)) {
        toRestore.focus();
      }
    });
  }
};

const handleCreateGroup = async () => {
  const trimmedName = newGroupName.value.trim();
  if (!trimmedName) return;

  const parsedTags = newGroupTags.value
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);

  try {
    await socialStore.createSquad({
      name: trimmedName,
      description:
        newGroupDescription.value.trim() || `Student community for ${trimmedName}.`,
      category: newGroupCategory.value,
      tags: parsedTags,
    });

    newGroupName.value = '';
    newGroupDescription.value = '';
    newGroupTags.value = '';
    newGroupCategory.value = 'Tech';
    closeCreateModal(true);
  } catch {
    // Error surfaced via socialStore.error
  }
};

onUnmounted(() => {
  isUnmounted = true;
  detachModalListeners();
  if (hasModalScrollLock) {
    releaseScrollLock();
    hasModalScrollLock = false;
  }
  previouslyFocusedEl = null;
});
</script>

<template>
  <div class="min-h-[calc(100vh-4rem)] bg-slate-950 text-white px-4 sm:px-6 py-6 pb-24 md:pb-8">
    <div class="max-w-5xl mx-auto flex flex-col gap-6">
      <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div class="flex items-center gap-3">
          <button
            type="button"
            @click="void router.push({ name: 'Social' })"
            class="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 border border-slate-800 text-xs font-semibold text-slate-300 hover:text-white transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          >
            <ArrowLeft :size="15" aria-hidden="true" />
            <span>Back</span>
          </button>
          <div>
            <div class="flex items-center gap-2">
              <h1 class="text-xl font-bold tracking-tight text-white">Social Groups</h1>
              <span
                class="px-2 py-0.5 rounded-full text-[11px] font-bold tabular-nums bg-emerald-500/10 text-emerald-400 border border-emerald-500/20"
              >
                {{ joinedCount }} joined
              </span>
            </div>
            <p class="text-xs text-slate-400 mt-0.5">
              Discover student communities, study squads, and hobby clubs around campus.
            </p>
          </div>
        </div>

        <button
          type="button"
          @click="openCreateModal"
          class="self-start sm:self-auto flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition shadow-[0_0_12px_rgba(16,185,129,0.25)] cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-300"
        >
          <Plus :size="15" stroke-width="2.5" aria-hidden="true" />
          <span>Create Group</span>
        </button>
      </div>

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
          @click="void socialStore.fetchSocialData(true)"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[11px] font-semibold text-rose-100 transition cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
        >
          <RotateCcw :size="12" aria-hidden="true" />
          <span>Retry</span>
        </button>
      </div>

      <div
        class="p-4 rounded-2xl bg-slate-900/60 border border-slate-800/80 flex flex-col md:flex-row md:items-center justify-between gap-4"
      >
        <div class="relative flex-1 max-w-md">
          <Search
            :size="15"
            aria-hidden="true"
            class="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500 pointer-events-none"
          />
          <input
            v-model="searchQuery"
            type="text"
            autocomplete="off"
            aria-label="Search groups, topics, or tags"
            placeholder="Search groups, topics, or tags..."
            class="w-full pl-9 pr-8 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-emerald-500/50 focus:ring-2 focus:ring-emerald-500/30 transition"
          />
          <button
            v-if="searchQuery"
            type="button"
            aria-label="Clear search"
            @click="searchQuery = ''"
            class="absolute right-2 top-1/2 -translate-y-1/2 p-1 rounded-md text-slate-400 hover:text-white transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          >
            <X :size="13" aria-hidden="true" />
          </button>
        </div>

        <div
          role="group"
          aria-label="Filter by membership"
          class="flex items-center gap-1.5 bg-slate-950 p-1 rounded-xl border border-slate-800 self-start"
        >
          <button
            v-for="tab in membershipTabs"
            :key="tab.key"
            type="button"
            :aria-pressed="membershipFilter === tab.key"
            @click="membershipFilter = tab.key"
            class="px-3 py-1.5 rounded-lg text-xs font-semibold transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
            :class="
              membershipFilter === tab.key
                ? 'bg-emerald-500 text-slate-950 font-bold'
                : 'text-slate-400 hover:text-white'
            "
          >
            {{ tab.label }}
          </button>
        </div>
      </div>

      <div role="group" aria-label="Filter by category" class="flex items-center gap-2 flex-wrap">
        <button
          v-for="cat in categories"
          :key="cat"
          type="button"
          :aria-pressed="selectedCategory === cat"
          @click="selectedCategory = cat"
          class="px-3 py-1.5 rounded-full text-xs font-semibold border transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          :class="
            selectedCategory === cat
              ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-400'
              : 'bg-slate-900/50 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700'
          "
        >
          {{ cat }}
        </button>
      </div>

      <div
        v-if="isLoading"
        aria-busy="true"
        aria-label="Loading groups"
        class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <div
          v-for="i in 6"
          :key="i"
          class="p-4 rounded-2xl bg-slate-900/50 border border-slate-800 flex flex-col gap-3"
        >
          <div class="flex items-center gap-3">
            <div class="w-12 h-12 rounded-xl bg-slate-800 motion-safe:animate-pulse" />
            <div class="flex-1 space-y-2">
              <div class="w-28 h-3.5 bg-slate-800 rounded motion-safe:animate-pulse" />
              <div class="w-20 h-2.5 bg-slate-800/70 rounded motion-safe:animate-pulse" />
            </div>
          </div>
          <div class="w-full h-8 bg-slate-800/50 rounded motion-safe:animate-pulse" />
        </div>
      </div>

      <div
        v-else-if="filteredSquads.length > 0"
        class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <article
          v-for="squad in filteredSquads"
          :key="squad.id"
          class="p-4 rounded-2xl bg-slate-900/70 border border-slate-800 hover:border-emerald-500/40 transition-colors motion-reduce:transition-none flex flex-col justify-between gap-4 group"
        >
          <div class="flex flex-col gap-3">
            <div class="flex items-start justify-between gap-3">
              <div class="flex items-center gap-3 min-w-0">
                <div
                  class="relative w-12 h-12 rounded-xl overflow-hidden border shrink-0 flex items-center justify-center"
                  :class="
                    hasValidImage(squad)
                      ? 'bg-slate-800 border-slate-700'
                      : `${getAvatarTone(squad.name).surface} ${getAvatarTone(squad.name).border}`
                  "
                >
                  <img
                    v-if="hasValidImage(squad)"
                    :src="getSafeSquadImage(squad.image)!"
                    :alt="squad.name"
                    loading="lazy"
                    decoding="async"
                    referrerpolicy="no-referrer"
                    draggable="false"
                    @error="markImageFailed(squad.id)"
                    class="w-full h-full object-cover group-hover:scale-105 transition-transform motion-reduce:transition-none motion-reduce:transform-none"
                  />
                  <span v-else aria-hidden="true" class="font-bold text-sm">
                    {{ getAvatarInitials(squad.name, 2) || '?' }}
                  </span>
                  <span
                    v-if="squad.isJoined && squad.hasActivity"
                    aria-hidden="true"
                    class="absolute top-1 right-1 w-2.5 h-2.5 rounded-full bg-emerald-400 border-2 border-slate-900"
                  />
                </div>
                <div class="min-w-0">
                  <h2 class="text-sm font-bold text-white truncate">{{ squad.name }}</h2>
                  <div class="flex items-center gap-2 text-[11px] text-slate-400 mt-0.5">
                    <span class="flex items-center gap-1 tabular-nums">
                      <Users :size="11" class="text-emerald-400" aria-hidden="true" />
                      {{ squad.membersCount }} {{ squad.membersCount === 1 ? 'member' : 'members' }}
                    </span>
                    <span v-if="squad.category" class="text-slate-600" aria-hidden="true">·</span>
                    <span v-if="squad.category" class="text-slate-400">{{ squad.category }}</span>
                  </div>
                </div>
              </div>
            </div>

            <p class="text-xs text-slate-400 leading-relaxed line-clamp-2">
              {{ squad.description || 'Active student group on Cliq Social.' }}
            </p>

            <div v-if="squad.tags?.length" class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in squad.tags"
                :key="tag"
                class="px-2 py-0.5 rounded-md bg-slate-800/80 border border-slate-700/70 text-[10px] font-semibold text-emerald-400"
              >
                #{{ tag }}
              </span>
            </div>
          </div>

          <div class="pt-3 border-t border-slate-800/70 flex items-center gap-2">
            <template v-if="squad.isJoined">
              <button
                type="button"
                @click="handleOpenGroupChat(squad)"
                class="flex-1 py-2 px-3 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-300"
              >
                <MessageSquare :size="13" aria-hidden="true" />
                <span>Open Chat</span>
              </button>
              <button
                type="button"
                :aria-label="`Leave ${squad.name}`"
                title="Leave group"
                @click="socialStore.leaveSquad(squad.id)"
                class="py-2 px-3 rounded-xl bg-slate-800 hover:bg-rose-500/15 text-slate-300 hover:text-rose-400 border border-slate-700 hover:border-rose-500/30 text-xs font-semibold flex items-center gap-1 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
              >
                <Check :size="13" aria-hidden="true" />
                <span>Joined</span>
              </button>
            </template>

            <button
              v-else
              type="button"
              :aria-label="`Join ${squad.name}`"
              @click="socialStore.joinSquad(squad.id)"
              class="w-full py-2 px-3 rounded-xl bg-emerald-500/15 hover:bg-emerald-500 text-emerald-400 hover:text-slate-950 border border-emerald-500/30 font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
            >
              <Plus :size="14" stroke-width="2.5" aria-hidden="true" />
              <span>Join Group</span>
            </button>
          </div>
        </article>
      </div>

      <div
        v-else
        class="py-16 px-6 rounded-2xl bg-slate-900/40 border border-slate-800 flex flex-col items-center justify-center gap-2.5 text-center"
      >
        <Sparkles :size="24" class="text-slate-600" aria-hidden="true" />
        <p class="text-sm font-semibold text-slate-300">No groups match your filters</p>
        <p class="text-xs text-slate-500">Try clearing your search or switching categories.</p>
        <button
          v-if="hasActiveFilters"
          type="button"
          @click="resetFilters"
          class="mt-1 inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-300"
        >
          <RotateCcw :size="13" aria-hidden="true" />
          <span>Reset filters</span>
        </button>
      </div>
    </div>

    <Teleport to="body">
      <div
        v-if="showCreateModal"
        class="fixed inset-0 z-[120] bg-slate-950/80 backdrop-blur-sm flex items-center justify-center p-4"
        @click.self="closeCreateModal(true)"
      >
        <div
          ref="createModalRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="modalTitleId"
          class="w-full max-w-md rounded-2xl bg-slate-900 border border-slate-800 p-5 shadow-2xl flex flex-col gap-4"
        >
          <div class="flex items-center justify-between">
            <h2 :id="modalTitleId" class="text-base font-bold text-white">Create a Social Group</h2>
            <button
              type="button"
              aria-label="Close create group modal"
              @click="closeCreateModal(true)"
              class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
            >
              <X :size="16" aria-hidden="true" />
            </button>
          </div>

          <form class="flex flex-col gap-3" @submit.prevent="handleCreateGroup">
            <div>
              <label :for="nameInputId" class="block text-[11px] font-semibold text-slate-400 mb-1">
                Group Name
              </label>
              <input
                :id="nameInputId"
                ref="groupNameInputRef"
                v-model="newGroupName"
                type="text"
                maxlength="60"
                required
                placeholder="e.g. UBB Volleyball Squad"
                class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-500/30"
              />
            </div>

            <div>
              <label
                :for="categorySelectId"
                class="block text-[11px] font-semibold text-slate-400 mb-1"
              >
                Category
              </label>
              <select
                :id="categorySelectId"
                v-model="newGroupCategory"
                class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-500/30"
              >
                <option value="Academic">Academic</option>
                <option value="Tech">Tech</option>
                <option value="Hobbies">Hobbies</option>
                <option value="Sports">Sports</option>
              </select>
            </div>

            <div>
              <label
                :for="descTextareaId"
                class="block text-[11px] font-semibold text-slate-400 mb-1"
              >
                Description
              </label>
              <textarea
                :id="descTextareaId"
                v-model="newGroupDescription"
                rows="2"
                maxlength="300"
                placeholder="What is this group about?"
                class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-500/30 resize-none"
              />
            </div>

            <div>
              <label :for="tagsInputId" class="block text-[11px] font-semibold text-slate-400 mb-1">
                Tags (comma-separated)
              </label>
              <input
                :id="tagsInputId"
                v-model="newGroupTags"
                type="text"
                placeholder="e.g. Sports, Weekend, Cluj"
                class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-500/30"
              />
            </div>

            <div class="flex justify-end gap-2 pt-2">
              <button
                type="button"
                @click="closeCreateModal(true)"
                class="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-300 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400"
              >
                Cancel
              </button>
              <button
                type="submit"
                :disabled="!newGroupName.trim()"
                class="px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 disabled:opacity-40 disabled:cursor-not-allowed text-slate-950 font-bold text-xs transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-300"
              >
                Create
              </button>
            </div>
          </form>
        </div>
      </div>
    </Teleport>
  </div>
</template>