<script setup lang="ts">
import { computed, onMounted, useId } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Plus,
  Briefcase,
  MessageSquareOff,
  ChevronDown,
  ChevronRight,
  Compass,
  MessageSquare,
  AlertCircle,
  RotateCcw,
} from 'lucide-vue-next';
import { useLocalStorage } from '@vueuse/core';
import ProProjectCard from './ProProjectCard.vue';
import ProChatCard from './ProChatCard.vue';
import { useProStore } from '../../stores/useProStore';
import { useChatStore } from '../../stores/useChatStore';
import type { ChatEntityId, ChatPresenceStatus } from '../../types/chat';

type ProCardRole = 'Backend' | 'Frontend' | 'UI/UX' | 'Team Lead';
type ProCardPresence = 'online' | 'meeting' | 'focus' | 'offline';

const resolveProCardRole = (
  rawRole?: string,
  isGroup?: boolean
): ProCardRole | undefined => {
  if (isGroup || !rawRole) return undefined;
  const normalized = rawRole.toLowerCase();
  if (normalized.includes('ui') || normalized.includes('ux') || normalized.includes('design')) {
    return 'UI/UX';
  }
  if (normalized.includes('frontend')) return 'Frontend';
  if (normalized.includes('lead') || normalized.includes('mentor')) return 'Team Lead';
  if (
    normalized.includes('backend') ||
    normalized.includes('architect') ||
    normalized.includes('devops')
  ) {
    return 'Backend';
  }
  return undefined;
};

const resolveProPresence = (status?: ChatPresenceStatus | null): ProCardPresence => {
  if (status === 'online') return 'online';
  if (status === 'busy' || status === 'dnd') return 'focus';
  if (status === 'away') return 'meeting';
  return 'offline';
};

const parseSafeTime = (val?: string | number | Date | null): number => {
  if (val === null || val === undefined || val === '') return 0;
  const ms = val instanceof Date ? val.getTime() : new Date(val).getTime();
  return Number.isFinite(ms) ? ms : 0;
};

const emit = defineEmits<{
  'create-project': [];
  'open-project': [projectId: number];
  'project-options': [projectId: number];
  'open-chat': [chatId: number];
}>();

const router = useRouter();
const route = useRoute();
const proStore = useProStore();
const chatStore = useChatStore();

const { projects, isLoading, error } = storeToRefs(proStore);

const generatedId = useId();
const projectsRegionId = `pro-sidebar-projects-${generatedId}`;
const chatsRegionId = `pro-sidebar-chats-${generatedId}`;

const isProjectsOpen = useLocalStorage('cliq-pro-projects-open', true);
const isChatsOpen = useLocalStorage('cliq-pro-chats-open', true);

const isExploreActive = computed(() => route.name === 'pro-home');
const isChatsActive = computed(() => route.name === 'pro-chats');

const sortedTeamChats = computed(() => {
  const list = [...chatStore.getChats('PRO')];
  list.sort((a, b) => {
    const pinnedDiff = Number(Boolean(b.isPinned)) - Number(Boolean(a.isPinned));
    if (pinnedDiff !== 0) return pinnedDiff;
    return (
      parseSafeTime(b.lastMessageAt ?? b.timestamp) -
      parseSafeTime(a.lastMessageAt ?? a.timestamp)
    );
  });

  return list.map((chat) => {
    const profile = chatStore.getProfileDetails(chat.id);
    const rawKind = chat.lastMessageKind;

    return {
      id: chat.id,
      name: chat.name,
      message: chat.message ?? '',
      avatar: chat.avatarUrl ?? null,
      unreadCount: chat.unread,
      timestamp: chat.lastMessageAt ?? chat.timestamp ?? null,
      role: resolveProCardRole(profile?.role, chat.isGroup),
      messageType: rawKind === 'file' ? ('file' as const) : ('text' as const),
      isPinned: Boolean(chat.isPinned),
      presence: resolveProPresence(chat.status),
    };
  });
});

const activeChatsCount = computed(() => sortedTeamChats.value.length);

const unreadMessagesCount = computed(() =>
  chatStore.getTotalUnreadMessages('PRO')
);

