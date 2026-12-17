<script setup lang="ts">
import { computed, watch, onMounted, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import TopNavBar from './components/layout/TopNavBar.vue';
import NavigationSidebar from './components/layout/NavigationSidebar.vue';
import DailyQuestionModal from './components/daily/DailyQuestionModal.vue';
import { useChatDrafts } from './composables/useChatDrafts';
import { useAuthStore } from './stores/useAuthStore';
import { useChatStore } from './stores/useChatStore';
import { useDailyQuestionStore } from './stores/useDailyQuestionStore';
import { useProfileStore } from './stores/useProfileStore';
import { getChatRouteNameForLens, normalizeLens } from './utils/lensTheme';
import type { ChatLens } from './types/chat';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const chatStore = useChatStore();
const dailyQuestionStore = useDailyQuestionStore();
const profileStore = useProfileStore();
const { setDraftUserScope } = useChatDrafts();

watch(
  () => chatStore.currentUserId,
  (userId) => {
    setDraftUserScope(userId);
    dailyQuestionStore.setUserScope(userId);
  },
  { immediate: true }
);

const hideLayout = computed(() => route.meta.hideLayout === true);
const isCompactLayout = computed(() => route.meta.compactSidebar === true);

const activeLens = computed<ChatLens>(() => {
  if (route.meta.lens) return normalizeLens(route.meta.lens);

  const rawQueryLens = Array.isArray(route.query.lens)
    ? route.query.lens[0]
    : route.query.lens;
  if (typeof rawQueryLens === 'string' && rawQueryLens.trim()) {
    return normalizeLens(rawQueryLens);
  }

  if (route.path.startsWith('/social')) return 'SOCIAL';
  if (route.path.startsWith('/dating')) return 'DATE';
  return 'PRO';
});

const isActiveLensPaused = computed(
  () => profileStore.profile.lenses[activeLens.value]?.isActive === false
);

const hasUnansweredDailyQuestion = computed(() =>
  dailyQuestionStore.hasUnansweredForLens(activeLens.value)
);

const isDailyQuestionAutoOpenRoute = computed(() => {
  if (hideLayout.value || !authStore.isAuthenticated || isActiveLensPaused.value) {
    return false;
  }
  if (route.name === 'pro-home' || route.name === 'Social') return true;
  if (route.name === 'dating' && route.query.view !== 'likes') return true;
  return false;
});

let dailyAutoOpenTimer: ReturnType<typeof setTimeout> | null = null;

watch(
  [
    hideLayout,
    () => authStore.isAuthenticated,
    isDailyQuestionAutoOpenRoute,
    activeLens,
  ],
  ([layoutHidden, authenticated, shouldAutoOpen, lens], _prev, onCleanup) => {
    if (dailyAutoOpenTimer) {
      clearTimeout(dailyAutoOpenTimer);
      dailyAutoOpenTimer = null;
    }

    if (layoutHidden || !authenticated) return;

    if (!shouldAutoOpen) {
      void dailyQuestionStore.ensureQuestionLoaded(lens);
      return;
    }

    dailyAutoOpenTimer = setTimeout(() => {
      dailyAutoOpenTimer = null;
      void dailyQuestionStore.maybeAutoOpen(lens);
    }, 450);

    onCleanup(() => {
      if (dailyAutoOpenTimer) {
        clearTimeout(dailyAutoOpenTimer);
        dailyAutoOpenTimer = null;
      }
    });
  },
  { immediate: true }
);

const handleVisibilityChange = () => {
  if (typeof document === 'undefined' || document.visibilityState !== 'visible') return;
  if (hideLayout.value || !authStore.isAuthenticated) return;

  if (isDailyQuestionAutoOpenRoute.value) {
    void dailyQuestionStore.maybeAutoOpen(activeLens.value);
  } else {
    void dailyQuestionStore.ensureQuestionLoaded(activeLens.value);
  }
};

onMounted(() => {
  if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', handleVisibilityChange);
  }
});

onUnmounted(() => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('visibilitychange', handleVisibilityChange);
  }
  if (dailyAutoOpenTimer) {
    clearTimeout(dailyAutoOpenTimer);
    dailyAutoOpenTimer = null;
  }
});

const selectionClass = computed(() => {
  if (activeLens.value === 'SOCIAL') return 'selection:bg-emerald-500/30';
  if (activeLens.value === 'DATE') return 'selection:bg-rose-500/30';
  return 'selection:bg-indigo-500/30';
});

