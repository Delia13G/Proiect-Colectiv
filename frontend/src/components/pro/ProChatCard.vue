<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import {
  Code,
  Link as LinkIcon,
  FileText,
  Pin,
  AtSign,
  AlertTriangle,
  CheckSquare,
  Calendar,
  Headphones,
  GitBranch,
} from 'lucide-vue-next';
import { useSwipe } from '@vueuse/core';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';
import type { ChatEntityId } from '../../types/chat';

const props = withDefaults(
  defineProps<{
    id: ChatEntityId;
    name: string;
    message: string;
    avatar?: string | null;
    unreadCount?: number;
    timestamp?: string | number | Date | null;
    role?: 'Backend' | 'Frontend' | 'UI/UX' | 'Team Lead';
    activityStatus?: 'typing' | 'uploading' | 'coding';
    messageType?: 'text' | 'file' | 'code_snippet' | 'link';
    hasMention?: boolean;
    isUrgent?: boolean;
    isPinned?: boolean;
    presence?: 'online' | 'meeting' | 'focus' | 'offline';
    repliesCount?: number;
  }>(),
  {
    avatar: null,
    unreadCount: 0,
    timestamp: null,
    role: undefined,
    activityStatus: undefined,
    messageType: 'text',
    hasMention: false,
    isUrgent: false,
    isPinned: false,
    presence: 'offline',
    repliesCount: 0,
  }
);

const emit = defineEmits<{
  click: [id: ChatEntityId];
  action: [id: ChatEntityId];
}>();

const displayName = computed(() => props.name.trim() || 'Teammate');

const safeAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.avatar, { allowBlob: true, allowRelative: true })
);

const imageError = ref(false);

watch(safeAvatarUrl, () => {
  imageError.value = false;
});

const hasValidAvatar = computed(() => Boolean(safeAvatarUrl.value) && !imageError.value);
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');
const avatarTone = computed(() => getAvatarTone(displayName.value));

const safeUnreadCount = computed(() =>
  typeof props.unreadCount === 'number' && Number.isFinite(props.unreadCount) && props.unreadCount > 0
    ? Math.floor(props.unreadCount)
    : 0
);

const formattedUnread = computed(() =>
  safeUnreadCount.value > 9 ? '9+' : String(safeUnreadCount.value)
);

const formattedTime = computed(() => {
  if (props.timestamp === null || props.timestamp === undefined || props.timestamp === '') {
    return '';
  }
  const date = new Date(props.timestamp);
  if (Number.isNaN(date.getTime())) return '';

  const now = new Date();
  const diffInMinutes = Math.floor((now.getTime() - date.getTime()) / 60_000);

  if (diffInMinutes < 1) return 'Now';
  if (diffInMinutes < 60) return `${diffInMinutes}m`;
  if (date.toDateString() === now.toDateString()) {
    return date.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  }

  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  if (date.toDateString() === yesterday.toDateString()) return 'Yesterday';

  return date.toLocaleDateString('en-US', { day: 'numeric', month: 'short' });
});

const quickActionLabel = computed(() =>
  safeUnreadCount.value > 0
    ? `Mark ${displayName.value} as read`
    : `Mark ${displayName.value} as unread`
);

const cardRef = ref<HTMLElement | null>(null);
const isSwiped = ref(false);

useSwipe(cardRef, {
  onSwipeEnd(_e, direction) {
    if (direction === 'left') isSwiped.value = true;
    else if (direction === 'right') isSwiped.value = false;
  },
});

const handlePrimaryClick = () => {
  if (isSwiped.value) {
    isSwiped.value = false;
    return;
  }
  emit('click', props.id);
};

const handleSwipeAction = () => {
  emit('action', props.id);
  isSwiped.value = false;
};
</script>