const formattedUnread = computed(() =>
  unreadMessagesCount.value > 99 ? '99+' : String(unreadMessagesCount.value)
);

const hasActiveProCall = computed(
  () => chatStore.activeCall?.lens === 'PRO'
);

const conversationsButtonLabel = computed(() => {
  const parts = ['All Conversations'];
  if (unreadMessagesCount.value > 0) parts.push(`${unreadMessagesCount.value} unread`);
  if (hasActiveProCall.value) parts.push('call in progress');
  return parts.join(' · ');
});

onMounted(() => {
  if (projects.value.length === 0) {
    void proStore.fetchProData();
  }
});

const goToExplore = () => {
  if (isExploreActive.value) return;
  void router.push({ name: 'pro-home' });
};

const goToChatList = () => {
  const rawId = Array.isArray(route.params.id) ? route.params.id[0] : route.params.id;
  if (isChatsActive.value && !rawId) return;
  void router.push({ name: 'pro-chats' });
};

const openChat = (chatId: ChatEntityId) => {
  const numericId = Number(chatId);
  if (Number.isFinite(numericId)) {
    emit('open-chat', numericId);
  } else {
    void router.push({ name: 'pro-chats', params: { id: String(chatId) } });
  }
};

const handleCreateProjectClick = () => {
  proStore.openCreateModal();
  emit('create-project');
};

const handleOpenProject = (id: number) => {
  proStore.openProjectModal(id);
  emit('open-project', id);
};

const handleProjectOptions = (id: number) => {
  proStore.openProjectModal(id);
  emit('project-options', id);
};
</script>

