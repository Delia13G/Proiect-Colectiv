<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  Compass,
  MessageSquare,
  PanelLeftOpen,
  PanelLeftClose,
  Flame,
  Users,
  Sparkles,
} from 'lucide-vue-next';
import UserMiniProfile from './UserMiniProfile.vue';
import ProSidebarContent from '../pro/ProSidebarContent.vue';
import SocialSidebarContent from '../social/SocialSidebarContent.vue';
import DateSidebarContent from '../dating/DateSidebarContent.vue';
import { useChatStore } from '../../stores/useChatStore';
import { useDailyQuestionStore } from '../../stores/useDailyQuestionStore';
import { useProfileStore } from '../../stores/useProfileStore';
import { getLensTheme, getChatRouteNameForLens } from '../../utils/lensTheme';
import { DATE_LOOKING_FOR_OPTIONS } from '../../types/profile';
import type { ChatLens } from '../../types/chat';

const props = defineProps<{
  activeLens: ChatLens;
}>();

const emit = defineEmits<{
  'create-project': [];
  'open-project': [id: number];
  'project-options': [id: number];
  'open-group': [id: number];
  'open-all-groups': [];
  'open-likes': [];
  'open-chat': [id: number, lens: ChatLens];
  'open-profile': [];
  'open-settings': [];
  'open-daily-question': [];
}>();

const route = useRoute();
const router = useRouter();
const chatStore = useChatStore();
const dailyQuestionStore = useDailyQuestionStore();
const profileStore = useProfileStore();

const isCompactRoute = computed(() => route.meta.compactSidebar === true);
const isManuallyExpanded = ref(false);
const expandBtnRef = ref<HTMLButtonElement | null>(null);
const collapseBtnRef = ref<HTMLButtonElement | null>(null);
let isUnmounted = false;

watch([isCompactRoute, () => props.activeLens, () => route.fullPath], () => {
  isManuallyExpanded.value = false;
});

const isCollapsed = computed(() => isCompactRoute.value && !isManuallyExpanded.value);

const railTheme = computed(() => getLensTheme(props.activeLens));

const dailyQuestionStatus = computed(() =>
  dailyQuestionStore.getStatusForLens(props.activeLens)
);

const hasUnansweredDailyQuestion = computed(() => dailyQuestionStatus.value === 'new');

const miniProfileName = computed(
  () => profileStore.profile.core.fullName.trim() || chatStore.currentUserName
);

const miniProfileAvatarUrl = computed(
  () =>
    profileStore.getEffectiveAvatarForLens(props.activeLens) ??
    chatStore.currentUserAvatarUrl
);

const miniProfileVerified = computed(
  () =>
    props.activeLens === 'PRO' &&
    Boolean(
      profileStore.profile.core.emailVerified && profileStore.profile.core.email.trim()
    )
);

const miniProfileSubtitle = computed<string | undefined>(() => {
  const activeLensProfile = profileStore.profile.lenses[props.activeLens];
  if (!activeLensProfile.isActive) return 'Paused';

  if (props.activeLens === 'PRO') {
    return profileStore.profile.lenses.PRO.headline.trim() || undefined;
  }
  if (props.activeLens === 'SOCIAL') {
    return profileStore.profile.lenses.SOCIAL.vibeStatus.trim() || undefined;
  }
  const lookingFor = profileStore.profile.lenses.DATE.lookingFor;
  return DATE_LOOKING_FOR_OPTIONS.find((opt) => opt.value === lookingFor)?.label;
});

const unreadCount = computed(() => {
  const total = chatStore.getTotalUnreadMessages(props.activeLens);
  return Number.isFinite(total) && total > 0 ? Math.floor(total) : 0;
});

const formattedUnread = computed(() =>
  unreadCount.value > 99 ? '99+' : String(unreadCount.value)
);

const hasActiveCall = computed(
  () => chatStore.activeCall?.lens === props.activeLens
);

const exploreRouteName = computed<'pro-home' | 'Social' | 'dating'>(() => {
  if (props.activeLens === 'SOCIAL') return 'Social';
  if (props.activeLens === 'DATE') return 'dating';
  return 'pro-home';
});

const chatsRouteName = computed(() => getChatRouteNameForLens(props.activeLens));

const exploreButtonLabel = computed(() => {
  if (props.activeLens === 'SOCIAL') return 'Social Feed';
  if (props.activeLens === 'DATE') return 'Date Discover';
  return 'Pro Explore';
});

const chatsButtonLabel = computed(() => {
  const parts = ['All Conversations'];
  if (unreadCount.value > 0) parts.push(`${unreadCount.value} unread`);
  if (hasActiveCall.value) parts.push('call in progress');
  return parts.join(' · ');
});

