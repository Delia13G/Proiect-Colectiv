<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Heart,
  HeartCrack,
  MessageSquareOff,
  AlertCircle,
  RotateCcw,
} from 'lucide-vue-next';
import DateChatCard from './DateChatCard.vue';
import { useDatingStore, type Chat, type Match } from '../../stores/useDatingStore';
import { useChatStore } from '../../stores/useChatStore';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';
import type { ChatEntityId } from '../../types/chat';

const emit = defineEmits<{
  'open-likes': [];
  'open-chat': [chatId: number];
}>();

const router = useRouter();
const datingStore = useDatingStore();
const chatStore = useChatStore();

const { likesCount, matches, sortedChats, isLoading, error, newMatchSeq } =
  storeToRefs(datingStore);

const brokenMatchImageUrls = ref<Set<string>>(new Set());

onMounted(() => {
  void datingStore.fetchSidebarData();
});

const likesSummaryText = computed(() =>
  likesCount.value === 1 ? '1 person likes you' : `${likesCount.value} people like you`
);

const matchItems = computed(() =>
  matches.value.map((match) => {
    const safeImage = sanitizeSafeUrl(match.image, {
      allowBlob: true,
      allowRelative: true,
    });
    return {
      match,
      safeImage,
      hasValidImage: Boolean(safeImage) && !brokenMatchImageUrls.value.has(safeImage!),
      avatarInitials: getAvatarInitials(match.name, 2) || '?',
      avatarTone: getAvatarTone(match.name),
    };
  })
);

const markMatchImageBroken = (url: string) => {
  if (brokenMatchImageUrls.value.has(url)) return;
  const next = new Set(brokenMatchImageUrls.value);
  next.add(url);
  brokenMatchImageUrls.value = next;
};

const navigateToDateChat = (targetChatId: ChatEntityId) => {
  const numericId = Number(targetChatId);
  if (Number.isFinite(numericId)) {
    emit('open-chat', numericId);
  } else {
    void router.push({ name: 'dating-chats', params: { id: String(targetChatId) } });
  }
};

const handleOpenMatch = (match: Match) => {
  const targetChatId = chatStore.openOrCreateDirectChat('DATE', {
    id: `date-match-${match.id}`,
    name: match.name,
    avatarUrl: match.image,
  });
  navigateToDateChat(targetChatId);
};

const handleOpenChat = (chat: Chat) => {
  datingStore.markChatAsRead(chat.id);
  const targetChatId = chatStore.openOrCreateDirectChat('DATE', {
    id: `date-chat-${chat.id}`,
    name: chat.name,
    avatarUrl: chat.image,
  });
  navigateToDateChat(targetChatId);
};

watch(newMatchSeq, (nextVal, prevVal) => {
  if (nextVal <= prevVal) return;

  if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
    try {
      navigator.vibrate([100, 50, 100]);
    } catch {
      // Ignore unsupported vibration
    }
  }

  if (typeof Audio !== 'undefined') {
    try {
      const matchSound = new Audio('/sounds/match-notification.mp3');
      void matchSound.play().catch(() => {});
    } catch {
      // Ignore audio autoplay restrictions
    }
  }
});
</script>

