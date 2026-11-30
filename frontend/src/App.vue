<!-- frontend/src/App.vue -->
<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import TopNavBar from './components/layout/TopNavBar.vue';
import NavigationSidebar from './components/layout/NavigationSidebar.vue';
import { useChatStore } from './stores/useChatStore';
import { useProfileStore } from './stores/useProfileStore';
import { getChatRouteNameForLens, normalizeLens } from './utils/lensTheme';
import type { ChatLens } from './types/chat';

const route = useRoute();
const router = useRouter();
const chatStore = useChatStore();
const profileStore = useProfileStore();

const hideLayout = computed(() => route.meta.hideLayout === true);
const isCompactLayout = computed(() => route.meta.compactSidebar === true);

// Prioritate: route.meta.lens -> ?lens=... (ex. pe /profile) -> fallback pe path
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

const selectionClass = computed(() => {
  if (activeLens.value === 'SOCIAL') return 'selection:bg-emerald-500/30';
  if (activeLens.value === 'DATE') return 'selection:bg-rose-500/30';
  return 'selection:bg-indigo-500/30';
});

const effectiveTopNavAvatar = computed(() =>
  profileStore.getEffectiveAvatarForLens(activeLens.value)
);

// Trimite activeLens doar view-urilor de workspace (evită atribute DOM reziduale pe login/profile)
const viewComponentProps = computed(() =>
  hideLayout.value || route.name === 'profile'
    ? {}
    : { activeLens: activeLens.value }
);

const handleOpenProfile = () => {
  if (route.name === 'profile') return;
  router.push({
    name: 'profile',
    query: { lens: activeLens.value },
  });
};

const handleOpenSettings = () => {
  // TODO: Înlocuiește cu ruta dedicată /settings când este implementată
  handleOpenProfile();
};

const handleLogout = () => {
  chatStore.endActiveCall();
  router.push({ name: 'login' });
};

// Deschide secțiunea Likes You sau revine la Discovery la al doilea click
const handleOpenLikes = () => {
  if (route.name === 'dating' && route.query.view === 'likes') {
    router.push({ name: 'dating' });
  } else {
    router.push({ name: 'dating', query: { view: 'likes' } });
  }
};

// Deschide chat-ul selectat din sidebar în Split-View pe lentila activă
const handleOpenChat = (chatId: number, lens: ChatLens) => {
  const normalizedLens = normalizeLens(lens);
  router.push({
    name: getChatRouteNameForLens(normalizedLens),
    params: { id: String(chatId) },
  });
};
</script>

<template>
  <div
    class="flex flex-col h-screen h-[100dvh] w-full bg-slate-950 text-white overflow-hidden"
    :class="selectionClass"
  >
    <!-- TOPBAR PE TOATĂ LĂȚIMEA ECRANULUI -->
    <TopNavBar
      v-if="!hideLayout"
      class="w-full shrink-0"
      :user-name="profileStore.profile.core.fullName"
      :user-email="profileStore.profile.core.email"
      :user-avatar-url="effectiveTopNavAvatar"
      @open-profile="handleOpenProfile"
      @open-settings="handleOpenSettings"
      @logout="handleLogout"
    />

    <!-- CORPUL APLICAȚIEI (SUB TOPBAR): SIDEBAR + CONȚINUT PRINCIPAL -->
    <div class="flex-1 flex min-h-0 w-full overflow-hidden">
      <NavigationSidebar
        v-if="!hideLayout"
        class="hidden md:flex shrink-0"
        :active-lens="activeLens"
        @open-profile="handleOpenProfile"
        @open-settings="handleOpenSettings"
        @open-likes="handleOpenLikes"
        @open-chat="handleOpenChat"
      />

      <main
        class="flex-1 min-w-0 h-full relative bg-slate-950"
        :class="isCompactLayout ? 'overflow-hidden' : 'overflow-y-auto'"
      >
        <router-view v-slot="{ Component }">
          <transition name="page-fade" mode="out-in">
            <component :is="Component" v-bind="viewComponentProps" />
          </transition>
        </router-view>
      </main>
    </div>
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