<template>
  <div class="flex-1 flex flex-col gap-4 min-h-0 pb-4">
    <nav aria-label="PRO workspace links" class="flex flex-col gap-2 px-2 shrink-0 mt-1">
      <button
        type="button"
        :aria-current="isExploreActive ? 'page' : undefined"
        @click="goToExplore"
        class="w-full flex items-center gap-3 px-4 py-2.5 rounded-xl transition-colors cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
        :class="
          isExploreActive
            ? 'bg-indigo-500/10 hover:bg-indigo-500/20 border border-indigo-500/20'
            : 'bg-slate-800/30 hover:bg-slate-800/80 border border-white/5'
        "
      >
        <Compass
          :size="18"
          class="transition-transform motion-reduce:transition-none motion-reduce:transform-none shrink-0"
          :class="
            isExploreActive
              ? 'text-indigo-400 group-hover:scale-110'
              : 'text-slate-400 group-hover:text-indigo-300 group-hover:scale-110'
          "
          aria-hidden="true"
        />
        <span
          class="text-sm transition-colors truncate"
          :class="
            isExploreActive
              ? 'font-bold text-white tracking-wide'
              : 'font-semibold text-slate-300 group-hover:text-white'
          "
        >
          Explore Workspace
        </span>
      </button>

      <button
        type="button"
        :aria-label="conversationsButtonLabel"
        :aria-current="isChatsActive ? 'page' : undefined"
        @click="goToChatList"
        class="w-full flex items-center gap-3 px-4 py-2.5 rounded-xl transition-colors cursor-pointer group outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
        :class="
          isChatsActive
            ? 'bg-indigo-500/10 hover:bg-indigo-500/20 border border-indigo-500/20'
            : 'bg-slate-800/30 hover:bg-slate-800/80 border border-white/5'
        "
      >
        <MessageSquare
          :size="18"
          class="transition-transform motion-reduce:transition-none motion-reduce:transform-none shrink-0"
          :class="
            isChatsActive
              ? 'text-indigo-400 group-hover:scale-110'
              : 'text-slate-400 group-hover:text-indigo-300'
          "
          aria-hidden="true"
        />
        <span
          class="flex-1 text-left text-sm transition-colors truncate"
          :class="
            isChatsActive
              ? 'font-bold text-white tracking-wide'
              : 'font-semibold text-slate-300 group-hover:text-white'
          "
        >
          All Conversations
        </span>

        <span
          v-if="hasActiveProCall || unreadMessagesCount > 0"
          class="flex items-center gap-1.5 shrink-0"
        >
          <span
            v-if="hasActiveProCall"
            title="Call in progress"
            aria-hidden="true"
            class="w-2 h-2 rounded-full bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.7)] motion-safe:animate-pulse"
          />

          <transition name="badge-pop">
            <span
              v-if="unreadMessagesCount > 0"
              aria-hidden="true"
              class="min-w-[20px] h-5 px-1.5 rounded-full bg-indigo-500 text-white text-[11px] font-bold leading-none tabular-nums flex items-center justify-center shadow-[0_0_10px_rgba(99,102,241,0.5)]"
            >
              {{ formattedUnread }}
            </span>
          </transition>
        </span>
      </button>
    </nav>

    <div
      v-if="error"
      role="alert"
      class="mx-2 px-3 py-2 rounded-xl bg-rose-500/10 border border-rose-500/25 flex items-center justify-between gap-2 text-[11px] text-rose-200 shrink-0"
    >
      <span class="flex items-center gap-1.5 min-w-0">
        <AlertCircle :size="13" class="text-rose-400 shrink-0" aria-hidden="true" />
        <span class="truncate">{{ error }}</span>
      </span>
      <button
        type="button"
        @click="void proStore.fetchProData()"
        class="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[10px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
      >
        <RotateCcw :size="11" aria-hidden="true" />
        <span>Retry</span>
      </button>
    </div>

    <section
      aria-label="My Projects"
      class="flex flex-col p-4 mx-2 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg shrink-0 flex-none transition-[max-height] duration-300 motion-reduce:transition-none"
      :class="isProjectsOpen ? 'max-h-[45%]' : 'max-h-[60px]'"
    >
      <div class="flex justify-between items-center gap-2 shrink-0">
        <button
          type="button"
          :aria-expanded="isProjectsOpen"
          :aria-controls="projectsRegionId"
          @click="isProjectsOpen = !isProjectsOpen"
          class="flex items-center gap-1.5 min-w-0 flex-1 text-left cursor-pointer group rounded-md py-0.5 outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
        >
          <ChevronDown
            v-if="isProjectsOpen"
            :size="16"
            class="text-slate-400 group-hover:text-white transition-colors shrink-0"
            aria-hidden="true"
          />
          <ChevronRight
            v-else
            :size="16"
            class="text-slate-400 group-hover:text-white transition-colors shrink-0"
            aria-hidden="true"
          />
          <span class="text-xs font-semibold tracking-wide text-white uppercase truncate">
            My Projects
          </span>
        </button>

        <button
          type="button"
          aria-label="Create new project"
          @click="handleCreateProjectClick"
          class="flex items-center gap-1 text-[11px] font-bold text-indigo-400 hover:text-indigo-300 bg-indigo-500/10 hover:bg-indigo-500/20 px-2 py-1 rounded-md transition-colors focus-visible:ring-2 focus-visible:ring-indigo-400 outline-none cursor-pointer shrink-0"
        >
          <Plus :size="14" aria-hidden="true" />
          <span>New</span>
        </button>
      </div>

      <div
        v-show="isProjectsOpen"
        :id="projectsRegionId"
        class="flex flex-col mt-4 overflow-hidden h-full"
      >
        <div
          v-if="isLoading"
          aria-busy="true"
          aria-label="Loading projects"
          class="flex flex-col gap-2"
        >
          <div v-for="i in 2" :key="i" class="flex items-center gap-3 p-2.5">
            <div class="w-10 h-10 rounded-xl bg-slate-700/40 motion-safe:animate-pulse shrink-0" />
            <div class="flex-1 flex flex-col gap-2">
              <div class="w-3/4 h-3.5 bg-slate-700/40 rounded motion-safe:animate-pulse" />
              <div class="w-1/2 h-3 bg-slate-700/30 rounded motion-safe:animate-pulse" />
            </div>
          </div>
        </div>

        <transition-group
          v-else-if="projects.length > 0"
          name="list"
          tag="div"
          class="flex flex-col gap-1.5 overflow-y-auto pr-1 pb-1 scrollbar-hide relative -mx-2 px-2 h-full"
        >
          <ProProjectCard
            v-for="project in projects"
            :key="project.id"
            :id="project.id"
            :title="project.title"
            :category="project.category"
            :icon="project.icon"
            :is-new="project.isNew"
            :progress="project.progress"
            :due-soon="project.dueSoon"
            @click="handleOpenProject"
            @open-options="handleProjectOptions"
          />
        </transition-group>

        <div v-else class="flex flex-col items-center justify-center gap-2 py-5 h-full">
          <Briefcase :size="24" class="text-slate-600/50" aria-hidden="true" />
          <p class="text-[11px] font-medium text-slate-500 text-center">
            No active projects.<br />Click "New" to begin.
          </p>
        </div>
      </div>
    </section>

    <section
      aria-label="Team Chats"
      class="flex flex-col p-4 mx-2 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg flex-1 min-h-0 overflow-hidden transition-[max-height] duration-300 motion-reduce:transition-none"
      :class="isChatsOpen ? '' : 'max-h-[60px] !flex-none'"
    >
      <button
        type="button"
        :aria-expanded="isChatsOpen"
        :aria-controls="chatsRegionId"
        @click="isChatsOpen = !isChatsOpen"
        class="w-full flex justify-between items-center gap-2 cursor-pointer group shrink-0 rounded-md py-0.5 outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
      >
        <span class="flex items-center gap-1.5 min-w-0">
          <ChevronDown
            v-if="isChatsOpen"
            :size="16"
            class="text-slate-400 group-hover:text-white transition-colors shrink-0"
            aria-hidden="true"
          />
          <ChevronRight
            v-else
            :size="16"
            class="text-slate-400 group-hover:text-white transition-colors shrink-0"
            aria-hidden="true"
          />
          <span class="text-xs font-semibold tracking-wide text-white uppercase truncate">
            Team Chats
          </span>
        </span>

        <span
          v-if="isChatsOpen && activeChatsCount > 0"
          class="text-xs text-indigo-400 font-semibold tabular-nums shrink-0"
        >
          {{ activeChatsCount }} active
        </span>
        <span
          v-else-if="!isChatsOpen && unreadMessagesCount > 0"
          aria-hidden="true"
          class="w-2.5 h-2.5 bg-indigo-500 rounded-full shadow-[0_0_8px_rgba(99,102,241,0.6)] shrink-0"
        />
      </button>

      <div
        v-show="isChatsOpen"
        :id="chatsRegionId"
        class="flex flex-col mt-4 overflow-hidden h-full"
      >
        <transition-group
          v-if="sortedTeamChats.length > 0"
          name="list"
          tag="div"
          class="flex flex-col gap-1.5 overflow-y-auto pr-1 pb-1 scrollbar-hide relative h-full"
        >
          <ProChatCard
            v-for="chat in sortedTeamChats"
            :key="chat.id"
            :id="chat.id"
            :name="chat.name"
            :message="chat.message"
            :avatar="chat.avatar"
            :unread-count="chat.unreadCount"
            :timestamp="chat.timestamp"
            :role="chat.role"
            :message-type="chat.messageType"
            :is-pinned="chat.isPinned"
            :presence="chat.presence"
            @click="openChat"
            @action="(id) => chatStore.toggleRead('PRO', id)"
          />
        </transition-group>

        <div v-else class="flex flex-col items-center justify-center gap-2 py-6 h-full">
          <MessageSquareOff :size="24" class="text-slate-600/40" aria-hidden="true" />
          <p class="text-[11px] font-medium text-slate-500 text-center">
            No active discussions.<br />Invite your team!
          </p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.list-move,
.list-enter-active,
.list-leave-active {
  transition: opacity 0.3s ease, transform 0.3s cubic-bezier(0.25, 1, 0.5, 1);
}
.list-enter-from,
.list-leave-to {
  opacity: 0;
  transform: translateX(-24px);
}
.list-leave-active {
  position: absolute;
  width: 100%;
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
  .list-move,
  .list-enter-active,
  .list-leave-active,
  .badge-pop-enter-active,
  .badge-pop-leave-active {
    transition: none;
  }
  .list-enter-from,
  .list-leave-to,
  .badge-pop-enter-from,
  .badge-pop-leave-to {
    transform: none;
  }
}
</style>