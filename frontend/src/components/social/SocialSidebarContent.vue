<script setup lang="ts">
import { onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import { Users, MessageSquareOff, AlertCircle, RotateCcw } from 'lucide-vue-next';
import SocialChatCard from './SocialChatCard.vue';
import SocialGroupCard from './SocialGroupCard.vue';
import { useSocialStore } from '../../stores/useSocialStore';
import { useChatStore } from '../../stores/useChatStore';
import type { ChatEntityId } from '../../types/chat';

const emit = defineEmits<{
  'open-all-groups': [];
  'open-chat': [chatId: number];
}>();

const router = useRouter();
const socialStore = useSocialStore();
const chatStore = useChatStore();
const { squads, sortedChats, activeFriendsCount, isLoading, error } = storeToRefs(socialStore);
const { connectionStatus } = storeToRefs(chatStore);

onMounted(() => {
  void socialStore.fetchSocialData();
});

const navigateToSocialChat = (targetChatId: ChatEntityId) => {
  const numericChatId = Number(targetChatId);
  if (Number.isFinite(numericChatId)) {
    emit('open-chat', numericChatId);
  } else {
    void router.push({ name: 'social-chats', params: { id: String(targetChatId) } });
  }
};

const handleOpenAllGroups = () => {
  emit('open-all-groups');
};

const handleOpenGroup = (squadId: number) => {
  const squad = squads.value.find((s) => s.id === squadId);
  if (!squad) return;

  const targetChatId = chatStore.openOrCreateFromSocialChat({
    id: 5000 + squad.id,
    name: squad.name,
    avatar: squad.image,
    isGroup: true,
  });

  navigateToSocialChat(targetChatId);
};

const handleOpenChat = (chatId: number) => {
  const selected = sortedChats.value.find((c) => c.id === chatId);
  if (!selected) return;

  const isGroupChat =
    'isGroup' in selected && typeof selected.isGroup === 'boolean'
      ? selected.isGroup
      : selected.name.toLowerCase().includes('squad');

  const targetChatId = chatStore.openOrCreateFromSocialChat({
    ...selected,
    isGroup: isGroupChat,
  });

  navigateToSocialChat(targetChatId);
};
</script>

<template>
  <div class="flex-1 flex flex-col gap-6 min-h-0 pb-4">
    <div
      v-if="connectionStatus !== 'connected'"
      role="status"
      aria-live="polite"
      class="flex items-center justify-center gap-2 py-2 px-3 rounded-[12px] text-[11px] font-semibold transition-colors shrink-0 shadow-sm border"
      :class="
        connectionStatus === 'offline'
          ? 'bg-rose-500/10 text-rose-400 border-rose-500/20'
          : 'bg-amber-500/10 text-amber-400 border-amber-500/20'
      "
    >
      <span class="relative flex h-2 w-2" aria-hidden="true">
        <span
          class="motion-safe:animate-ping absolute inline-flex h-full w-full rounded-full opacity-75"
          :class="connectionStatus === 'offline' ? 'bg-rose-400' : 'bg-amber-400'"
        />
        <span
          class="relative inline-flex rounded-full h-2 w-2"
          :class="connectionStatus === 'offline' ? 'bg-rose-500' : 'bg-amber-500'"
        />
      </span>
      <span>{{ connectionStatus === 'offline' ? 'Connection lost.' : 'Reconnecting...' }}</span>
    </div>

    <div
      v-if="error"
      role="alert"
      class="flex items-center justify-between gap-2 py-2 px-3 rounded-[12px] bg-rose-500/10 border border-rose-500/25 text-[11px] text-rose-200 shrink-0"
    >
      <span class="flex items-center gap-1.5 min-w-0">
        <AlertCircle :size="13" class="text-rose-400 shrink-0" aria-hidden="true" />
        <span class="truncate">{{ error }}</span>
      </span>
      <button
        type="button"
        @click="socialStore.fetchSocialData(true)"
        class="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[10px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
      >
        <RotateCcw :size="11" aria-hidden="true" />
        <span>Retry</span>
      </button>
    </div>

    <section
      aria-label="Social groups"
      class="flex flex-col gap-2 p-4 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg max-h-[38%] shrink-0 flex-none"
    >
      <div class="flex justify-between items-center mb-1 shrink-0">
        <h3 class="text-xs font-semibold tracking-wide text-white uppercase">Groups</h3>
        <button
          type="button"
          @click="handleOpenAllGroups"
          class="text-[10px] font-bold text-emerald-400 hover:text-emerald-300 transition-colors cursor-pointer rounded px-1 py-0.5 outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
        >
          See all
        </button>
      </div>

      <div v-if="isLoading" aria-busy="true" aria-label="Loading groups" class="flex flex-col gap-3 pt-1">
        <div v-for="i in 2" :key="i" class="flex items-center gap-3">
          <div class="w-10 h-10 rounded-xl bg-slate-700/40 motion-safe:animate-pulse shrink-0" />
          <div class="flex-1 flex flex-col gap-1.5">
            <div class="w-24 h-3 bg-slate-700/40 rounded motion-safe:animate-pulse" />
            <div class="w-16 h-2 bg-slate-700/30 rounded motion-safe:animate-pulse" />
          </div>
        </div>
      </div>

      <div
        v-else-if="squads.length > 0"
        class="flex flex-col gap-1 overflow-y-auto pr-1 pb-1 scrollbar-hide relative -mx-2 px-2"
      >
        <SocialGroupCard
          v-for="squad in squads"
          :key="squad.id"
          :id="squad.id"
          :name="squad.name"
          :image="squad.image"
          :members-count="squad.membersCount"
          :is-joined="squad.isJoined"
          :has-activity="squad.hasActivity"
          @click="handleOpenGroup"
          @join="(id) => socialStore.joinSquad(id)"
        />
      </div>

      <div v-else class="flex flex-col items-center justify-center gap-1.5 py-4">
        <Users :size="20" class="text-slate-600/50" aria-hidden="true" />
        <p class="text-[11px] font-medium text-slate-500 text-center">No suggested groups.</p>
      </div>
    </section>

    <section
      aria-label="Social chats"
      class="flex-1 flex flex-col gap-3 min-h-0 p-4 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg overflow-hidden relative"
    >
      <div class="flex justify-between items-center shrink-0">
        <h3 class="text-xs font-semibold tracking-wide text-white uppercase">Chats</h3>
        <span
          v-if="!isLoading && sortedChats.length > 0"
          class="text-xs text-emerald-400 font-semibold tabular-nums"
        >
          {{ activeFriendsCount }} online
        </span>
      </div>

      <div
        v-if="isLoading"
        aria-busy="true"
        aria-label="Loading chats"
        class="flex flex-col gap-4 overflow-hidden pt-2"
      >
        <div v-for="i in 3" :key="i" class="flex items-center gap-4">
          <div class="w-11 h-11 rounded-full bg-slate-700/40 motion-safe:animate-pulse shrink-0" />
          <div class="flex-1 flex flex-col gap-2">
            <div class="w-20 h-3.5 bg-slate-700/40 rounded motion-safe:animate-pulse" />
            <div class="w-28 h-3 bg-slate-700/30 rounded motion-safe:animate-pulse" />
          </div>
        </div>
      </div>

      <transition-group
        v-else-if="sortedChats.length > 0"
        name="list"
        tag="div"
        class="flex flex-col gap-1.5 overflow-y-auto pt-2 scrollbar-hide relative"
      >
        <SocialChatCard
          v-for="chat in sortedChats"
          :key="chat.id"
          :id="chat.id"
          :name="chat.name"
          :message="chat.message"
          :avatar="chat.avatar"
          :active="chat.active"
          :unread-count="chat.unreadCount"
          :timestamp="chat.timestamp"
          :is-typing="chat.isTyping"
          :message-type="chat.messageType"
          :has-mention="chat.hasMention"
          :is-muted="chat.isMuted"
          :is-pinned="chat.isPinned"
          @click="handleOpenChat"
          @mute="(id) => socialStore.toggleMute(id)"
        />
      </transition-group>

      <div v-else class="flex flex-col items-center justify-center gap-2 py-6 h-full">
        <MessageSquareOff :size="24" class="text-slate-600/40" aria-hidden="true" />
        <p class="text-[11px] font-medium text-slate-500 text-center">
          No messages.<br />Start a conversation!
        </p>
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

@media (prefers-reduced-motion: reduce) {
  .list-move,
  .list-enter-active,
  .list-leave-active {
    transition: none;
  }
  .list-enter-from,
  .list-leave-to {
    transform: none;
  }
}
</style>