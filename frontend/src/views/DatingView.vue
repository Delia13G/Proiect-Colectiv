<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import { SlidersHorizontal, Compass, PauseCircle, ArrowLeft } from 'lucide-vue-next';
import { useAuthStore } from '../stores/useAuthStore';
import { useDatingStore } from '../stores/useDatingStore';
import { useChatStore } from '../stores/useChatStore';
import { useProfileStore } from '../stores/useProfileStore';
import { foldText } from '../utils/text';
import type { ChatLens } from '../types/chat';

import ProfileCard, { type DatingProfile } from '../components/dating/ProfileCard.vue';
import ActionButtons from '../components/dating/ActionButtons.vue';
import FilterDrawer, {
  createDefaultDatingFilters,
  type DatingFilters,
} from '../components/dating/FilterDrawer.vue';
import MatchModal from '../components/dating/MatchModal.vue';
import LikesYou from '../components/dating/LikesYou.vue';

defineProps<{
  activeLens?: ChatLens;
}>();

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const datingStore = useDatingStore();
const chatStore = useChatStore();
const profileStore = useProfileStore();

const { likedProfiles } = storeToRefs(datingStore);

const activePage = computed<'discovery' | 'likes'>(() =>
  route.query.view === 'likes' ? 'likes' : 'discovery'
);

const showFilters = ref(false);
const showMatchModal = ref(false);
const isSwiping = ref(false);

const currentUserName = computed(() => profileStore.profile.core.fullName || 'You');
const currentUserImage = computed(() => profileStore.getEffectiveAvatarForLens('DATE'));
const isVerifiedStudent = computed(() => authStore.isVerifiedStudent);

interface MatchedPerson {
  id: number;
  name: string;
  image: string | null;
  chatId?: number | null;
}

const matchedPerson = ref<MatchedPerson | null>(null);
const profiles = ref<DatingProfile[]>([]);
const currentIndex = ref(0);
const filters = ref<DatingFilters>(createDefaultDatingFilters());

type ActionType = 'pass' | 'like' | 'super-like';

interface HistoryItem {
  profileId: number;
  previousIndex: number;
  action: ActionType;
}

const history = ref<HistoryItem[]>([]);

const currentProfile = computed<DatingProfile | null>(
  () => profiles.value[currentIndex.value] ?? null
);

const canUndo = computed(() => history.value.length > 0 && !isSwiping.value);
const actionsDisabled = computed(
  () => !currentProfile.value || filters.value.isPaused || isSwiping.value
);

const activeFiltersCount = computed(() => {
  const defaults = createDefaultDatingFilters();
  let count = 0;
  if (filters.value.minAge !== defaults.minAge || filters.value.maxAge !== defaults.maxAge) {
    count += 1;
  }
  if (filters.value.maxDistance !== defaults.maxDistance) count += 1;
  count += filters.value.interests.length;
  if (filters.value.verifiedStudentsOnly) count += 1;
  if (filters.value.sameUniversityOnly) count += 1;
  if (filters.value.isPaused) count += 1;
  return count;
});

const loadDeckForFilters = async (activeFilters: DatingFilters) => {
  const loaded = await datingStore.fetchDiscovery({
    minAge: activeFilters.minAge,
    maxAge: activeFilters.maxAge,
    maxDistanceKm: activeFilters.maxDistance,
    verifiedStudentsOnly: activeFilters.verifiedStudentsOnly,
    sameUniversityOnly: activeFilters.sameUniversityOnly,
  });

  const selectedInterestsFolded = activeFilters.interests.map((i) => foldText(i));
  profiles.value =
    selectedInterestsFolded.length === 0
      ? loaded
      : loaded.filter((profile) =>
          selectedInterestsFolded.some((interest) =>
            profile.interests.some((pi) => foldText(pi) === interest)
          )
        );
  currentIndex.value = 0;
  history.value = [];
};

onMounted(async () => {
  void datingStore.fetchSidebarData();
  const savedPrefs = await datingStore.loadPreferences();
  if (savedPrefs) {
    filters.value = {
      minAge: savedPrefs.minAge,
      maxAge: savedPrefs.maxAge,
      maxDistance: savedPrefs.maxDistanceKm,
      interests: [...(savedPrefs.interests ?? [])],
      verifiedStudentsOnly: Boolean(savedPrefs.verifiedStudentsOnly),
      sameUniversityOnly: Boolean(savedPrefs.sameUniversityOnly),
      isPaused: Boolean(savedPrefs.isPaused),
    };
  }
  await loadDeckForFilters(filters.value);
});