<template>
  <div class="flex-1 flex flex-col gap-5 min-h-0 pb-4">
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
        @click="void datingStore.fetchSidebarData(true)"
        class="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-[10px] font-semibold text-rose-100 transition-colors cursor-pointer shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
      >
        <RotateCcw :size="11" aria-hidden="true" />
        <span>Retry</span>
      </button>
    </div>

    <button
      type="button"
      aria-label="View who liked you"
      @click="emit('open-likes')"
      class="flex items-center gap-3 p-4 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] text-left transition-colors duration-200 hover:bg-slate-800/50 hover:border-rose-500/30 group shadow-lg cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
    >
      <span
        aria-hidden="true"
        class="flex items-center justify-center w-10 h-10 bg-rose-500/20 text-rose-500 rounded-xl shrink-0 transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-110"
      >
        <Heart :size="20" />
      </span>
      <span class="flex-1 min-w-0 block">
        <span class="block text-sm font-bold text-white mb-0.5">Likes You</span>
        <span class="block text-[11px] text-slate-400 truncate">
          <span
            v-if="isLoading"
            class="inline-block w-20 h-3 bg-slate-700/50 rounded motion-safe:animate-pulse"
          />
          <span v-else>{{ likesSummaryText }}</span>
        </span>
      </span>
      <span
        v-if="!isLoading"
        class="bg-rose-500 px-2.5 py-1 rounded-full text-[10px] font-bold tabular-nums text-white shadow-lg shrink-0"
      >
        {{ likesCount }}
      </span>
      <span
        v-else
        class="w-6 h-6 rounded-full bg-slate-700/50 motion-safe:animate-pulse shrink-0"
      />
    </button>

    <section
      aria-label="New matches"
      class="flex flex-col gap-3 p-4 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg shrink-0"
    >
      <div class="flex justify-between items-center">
        <h2 class="text-xs font-semibold tracking-wide text-white uppercase">New Matches</h2>
        <span
          v-if="!isLoading && matches.length > 0"
          class="text-xs text-rose-400 font-semibold tabular-nums"
        >
          {{ matches.length }}
        </span>
      </div>

      <div
        v-if="isLoading"
        aria-busy="true"
        aria-label="Loading matches"
        class="flex gap-4 overflow-x-hidden pb-1 pt-2"
      >
        <div v-for="i in 3" :key="i" class="flex flex-col items-center gap-2 shrink-0">
          <div class="w-[56px] h-[56px] rounded-full bg-slate-700/40 motion-safe:animate-pulse border-[3px] border-slate-900/50" />
          <div class="w-10 h-3 rounded bg-slate-700/40 motion-safe:animate-pulse" />
        </div>
      </div>

      <div
        v-else-if="matchItems.length > 0"
        class="flex gap-4 overflow-x-auto pb-1 pt-2 scrollbar-hide"
      >
        <button
          v-for="{ match, safeImage, hasValidImage, avatarInitials, avatarTone } in matchItems"
          :key="match.id"
          type="button"
          :aria-label="`Open chat with ${match.name}`"
          @click="handleOpenMatch(match)"
          class="flex flex-col items-center gap-2 shrink-0 rounded-xl p-0.5 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 group"
        >
          <span
            class="p-[2px] rounded-full transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105"
            :class="
              match.online
                ? 'bg-gradient-to-br from-rose-500 to-rose-400/50 shadow-[0_0_10px_rgba(225,29,72,0.3)]'
                : 'bg-transparent'
            "
          >
            <span
              class="w-[52px] h-[52px] rounded-full border-[3px] border-slate-900 overflow-hidden flex items-center justify-center"
              :class="hasValidImage ? 'bg-slate-800' : avatarTone.surface"
            >
              <img
                v-if="hasValidImage && safeImage"
                :src="safeImage"
                alt=""
                loading="lazy"
                decoding="async"
                referrerpolicy="no-referrer"
                draggable="false"
                @error="markMatchImageBroken(safeImage)"
                class="w-full h-full object-cover"
              />
              <span v-else aria-hidden="true" class="font-bold text-sm">
                {{ avatarInitials }}
              </span>
            </span>
          </span>
          <span class="text-[11px] font-medium text-slate-300 group-hover:text-white truncate max-w-[60px]">
            {{ match.name }}
          </span>
        </button>
      </div>

      <div v-else class="flex flex-col items-center justify-center gap-1.5 py-3">
        <HeartCrack :size="22" class="text-slate-600/50" aria-hidden="true" />
        <p class="text-[11px] font-medium text-slate-500 text-center">No new matches yet.</p>
      </div>
    </section>

    <section
      aria-label="Active dating chats"
      class="flex-1 flex flex-col gap-3 min-h-0 p-4 rounded-[20px] bg-slate-800/30 backdrop-blur-md border border-white/[0.08] shadow-lg overflow-hidden relative"
    >
      <div class="flex justify-between items-center shrink-0">
        <h2 class="text-xs font-semibold tracking-wide text-white uppercase">Active Chats</h2>
        <span
          v-if="!isLoading && sortedChats.length > 0"
          class="text-xs text-rose-400 font-semibold tabular-nums"
        >
          {{ sortedChats.length }}
        </span>
      </div>

      <div
        v-if="isLoading"
        aria-busy="true"
        aria-label="Loading active chats"
        class="flex flex-col gap-4 overflow-hidden pt-2"
      >
        <div v-for="i in 4" :key="i" class="flex items-center gap-4">
          <div class="w-12 h-12 rounded-full bg-slate-700/40 motion-safe:animate-pulse shrink-0" />
          <div class="flex-1 flex flex-col gap-2">
            <div class="w-24 h-3.5 bg-slate-700/40 rounded motion-safe:animate-pulse" />
            <div class="w-32 h-3 bg-slate-700/30 rounded motion-safe:animate-pulse" />
          </div>
        </div>
      </div>

      <transition-group
        v-else-if="sortedChats.length > 0"
        name="list"
        tag="div"
        class="flex flex-col gap-2 overflow-y-auto pt-2 scrollbar-hide relative"
      >
        <DateChatCard
          v-for="chat in sortedChats"
          :key="chat.id"
          :id="chat.id"
          :name="chat.name"
          :message="chat.message"
          :image="chat.image"
          :unread="chat.unread"
          :online="chat.online"
          :timestamp="chat.timestamp"
          :is-typing="chat.isTyping"
          :message-type="chat.messageType"
          :is-mine="chat.isMine"
          :status="chat.status"
          :is-pinned="chat.isPinned"
          :is-deleting="datingStore.isDeletingChat(chat.id)"
          @click="handleOpenChat(chat)"
          @delete="(id) => void datingStore.deleteChat(id)"
        />
      </transition-group>

      <div v-else class="flex flex-col items-center justify-center gap-2 py-6 h-full">
        <MessageSquareOff :size="24" class="text-slate-600/40" aria-hidden="true" />
        <p class="text-[11px] font-medium text-slate-500 text-center">
          No active conversations.<br />Send a message!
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