const isChatsActive = computed(() => route.name === chatsRouteName.value);

const isExploreActive = computed(
  () => !isChatsActive.value && route.name === exploreRouteName.value
);

const goToExplore = () => {
  if (route.name === exploreRouteName.value) return;
  void router.push({ name: exploreRouteName.value });
};

const goToChats = () => {
  const rawId = Array.isArray(route.params.id) ? route.params.id[0] : route.params.id;
  if (route.name === chatsRouteName.value && !rawId) return;
  void router.push({ name: chatsRouteName.value });
};

const expandSidebar = () => {
  isManuallyExpanded.value = true;
  nextTick(() => {
    if (!isUnmounted) collapseBtnRef.value?.focus();
  });
};

const collapseSidebar = () => {
  isManuallyExpanded.value = false;
  nextTick(() => {
    if (!isUnmounted) expandBtnRef.value?.focus();
  });
};

onUnmounted(() => {
  isUnmounted = true;
});
</script>

<template>
  <aside
    aria-label="Primary sidebar"
    class="h-full min-h-0 shrink-0 flex flex-col bg-slate-900/40 backdrop-blur-xl border-r border-white/10 select-none overflow-hidden relative z-20 transition-[width,padding] duration-200 ease-out motion-reduce:transition-none"
    :class="isCollapsed ? 'w-[76px] px-2.5 py-4 items-center gap-4' : 'w-72 p-4 gap-5'"
  >
    <UserMiniProfile
      :active-lens="activeLens"
      :name="miniProfileName"
      :subtitle="miniProfileSubtitle"
      :avatar-url="miniProfileAvatarUrl"
      :verified="miniProfileVerified"
      :user-status="profileStore.profile.core.presenceStatus"
      :connection-status="chatStore.connectionStatus"
      :collapsed="isCollapsed"
      @open-profile="emit('open-profile')"
      @open-settings="emit('open-settings')"
    />

    <div v-if="isCollapsed" class="flex-1 flex flex-col items-center justify-between w-full min-h-0">
      <nav aria-label="Workspace navigation" class="flex flex-col items-center gap-2.5 w-full">
        <button
          type="button"
          @click="goToExplore"
          :title="exploreButtonLabel"
          :aria-label="exploreButtonLabel"
          :aria-current="isExploreActive ? 'page' : undefined"
          class="w-11 h-11 rounded-xl border flex items-center justify-center transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950"
          :class="[
            railTheme.focusVisibleRing,
            isExploreActive
              ? railTheme.active
              : 'border-white/5 bg-slate-800/40 text-slate-400 hover:text-white hover:bg-slate-800',
          ]"
        >
          <Flame v-if="activeLens === 'DATE'" :size="20" aria-hidden="true" />
          <Users v-else-if="activeLens === 'SOCIAL'" :size="20" aria-hidden="true" />
          <Compass v-else :size="20" aria-hidden="true" />
        </button>

        <button
          type="button"
          @click="goToChats"
          :title="chatsButtonLabel"
          :aria-label="chatsButtonLabel"
          :aria-current="isChatsActive ? 'page' : undefined"
          class="relative w-11 h-11 rounded-xl border flex items-center justify-center transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950"
          :class="[
            railTheme.focusVisibleRing,
            isChatsActive
              ? railTheme.active
              : 'border-white/5 bg-slate-800/40 text-slate-400 hover:text-white hover:bg-slate-800',
          ]"
        >
          <MessageSquare :size="20" aria-hidden="true" />

          <transition name="badge-pop">
            <span
              v-if="unreadCount > 0"
              aria-hidden="true"
              class="absolute -top-1.5 -right-1.5 min-w-[19px] h-[19px] px-1 rounded-full text-[10px] font-bold leading-none tabular-nums text-white border-2 border-slate-950 flex items-center justify-center pointer-events-none"
              :class="railTheme.badge"
            >
              {{ formattedUnread }}
            </span>
          </transition>

          <span
            v-if="hasActiveCall"
            aria-hidden="true"
            class="absolute -bottom-1 -right-1 w-3 h-3 rounded-full bg-emerald-400 border-2 border-slate-950 motion-safe:animate-pulse pointer-events-none"
          />
        </button>

        <button
          type="button"
          @click="emit('open-daily-question')"
          title="Daily Question"
          aria-label="Open Daily Question"
          class="relative w-11 h-11 rounded-xl border border-white/5 bg-slate-800/40 text-slate-400 hover:text-white hover:bg-slate-800 flex items-center justify-center transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950"
          :class="railTheme.focusVisibleRing"
        >
          <Sparkles :size="19" aria-hidden="true" />
          <span
            v-if="hasUnansweredDailyQuestion"
            aria-hidden="true"
            class="absolute -top-1 -right-1 w-2.5 h-2.5 rounded-full border-2 border-slate-950 pointer-events-none"
            :class="railTheme.badge"
          />
        </button>
      </nav>

      <button
        ref="expandBtnRef"
        type="button"
        @click="expandSidebar"
        :aria-expanded="false"
        title="Expand sidebar"
        aria-label="Expand sidebar"
        class="w-11 h-11 rounded-xl border border-white/5 bg-slate-800/40 hover:bg-slate-800 text-slate-400 hover:text-white flex items-center justify-center transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950"
      >
        <PanelLeftOpen :size="18" aria-hidden="true" />
      </button>
    </div>

    <template v-else>
      <button
        v-if="isCompactRoute"
        ref="collapseBtnRef"
        type="button"
        @click="collapseSidebar"
        :aria-expanded="true"
        class="flex items-center justify-between px-3 py-1.5 -mt-2 rounded-xl bg-slate-800/50 hover:bg-slate-800 border border-white/5 text-xs font-medium text-slate-400 hover:text-white transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-slate-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 shrink-0"
      >
        <span>Collapse sidebar</span>
        <PanelLeftClose :size="15" aria-hidden="true" />
      </button>

      <button
        type="button"
        @click="emit('open-daily-question')"
        class="w-full shrink-0 flex items-center justify-between gap-2.5 px-3 py-2.5 rounded-xl border text-left transition-colors motion-reduce:transition-none cursor-pointer outline-none focus-visible:ring-2"
        :class="[
          railTheme.focusVisibleRing,
          hasUnansweredDailyQuestion
            ? railTheme.soft
            : 'border-white/10 bg-white/[0.03] text-slate-300 hover:bg-white/[0.07]',
        ]"
      >
        <span class="flex items-center gap-2 min-w-0">
          <Sparkles :size="16" class="shrink-0" :class="railTheme.text" aria-hidden="true" />
          <span class="text-xs font-semibold truncate">Daily Question</span>
        </span>
        <span
          v-if="dailyQuestionStatus === 'new' || dailyQuestionStatus === 'done'"
          class="shrink-0 text-[10px] font-bold px-2 py-0.5 rounded-full"
          :class="
            dailyQuestionStatus === 'new'
              ? `${railTheme.bg} text-white`
              : 'bg-white/10 text-slate-400'
          "
        >
          {{ dailyQuestionStatus === 'new' ? 'New' : 'Done' }}
        </span>
      </button>

      <transition name="lens-fade" mode="out-in">
        <ProSidebarContent
          v-if="activeLens === 'PRO'"
          key="pro"
          @create-project="emit('create-project')"
          @open-project="(id: number) => emit('open-project', id)"
          @project-options="(id: number) => emit('project-options', id)"
          @open-chat="(id: number) => emit('open-chat', id, 'PRO')"
        />

        <SocialSidebarContent
          v-else-if="activeLens === 'SOCIAL'"
          key="social"
          @open-group="(id: number) => emit('open-group', id)"
          @open-all-groups="emit('open-all-groups')"
          @open-chat="(id: number) => emit('open-chat', id, 'SOCIAL')"
        />

        <DateSidebarContent
          v-else-if="activeLens === 'DATE'"
          key="date"
          @open-likes="emit('open-likes')"
          @open-chat="(id: number) => emit('open-chat', id, 'DATE')"
        />
      </transition>
    </template>
  </aside>
</template>

<style scoped>
.lens-fade-enter-active,
.lens-fade-leave-active {
  transition: opacity 0.25s ease, transform 0.25s cubic-bezier(0.25, 1, 0.5, 1);
}
.lens-fade-enter-from {
  opacity: 0;
  transform: translateX(-15px);
}
.lens-fade-leave-to {
  opacity: 0;
  transform: translateX(15px);
}

.badge-pop-enter-active,
.badge-pop-leave-active {
  transition: opacity 0.16s ease, transform 0.16s cubic-bezier(0.34, 1.56, 0.64, 1);
}
.badge-pop-enter-from,
.badge-pop-leave-to {
  opacity: 0;
  transform: scale(0.6);
}

@media (prefers-reduced-motion: reduce) {
  .lens-fade-enter-active,
  .lens-fade-leave-active,
  .badge-pop-enter-active,
  .badge-pop-leave-active {
    transition: none;
  }
  .lens-fade-enter-from,
  .lens-fade-leave-to,
  .badge-pop-enter-from,
  .badge-pop-leave-to {
    transform: none;
  }
}
</style>