const nextProfile = () => {
  if (currentIndex.value < profiles.value.length - 1) {
    currentIndex.value += 1;
  } else {
    currentIndex.value = profiles.value.length;
  }
};

const registerAction = async (action: ActionType) => {
  if (!currentProfile.value || filters.value.isPaused || isSwiping.value) return;

  const profile = currentProfile.value;
  const direction =
    action === 'pass' ? 'PASS' : action === 'like' ? 'LIKE' : 'SUPER_LIKE';

  isSwiping.value = true;
  try {
    const result = await datingStore.swipe(profile.id, direction);

    history.value.push({
      profileId: profile.id,
      previousIndex: currentIndex.value,
      action,
    });

    if (result.matched) {
      const cover = profile.photos[0] ?? '';
      matchedPerson.value = {
        id: profile.id,
        name: profile.name,
        image: cover || null,
        chatId: result.chatId ?? null,
      };
      showMatchModal.value = true;
    }

    nextProfile();
  } finally {
    isSwiping.value = false;
  }
};

const undoProfile = () => {
  if (!canUndo.value) return;
  const lastAction = history.value.pop();
  if (!lastAction) return;
  currentIndex.value = lastAction.previousIndex;
};

const applyFilters = async (newFilters: DatingFilters) => {
  filters.value = {
    ...newFilters,
    interests: [...newFilters.interests],
  };

  await datingStore.savePreferences({
    minAge: filters.value.minAge,
    maxAge: filters.value.maxAge,
    maxDistanceKm: filters.value.maxDistance,
    interests: filters.value.interests,
    verifiedStudentsOnly: filters.value.verifiedStudentsOnly,
    sameUniversityOnly: filters.value.sameUniversityOnly,
    isPaused: filters.value.isPaused,
  });

  await loadDeckForFilters(filters.value);
};

const handleLikeBack = async (profileId: number) => {
  const createdMatch = await datingStore.likeBack(profileId);
  if (!createdMatch) return;

  matchedPerson.value = {
    id: createdMatch.userId,
    name: createdMatch.name,
    image: createdMatch.image || null,
    chatId: createdMatch.chatRoomId ?? null,
  };
  showMatchModal.value = true;
};

const handleSendMessage = async () => {
  if (!matchedPerson.value) return;

  const target = matchedPerson.value;
  showMatchModal.value = false;

  let targetChatId = target.chatId ?? null;
  if (!targetChatId) {
    const resolved = await chatStore.openOrCreateDirectChat('DATE', {
      id: target.id,
      name: target.name,
      avatarUrl: target.image,
    });
    targetChatId = resolved !== null ? Number(resolved) : null;
  }

  if (targetChatId) {
    void router.push({
      name: 'dating-chats',
      params: { id: String(targetChatId) },
    });
  }
};

const continueDiscovery = () => {
  showMatchModal.value = false;
};

const returnToDiscovery = () => {
  void router.push({ name: 'dating' });
};
</script>