<template>
  <div class="relative w-full overflow-hidden rounded-xl bg-transparent shrink-0 group">
    <div
      :inert="!isSwiped"
      :aria-hidden="!isSwiped || undefined"
      class="absolute inset-y-0 right-0 w-16 flex items-center justify-center rounded-r-xl transition-opacity duration-300 motion-reduce:transition-none z-0"
      :class="[
        isSwiped ? 'opacity-100' : 'opacity-0 pointer-events-none',
        isUrgent ? 'bg-amber-600' : 'bg-indigo-600',
      ]"
    >
      <button
        type="button"
        :tabindex="isSwiped ? 0 : -1"
        :aria-label="quickActionLabel"
        :title="quickActionLabel"
        @click="handleSwipeAction"
        class="text-white hover:scale-110 transition-transform motion-reduce:transition-none motion-reduce:transform-none p-2 rounded-lg outline-none focus-visible:ring-2 focus-visible:ring-white/80 cursor-pointer"
      >
        <CheckSquare :size="20" aria-hidden="true" />
      </button>
    </div>

    <div
      ref="cardRef"
      class="relative z-10 w-full flex items-center rounded-xl transition-[transform,background-color] duration-300 motion-reduce:transition-none"
      :class="[
        isSwiped ? '-translate-x-16' : 'translate-x-0',
        isUrgent ? 'bg-amber-500/5 hover:bg-amber-500/10' : 'bg-transparent hover:bg-slate-700/40',
      ]"
    >
      <button
        type="button"
        @click="handlePrimaryClick"
        class="flex-1 min-w-0 flex items-center gap-3 p-2 rounded-xl border border-transparent text-left outline-none focus-visible:ring-2 focus-visible:ring-indigo-400/70 cursor-pointer"
      >
        <span class="relative shrink-0 w-9 h-9 transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105">
          <span
            class="w-full h-full rounded-full overflow-hidden border-[1.5px] flex items-center justify-center"
            :class="[
              hasValidAvatar
                ? 'bg-slate-800 border-slate-700/50'
                : `${avatarTone.surface} ${avatarTone.border}`,
              isUrgent ? 'ring-2 ring-amber-500/50' : '',
            ]"
          >
            <img
              v-if="hasValidAvatar && safeAvatarUrl"
              :src="safeAvatarUrl"
              @error="imageError = true"
              loading="lazy"
              decoding="async"
              referrerpolicy="no-referrer"
              draggable="false"
              class="w-full h-full object-cover"
              alt=""
            />
            <span v-else aria-hidden="true" class="font-bold text-[10px]">
              {{ avatarInitials }}
            </span>
          </span>

          <span
            v-if="presence && presence !== 'offline'"
            aria-hidden="true"
            class="absolute -bottom-0.5 -right-0.5 w-3.5 h-3.5 border-[2px] border-slate-900 rounded-full flex items-center justify-center z-10"
            :class="{
              'bg-emerald-400': presence === 'online',
              'bg-amber-400': presence === 'meeting',
              'bg-purple-400': presence === 'focus',
            }"
          >
            <Calendar v-if="presence === 'meeting'" :size="7" class="text-amber-950" />
            <Headphones v-if="presence === 'focus'" :size="7" class="text-purple-950" />
          </span>
        </span>

        <span class="flex-1 min-w-0 flex flex-col justify-center">
          <span class="flex justify-between items-baseline mb-0.5">
            <span class="flex items-center gap-1.5 min-w-0 pr-1">
              <span
                class="text-[13px] font-bold block truncate transition-colors"
                :class="safeUnreadCount > 0 ? 'text-white' : 'text-slate-300 group-hover:text-white'"
              >
                {{ displayName }}
              </span>
              <span
                v-if="role"
                class="px-1 py-[1px] rounded text-[8px] font-bold uppercase tracking-wider shrink-0"
                :class="{
                  'bg-blue-500/20 text-blue-400 border border-blue-500/20': role === 'Backend',
                  'bg-teal-500/20 text-teal-400 border border-teal-500/20': role === 'Frontend',
                  'bg-purple-500/20 text-purple-400 border border-purple-500/20': role === 'UI/UX',
                  'bg-rose-500/20 text-rose-400 border border-rose-500/20': role === 'Team Lead',
                }"
              >
                {{ role }}
              </span>
              <Pin
                v-if="isPinned"
                :size="10"
                class="text-indigo-400 shrink-0 fill-indigo-400/20"
                aria-hidden="true"
              />
              <AlertTriangle
                v-if="isUrgent"
                :size="10"
                class="text-amber-500 shrink-0"
                aria-hidden="true"
              />
            </span>
            <span
              class="text-[9px] shrink-0 ml-1 tabular-nums"
              :class="
                isUrgent
                  ? 'text-amber-400 font-bold'
                  : safeUnreadCount > 0
                    ? 'text-indigo-400 font-bold'
                    : 'text-slate-500'
              "
            >
              {{ formattedTime }}
            </span>
          </span>

          <span class="flex justify-between items-center gap-2">
            <span
              v-if="activityStatus"
              class="flex items-center gap-1 text-indigo-400 text-[11px] font-medium"
            >
              <span v-if="activityStatus === 'typing'" class="flex gap-0.5 italic">
                Typing<span class="motion-safe:animate-pulse">...</span>
              </span>
              <span v-else-if="activityStatus === 'coding'" class="flex items-center gap-1 italic">
                <Code :size="10" class="motion-safe:animate-pulse" aria-hidden="true" />
                Coding
              </span>
              <span v-else-if="activityStatus === 'uploading'" class="flex items-center gap-1 italic">
                <FileText :size="10" class="motion-safe:animate-bounce" aria-hidden="true" />
                Uploading
              </span>
            </span>

            <span v-else class="flex items-center gap-1 min-w-0">
              <Code
                v-if="messageType === 'code_snippet'"
                :size="11"
                class="text-indigo-400 shrink-0"
                aria-hidden="true"
              />
              <LinkIcon
                v-else-if="messageType === 'link'"
                :size="11"
                class="text-indigo-400 shrink-0"
                aria-hidden="true"
              />
              <FileText
                v-else-if="messageType === 'file'"
                :size="11"
                class="text-indigo-400 shrink-0"
                aria-hidden="true"
              />
              <span v-if="hasMention" class="text-[11px] font-bold text-amber-500 shrink-0">
                @You
              </span>
              <span
                class="text-[11px] truncate block"
                :class="[
                  safeUnreadCount > 0 ? 'text-slate-300 font-medium' : 'text-slate-500',
                  hasMention ? 'pl-0.5' : '',
                ]"
              >
                <template v-if="messageType === 'code_snippet'">Code snippet</template>
                <template v-else-if="messageType === 'link'">External link</template>
                <template v-else-if="messageType === 'file'">Document</template>
                <template v-else>{{ message }}</template>
              </span>
            </span>

            <span class="flex gap-1 items-center shrink-0">
              <span
                v-if="repliesCount > 0"
                :aria-label="`${repliesCount} replies`"
                class="flex items-center gap-1 px-1 py-[1px] rounded bg-slate-700/50 text-slate-300 text-[9px] font-bold tabular-nums border border-slate-600/50"
              >
                <GitBranch :size="8" aria-hidden="true" />
                {{ repliesCount }}
              </span>

              <span
                v-if="hasMention && safeUnreadCount > 0"
                aria-label="Unread mention"
                class="flex items-center justify-center w-4 h-4 rounded-full bg-amber-500 text-slate-900 shadow-[0_0_8px_rgba(245,158,11,0.5)]"
              >
                <AtSign :size="10" aria-hidden="true" />
              </span>
              <span
                v-else-if="safeUnreadCount > 0"
                :aria-label="`${safeUnreadCount} unread messages`"
                class="flex items-center justify-center min-w-[16px] h-4 px-1 rounded-full bg-indigo-500 text-[9px] font-bold tabular-nums text-white shadow-[0_0_8px_rgba(99,102,241,0.4)]"
              >
                {{ formattedUnread }}
              </span>
            </span>
          </span>
        </span>
      </button>

      <div
        class="hidden md:flex items-center absolute right-1 top-1/2 -translate-y-1/2 bg-slate-800/95 backdrop-blur-md px-1.5 py-1 rounded-lg shadow-xl z-20 opacity-0 translate-x-2 pointer-events-none transition-[opacity,transform] duration-200 motion-reduce:transition-none motion-reduce:transform-none group-hover:opacity-100 group-hover:translate-x-0 group-hover:pointer-events-auto group-focus-within:opacity-100 group-focus-within:translate-x-0 group-focus-within:pointer-events-auto"
      >
        <button
          type="button"
          :aria-label="quickActionLabel"
          :title="quickActionLabel"
          @click="emit('action', id)"
          class="p-1.5 rounded-md hover:bg-slate-600 text-slate-400 hover:text-white transition-colors outline-none focus-visible:ring-2 focus-visible:ring-indigo-400 cursor-pointer"
        >
          <CheckSquare :size="15" aria-hidden="true" />
        </button>
      </div>
    </div>
  </div>
</template>