const effectiveTopNavAvatar = computed(() =>
  profileStore.getEffectiveAvatarForLens(activeLens.value)
);

const viewComponentProps = computed(() =>
  hideLayout.value || route.name === 'profile'
    ? {}
    : { activeLens: activeLens.value }
);

const handleOpenProfile = () => {
  if (route.name === 'profile') return;
  void router.push({
    name: 'profile',
    query: { lens: activeLens.value },
  });
};

const handleOpenSettings = () => {
  handleOpenProfile();
};

const handleLogout = async () => {
  await authStore.logout(true);
  await router.replace({ name: 'login' });
};

const handleOpenLikes = () => {
  if (route.name === 'dating' && route.query.view === 'likes') {
    void router.push({ name: 'dating' });
  } else {
    void router.push({ name: 'dating', query: { view: 'likes' } });
  }
};

const handleOpenAllGroups = () => {
  if (route.name === 'social-groups' && !route.query.group) return;
  void router.push({ name: 'social-groups' });
};

const handleOpenGroup = (groupId: number) => {
  void router.push({
    name: 'social-groups',
    query: { group: String(groupId) },
  });
};

const handleOpenChat = (chatId: number, lens: ChatLens) => {
  const normalizedLens = normalizeLens(lens);
  void router.push({
    name: getChatRouteNameForLens(normalizedLens),
    params: { id: String(chatId) },
  });
};

const handleOpenDailyQuestion = () => {
  dailyQuestionStore.openModal(activeLens.value);
};
</script>

<template>
  <div
    class="flex flex-col h-screen supports-[height:100dvh]:h-[100dvh] w-full bg-slate-950 text-white overflow-hidden"
    :class="selectionClass"
  >
    <a
      href="#main-content"
      class="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-[250] focus:px-4 focus:py-2 focus:rounded-xl focus:bg-slate-900 focus:text-white focus:text-xs focus:font-semibold focus:border focus:border-white/20 focus:shadow-xl focus:outline-none focus:ring-2 focus:ring-indigo-400"
    >
      Skip to main content
    </a>

    <TopNavBar
      v-if="!hideLayout"
      class="w-full shrink-0"
      :user-name="profileStore.profile.core.fullName"
      :user-email="profileStore.profile.core.email"
      :user-avatar-url="effectiveTopNavAvatar"
      :has-unanswered-daily-question="hasUnansweredDailyQuestion"
      @open-profile="handleOpenProfile"
      @open-settings="handleOpenSettings"
      @logout="handleLogout"
      @open-daily-question="handleOpenDailyQuestion"
    />

    <div class="flex-1 flex min-h-0 w-full overflow-hidden">
      <NavigationSidebar
        v-if="!hideLayout"
        class="hidden md:flex shrink-0"
        :active-lens="activeLens"
        @open-profile="handleOpenProfile"
        @open-settings="handleOpenSettings"
        @open-likes="handleOpenLikes"
        @open-all-groups="handleOpenAllGroups"
        @open-group="handleOpenGroup"
        @open-chat="handleOpenChat"
        @open-daily-question="handleOpenDailyQuestion"
      />

      <main
        id="main-content"
        tabindex="-1"
        class="flex-1 min-w-0 h-full relative bg-slate-950 outline-none"
        :class="isCompactLayout ? 'overflow-hidden' : 'overflow-y-auto'"
      >
        <router-view v-slot="{ Component }">
          <transition name="page-fade" mode="out-in">
            <component :is="Component" v-bind="viewComponentProps" />
          </transition>
        </router-view>
      </main>
    </div>

    <DailyQuestionModal v-if="!hideLayout" />
  </div>
</template>

<style>
html,
body {
  margin: 0;
  padding: 0;
  height: 100%;
  width: 100%;
  overflow: hidden;
}

.page-fade-enter-active,
.page-fade-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}
.page-fade-enter-from {
  opacity: 0;
  transform: translateY(10px);
}
.page-fade-leave-to {
  opacity: 0;
  transform: translateY(-10px);
}

@media (prefers-reduced-motion: reduce) {
  .page-fade-enter-active,
  .page-fade-leave-active {
    transition: none;
  }
  .page-fade-enter-from,
  .page-fade-leave-to {
    transform: none;
  }
}
</style>