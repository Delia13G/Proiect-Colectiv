<script setup lang="ts">
import { ref, computed, nextTick, onUnmounted, useId } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Hand,
  Check,
  MessageCircle,
  Bookmark,
  MapPin,
  BadgeCheck,
  X,
  RotateCcw,
} from 'lucide-vue-next';
import {
  useSocialExploreStore,
  type SocialProfile,
} from '../../stores/useSocialExploreStore';
import { useChatStore } from '../../stores/useChatStore';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { acquireScrollLock, releaseScrollLock } from '../../utils/dom';
import { sanitizeSafeUrl } from '../../utils/url';

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

const router = useRouter();
const exploreStore = useSocialExploreStore();
const chatStore = useChatStore();

const { filteredProfiles, filters, activeFilterCount } = storeToRefs(exploreStore);

const generatedId = useId();
const sortSelectId = `social-sort-${generatedId}`;
const modalTitleId = `social-profile-modal-title-${generatedId}`;
const modalDescId = `social-profile-modal-desc-${generatedId}`;

const activeProfileModal = ref<SocialProfile | null>(null);
const modalDialogRef = ref<HTMLElement | null>(null);
const modalCloseBtnRef = ref<HTMLButtonElement | null>(null);
const failedAvatarIds = ref<Set<number>>(new Set());

let hasModalScrollLock = false;
let previouslyFocusedEl: HTMLElement | null = null;
let isUnmounted = false;

const getSafeAvatar = (url?: string | null): string | null =>
  sanitizeSafeUrl(url, { allowBlob: true, allowRelative: true });

const profileCards = computed(() =>
  filteredProfiles.value.map((person) => {
    const safeAvatar = getSafeAvatar(person.avatar);
    return {
      person,
      safeAvatar,
      hasValidAvatar: Boolean(safeAvatar) && !failedAvatarIds.value.has(person.id),
      avatarTone: getAvatarTone(person.name),
      avatarInitials: getAvatarInitials(person.name, 2) || '?',
    };
  })
);

const activeModalAvatar = computed(() => {
  const modal = activeProfileModal.value;
  if (!modal) return null;
  const safeAvatar = getSafeAvatar(modal.avatar);
  return {
    safeAvatar,
    hasValidAvatar: Boolean(safeAvatar) && !failedAvatarIds.value.has(modal.id),
    avatarTone: getAvatarTone(modal.name),
    avatarInitials: getAvatarInitials(modal.name, 2) || '?',
  };
});

const markAvatarFailed = (id: number) => {
  if (failedAvatarIds.value.has(id)) return;
  const next = new Set(failedAvatarIds.value);
  next.add(id);
  failedAvatarIds.value = next;
};