<template>
  <div class="relative min-h-full bg-[#090b18] px-4 sm:px-6 py-5 pb-24 md:pb-8 text-white">
    <div
      v-if="activePage === 'discovery'"
      class="mb-4 flex justify-end md:mb-0 md:absolute md:top-5 md:right-7 z-10"
    >
      <button
        type="button"
        @click="showFilters = true"
        class="inline-flex items-center gap-2 rounded-xl border px-4 py-2.5 text-[13px] font-medium text-white transition-colors duration-200 hover:border-rose-500 hover:bg-rose-600/20 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
        :class="
          activeFiltersCount > 0
            ? 'border-rose-500/60 bg-rose-600/15'
            : 'border-white/15 bg-white/[0.07]'
        "
      >
        <SlidersHorizontal :size="17" class="text-rose-400" aria-hidden="true" />
        <span>Filters</span>
        <span
          v-if="activeFiltersCount > 0"
          class="px-1.5 py-0.5 rounded-full text-[10px] font-bold tabular-nums bg-rose-600 text-white leading-none"
        >
          {{ activeFiltersCount }}
        </span>
      </button>
    </div>

    <section
      v-if="activePage === 'discovery'"
      aria-label="Dating discovery"
      class="mx-auto flex w-full max-w-[420px] flex-col items-center pt-1"
    >
      <div class="mb-4 flex w-full items-center justify-between gap-3">
        <div>
          <h1 class="text-xl font-bold text-white">Discover people</h1>
          <p class="text-xs text-slate-400">Maybe your next connection starts here.</p>
        </div>

        <span class="inline-flex items-center gap-2 text-xs text-slate-300 shrink-0">
          <span
            aria-hidden="true"
            class="h-2 w-2 rounded-full"
            :class="
              filters.isPaused
                ? 'bg-amber-400 shadow-[0_0_8px_rgba(251,191,36,0.6)]'
                : 'bg-emerald-500 shadow-[0_0_8px_rgba(34,197,94,0.6)]'
            "
          />
          <span>{{ filters.isPaused ? 'Paused' : 'Dating mode' }}</span>
        </span>
      </div>

      <ProfileCard
        v-if="currentProfile && !filters.isPaused"
        :profile="currentProfile"
      />

      <div
        v-else
        class="mt-6 flex w-full max-w-[420px] flex-col items-center rounded-3xl border border-white/10 bg-slate-900/50 px-7 py-14 text-center shadow-2xl backdrop-blur-md"
      >
        <div
          aria-hidden="true"
          class="mb-5 flex h-16 w-16 items-center justify-center rounded-2xl border border-rose-500/20 bg-rose-500/10 text-rose-500 shadow-[0_0_25px_rgba(244,63,94,0.2)]"
        >
          <PauseCircle v-if="filters.isPaused" :size="30" />
          <Compass v-else :size="30" />
        </div>

        <h2 class="mb-2 text-xl font-bold tracking-tight text-white">
          {{
            filters.isPaused
              ? 'Your Dating profile is paused'
              : 'You have seen everyone nearby!'
          }}
        </h2>

        <p class="mb-7 max-w-[280px] text-sm leading-relaxed text-slate-400">
          {{
            filters.isPaused
              ? 'You can reactivate your profile anytime from your filters.'
              : 'Try changing your preferences to discover more people.'
          }}
        </p>

        <button
          type="button"
          @click="showFilters = true"
          class="inline-flex items-center gap-2 rounded-xl bg-rose-600 px-6 py-3 text-sm font-semibold text-white shadow-lg shadow-rose-600/25 transition-[transform,background-color] duration-200 motion-reduce:transition-none motion-reduce:transform-none hover:-translate-y-0.5 hover:bg-rose-500 active:translate-y-0 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-300"
        >
          <SlidersHorizontal :size="16" aria-hidden="true" />
          <span>Modify Filters</span>
        </button>
      </div>

      <ActionButtons
        v-if="currentProfile && !filters.isPaused"
        :can-undo="canUndo"
        :disabled="actionsDisabled"
        @pass="registerAction('pass')"
        @like="registerAction('like')"
        @super-like="registerAction('super-like')"
        @undo="undoProfile"
      />
    </section>

    <div v-else class="w-full max-w-4xl mx-auto">
      <div class="mb-4">
        <button
          type="button"
          @click="returnToDiscovery"
          class="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 border border-white/10 text-xs font-semibold text-slate-300 hover:text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
        >
          <ArrowLeft :size="15" aria-hidden="true" />
          <span>Back to Discovery</span>
        </button>
      </div>

      <LikesYou
        :profiles="likedProfiles"
        :blurred="false"
        @like-back="handleLikeBack"
      />
    </div>

    <FilterDrawer
      :visible="showFilters"
      :is-verified-student="isVerifiedStudent"
      :initial-filters="filters"
      @close="showFilters = false"
      @apply="applyFilters"
    />

    <MatchModal
      :visible="showMatchModal"
      :current-user-image="currentUserImage"
      :current-user-name="currentUserName"
      :matched-user-image="matchedPerson?.image ?? null"
      :matched-user-name="matchedPerson?.name ?? ''"
      @send-message="handleSendMessage"
      @continue="continueDiscovery"
    />
  </div>
</template>