const handleModalKeyDown = (event: KeyboardEvent) => {
  if (
    !activeProfileModal.value ||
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
    closeProfileModal(true);
    return;
  }

  if (event.key === 'Tab' && modalDialogRef.value) {
    const focusables = Array.from(
      modalDialogRef.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)
    ).filter((el) => el.getClientRects().length > 0);
    if (focusables.length === 0) {
      event.preventDefault();
      return;
    }

    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;

    if (event.shiftKey) {
      if (!active || active === first || !modalDialogRef.value.contains(active)) {
        event.preventDefault();
        last?.focus();
      }
    } else if (!active || active === last || !modalDialogRef.value.contains(active)) {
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

const openProfileModal = (person: SocialProfile) => {
  if (typeof document !== 'undefined') {
    previouslyFocusedEl =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    document.addEventListener('keydown', handleModalKeyDown);
  }

  activeProfileModal.value = person;
  if (!hasModalScrollLock) {
    acquireScrollLock();
    hasModalScrollLock = true;
  }

  nextTick(() => {
    if (!isUnmounted) modalCloseBtnRef.value?.focus();
  });
};

const closeProfileModal = (restoreFocus = true) => {
  if (!activeProfileModal.value) return;
  activeProfileModal.value = null;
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

const handleMessagePerson = async (person: SocialProfile) => {
  closeProfileModal(false);

  const targetChatId = await chatStore.openOrCreateFromSocialChat({
    id: person.id,
    name: person.name,
    avatar: person.avatar,
    active: person.isOnline,
    isGroup: false,
  });

  if (!isUnmounted && targetChatId !== null) {
    void router.push({ name: 'social-chats', params: { id: String(targetChatId) } });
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
  <section aria-label="Explore students" class="w-full flex-1 min-w-0 flex flex-col gap-5">
    <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
      <div class="flex items-center gap-2.5">
        <h2 class="text-xs font-bold uppercase tracking-widest text-slate-300">
          Students / Explore
        </h2>
        <span
          class="px-2.5 py-0.5 rounded-full text-xs font-semibold tabular-nums bg-emerald-500/10 text-emerald-400 border border-emerald-500/20"
        >
          {{ filteredProfiles.length }}
        </span>
      </div>

      <div class="flex items-center gap-2 self-start sm:self-auto">
        <label :for="sortSelectId" class="text-xs text-slate-400">Sort:</label>
        <select
          :id="sortSelectId"
          v-model="filters.sortBy"
          class="px-3 py-1.5 rounded-xl bg-slate-900/90 border border-slate-700/80 text-xs font-medium text-slate-200 focus:outline-none focus:border-emerald-500/60 focus:ring-2 focus:ring-emerald-500/30 cursor-pointer"
        >
          <option value="recommended">Recommended</option>
          <option value="nearest">Nearest</option>
          <option value="online">Online now</option>
        </select>
      </div>
    </div>

    <div
      v-if="profileCards.length > 0"
      class="w-full grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4"
    >
      <article
        v-for="{ person, safeAvatar, hasValidAvatar, avatarTone, avatarInitials } in profileCards"
        :key="person.id"
        class="group rounded-2xl bg-slate-900/65 hover:bg-slate-900/90 border border-white/[0.08] hover:border-emerald-500/35 overflow-hidden transition-colors duration-200 motion-reduce:transition-none flex flex-col justify-between shadow-lg"
      >
        <div>
          <div class="relative h-52 w-full overflow-hidden bg-slate-800">
            <button
              type="button"
              :aria-label="`View ${person.name}'s profile`"
              @click="openProfileModal(person)"
              class="block relative w-full h-full text-left cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-emerald-400"
            >
              <img
                v-if="hasValidAvatar && safeAvatar"
                :src="safeAvatar"
                :alt="person.name"
                loading="lazy"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="markAvatarFailed(person.id)"
                class="w-full h-full object-cover object-top group-hover:scale-105 transition-transform duration-300 motion-reduce:transition-none motion-reduce:transform-none"
              />
              <span
                v-else
                aria-hidden="true"
                class="w-full h-full flex items-center justify-center text-3xl font-extrabold"
                :class="avatarTone.surface"
              >
                {{ avatarInitials }}
              </span>

              <span
                aria-hidden="true"
                class="absolute inset-0 bg-gradient-to-t from-slate-950 via-slate-950/25 to-transparent"
              />

              <span class="absolute top-3 left-3 flex items-center gap-1.5">
                <span
                  v-if="person.isOnline"
                  class="flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-bold bg-emerald-950/85 text-emerald-300 border border-emerald-500/40 backdrop-blur-sm"
                >
                  <span
                    aria-hidden="true"
                    class="w-1.5 h-1.5 rounded-full bg-emerald-400 motion-safe:animate-pulse"
                  />
                  Online
                </span>
                <span
                  class="flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-slate-950/80 text-slate-200 border border-white/10 backdrop-blur-sm tabular-nums"
                >
                  <MapPin :size="11" class="text-emerald-400" aria-hidden="true" />
                  {{ person.distanceKm }} km
                </span>
              </span>

              <span class="absolute bottom-3 left-3.5 right-3.5 block">
                <span class="flex items-center justify-between gap-2">
                  <span class="flex items-center gap-1.5 min-w-0">
                    <span class="text-base font-bold text-white truncate">
                      {{ person.name }}, {{ person.age }}
                    </span>
                    <template v-if="person.isVerified">
                      <BadgeCheck
                        :size="16"
                        class="text-emerald-400 shrink-0"
                        title="Verified student"
                        aria-hidden="true"
                      />
                      <span class="sr-only">Verified student</span>
                    </template>
                  </span>
                  <span class="text-xs font-medium text-slate-300 truncate shrink-0">
                    {{ person.roleLabel }}
                  </span>
                </span>

                <span class="flex items-center gap-1.5 mt-1.5 flex-wrap">
                  <span
                    v-for="fac in person.faculties"
                    :key="fac"
                    class="px-2 py-0.5 rounded-md text-[10px] font-bold uppercase tracking-wide bg-slate-800/90 text-emerald-300 border border-emerald-500/25"
                  >
                    {{ fac }}
                  </span>
                </span>
              </span>
            </button>

            <button
              type="button"
              :aria-pressed="exploreStore.isSaved(person.id)"
              :aria-label="
                exploreStore.isSaved(person.id)
                  ? `Remove ${person.name} from saved`
                  : `Save ${person.name}'s profile`
              "
              :title="exploreStore.isSaved(person.id) ? 'Remove from saved' : 'Save profile'"
              @click="exploreStore.toggleSaved(person.id)"
              class="absolute top-3 right-3 z-10 p-2 rounded-xl bg-slate-950/75 hover:bg-slate-900 border border-white/10 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
              :class="
                exploreStore.isSaved(person.id)
                  ? 'text-emerald-400 border-emerald-500/40'
                  : 'text-slate-300 hover:text-white'
              "
            >
              <Bookmark
                :size="14"
                :fill="exploreStore.isSaved(person.id) ? 'currentColor' : 'none'"
                aria-hidden="true"
              />
            </button>
          </div>

          <div class="p-4 flex flex-col gap-2.5">
            <p class="text-xs text-slate-300 leading-relaxed line-clamp-2">
              {{ person.vibe }}
            </p>
            <div class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in person.interests"
                :key="tag"
                class="px-2 py-0.5 rounded-md text-[10px] font-medium bg-slate-800/70 text-slate-400 border border-slate-700/60"
              >
                #{{ tag }}
              </span>
            </div>
          </div>
        </div>

        <div class="px-4 pb-4 pt-1 flex items-center gap-2">
          <button
            type="button"
            :aria-pressed="exploreStore.isWaved(person.id)"
            @click="exploreStore.toggleWave(person.id)"
            class="flex-1 py-2.5 px-3 rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
            :class="
              exploreStore.isWaved(person.id)
                ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/50'
                : 'bg-emerald-500 hover:bg-emerald-400 text-slate-950 shadow-[0_0_14px_rgba(16,185,129,0.25)]'
            "
          >
            <Check
              v-if="exploreStore.isWaved(person.id)"
              :size="14"
              stroke-width="2.5"
              aria-hidden="true"
            />
            <Hand v-else :size="14" aria-hidden="true" />
            <span class="truncate">
              {{ exploreStore.isWaved(person.id) ? 'Waved' : 'Send Wave' }}
            </span>
          </button>

          <button
            type="button"
            :aria-label="`Message ${person.name}`"
            title="Send message"
            @click="handleMessagePerson(person)"
            class="py-2.5 px-3.5 rounded-xl bg-slate-800/90 hover:bg-slate-700 text-slate-200 hover:text-white border border-slate-700/80 text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
          >
            <MessageCircle :size="14" class="text-emerald-400" aria-hidden="true" />
            <span>Chat</span>
          </button>
        </div>
      </article>
    </div>

    <div
      v-else
      class="py-16 px-6 rounded-2xl bg-slate-900/50 border border-white/[0.08] flex flex-col items-center justify-center text-center gap-3"
    >
      <p class="text-sm font-semibold text-slate-200">
        No students match your current filters
      </p>
      <p class="text-xs text-slate-400 max-w-sm">
        Try expanding the age range, distance, or resetting your active filters.
      </p>
      <button
        v-if="activeFilterCount > 0"
        type="button"
        @click="exploreStore.resetFilters()"
        class="mt-1 flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-300"
      >
        <RotateCcw :size="13" aria-hidden="true" />
        <span>Reset all filters</span>
      </button>
    </div>

    <Teleport to="body">
      <Transition name="modal">
        <div
          v-if="activeProfileModal && activeModalAvatar"
          class="fixed inset-0 z-[120] bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          @click.self="closeProfileModal(true)"
        >
          <div
            ref="modalDialogRef"
            role="dialog"
            aria-modal="true"
            :aria-labelledby="modalTitleId"
            :aria-describedby="modalDescId"
            class="modal-card w-full max-w-lg rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden shadow-2xl flex flex-col max-h-[90vh]"
          >
            <div class="relative w-full bg-slate-950 flex items-center justify-center p-3 border-b border-slate-800/80 min-h-[200px]">
              <img
                v-if="activeModalAvatar.hasValidAvatar && activeModalAvatar.safeAvatar"
                :src="activeModalAvatar.safeAvatar"
                :alt="activeProfileModal.name"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="markAvatarFailed(activeProfileModal.id)"
                class="max-h-[55vh] w-auto max-w-full rounded-xl object-contain"
              />
              <div
                v-else
                aria-hidden="true"
                class="w-28 h-28 rounded-2xl border flex items-center justify-center text-3xl font-extrabold"
                :class="[activeModalAvatar.avatarTone.surface, activeModalAvatar.avatarTone.border]"
              >
                {{ activeModalAvatar.avatarInitials }}
              </div>

              <button
                ref="modalCloseBtnRef"
                type="button"
                aria-label="Close profile details"
                @click="closeProfileModal(true)"
                class="absolute top-3 right-3 p-2 rounded-xl bg-slate-900/90 hover:bg-slate-800 text-slate-200 hover:text-white border border-white/10 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
              >
                <X :size="16" aria-hidden="true" />
              </button>
            </div>

            <div class="p-5 flex flex-col gap-4 overflow-y-auto">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <h3 :id="modalTitleId" class="text-lg font-bold text-white flex items-center gap-1.5">
                    <span>{{ activeProfileModal.name }}, {{ activeProfileModal.age }}</span>
                    <template v-if="activeProfileModal.isVerified">
                      <BadgeCheck
                        :size="17"
                        class="text-emerald-400 shrink-0"
                        title="Verified student"
                        aria-hidden="true"
                      />
                      <span class="sr-only">Verified student</span>
                    </template>
                  </h3>
                  <p class="text-xs text-slate-400 mt-0.5 tabular-nums">
                    {{ activeProfileModal.roleLabel }} · {{ activeProfileModal.distanceKm }} km away
                  </p>
                </div>
                <div class="flex gap-1.5 flex-wrap justify-end">
                  <span
                    v-for="fac in activeProfileModal.faculties"
                    :key="fac"
                    class="px-2 py-0.5 rounded-md text-[10px] font-bold bg-emerald-500/15 text-emerald-300 border border-emerald-500/30"
                  >
                    {{ fac }}
                  </span>
                </div>
              </div>

              <p :id="modalDescId" class="text-xs text-slate-300 leading-relaxed">
                {{ activeProfileModal.vibe }}
              </p>

              <div v-if="activeProfileModal.interests.length > 0" class="flex flex-wrap gap-1.5">
                <span
                  v-for="tag in activeProfileModal.interests"
                  :key="tag"
                  class="px-2 py-0.5 rounded-md text-[10px] font-medium bg-slate-800/80 text-slate-300 border border-slate-700/70"
                >
                  #{{ tag }}
                </span>
              </div>

              <div class="flex gap-2 pt-1">
                <button
                  type="button"
                  :aria-pressed="exploreStore.isWaved(activeProfileModal.id)"
                  @click="exploreStore.toggleWave(activeProfileModal.id)"
                  class="flex-1 py-2.5 px-3 rounded-xl font-bold text-xs transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
                  :class="
                    exploreStore.isWaved(activeProfileModal.id)
                      ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/50'
                      : 'bg-emerald-500 hover:bg-emerald-400 text-slate-950'
                  "
                >
                  {{ exploreStore.isWaved(activeProfileModal.id) ? 'Waved ✓' : 'Send Wave' }}
                </button>
                <button
                  type="button"
                  @click="handleMessagePerson(activeProfileModal)"
                  class="py-2.5 px-4 rounded-xl bg-slate-800 hover:bg-slate-700 text-white font-semibold text-xs border border-slate-700 transition cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
                >
                  Open Chat
                </button>
              </div>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
  </section>
</template>

<style scoped>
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