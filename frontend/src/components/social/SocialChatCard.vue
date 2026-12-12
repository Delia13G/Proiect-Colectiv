<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import { Camera, Mic, File, BellOff, Bell, Pin, AtSign } from 'lucide-vue-next';
import { useSwipe } from '@vueuse/core';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';

const props = withDefaults(
  defineProps<{
    id: number;
    name: string;
    message: string;
    avatar?: string | null;
    active: boolean;
    unreadCount?: number;
    timestamp?: string | Date;
    isTyping?: boolean;
    messageType?: 'text' | 'image' | 'audio' | 'file';
    hasMention?: boolean;
    isMuted?: boolean;
    isPinned?: boolean;
  }>(),
  {
    avatar: null,
    unreadCount: 0,
    timestamp: undefined,
    isTyping: false,
    messageType: 'text',
    hasMention: false,
    isMuted: false,
    isPinned: false,
  }
);

const emit = defineEmits<{
  click: [id: number];
  mute: [id: number];
}>();

const displayName = computed(() => props.name.trim() || 'User');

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

const unreadSrLabel = computed(() =>
  safeUnreadCount.value === 1 ? '1 unread message' : `${safeUnreadCount.value} unread messages`
);

const formattedTime = computed(() => {
  if (!props.timestamp) return '';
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

const muteAriaLabel = computed(() =>
  props.isMuted
    ? `Unmute notifications for ${displayName.value}`
    : `Mute notifications for ${displayName.value}`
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

const handleSwipeMute = () => {
  emit('mute', props.id);
  isSwiped.value = false;
};
</script>

<template>
  <div class="relative w-full overflow-hidden rounded-xl bg-transparent group">
    <div
      :inert="!isSwiped"
      :aria-hidden="!isSwiped || undefined"
      class="absolute inset-y-0 right-0 w-16 bg-slate-700 flex items-center justify-center rounded-r-xl transition-opacity duration-300 motion-reduce:transition-none z-0"
      :class="isSwiped ? 'opacity-100' : 'opacity-0 pointer-events-none'"
    >
      <button
        type="button"
        :tabindex="isSwiped ? 0 : -1"
        :aria-label="muteAriaLabel"
        :aria-pressed="isMuted"
        :title="isMuted ? 'Unmute notifications' : 'Mute notifications'"
        @click="handleSwipeMute"
        class="text-white hover:scale-110 transition-transform motion-reduce:transition-none motion-reduce:transform-none p-2 rounded-lg outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 cursor-pointer"
      >
        <BellOff v-if="!isMuted" :size="20" aria-hidden="true" />
        <Bell v-else :size="20" aria-hidden="true" />
      </button>
    </div>

    <div
      ref="cardRef"
      class="relative z-10 w-full flex items-center rounded-xl bg-slate-900 hover:bg-slate-800 transition-transform duration-300 motion-reduce:transition-none"
      :class="isSwiped ? '-translate-x-16' : 'translate-x-0'"
    >
      <button
        type="button"
        @click="handlePrimaryClick"
        class="flex-1 min-w-0 flex items-center gap-3 p-2.5 rounded-xl border border-transparent text-left outline-none focus-visible:ring-2 focus-visible:ring-emerald-400/70 cursor-pointer"
      >
        <span
          class="relative shrink-0 w-11 h-11 rounded-full overflow-hidden transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105 border-[1.5px] shadow-md flex items-center justify-center"
          :class="
            hasValidAvatar
              ? 'bg-slate-800 border-slate-700/50'
              : `${avatarTone.surface} ${avatarTone.border}`
          "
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
            :class="isMuted ? 'opacity-60 grayscale-[30%]' : ''"
            alt=""
          />
          <span v-else aria-hidden="true" class="font-bold text-sm">
            {{ avatarInitials }}
          </span>
          <span
            v-if="active"
            aria-hidden="true"
            class="absolute bottom-0 right-0 w-3 h-3 bg-emerald-400 border-[2px] border-slate-900 rounded-full shadow-[0_0_8px_rgba(52,211,153,0.6)]"
          />
        </span>

        <span class="flex-1 min-w-0 flex flex-col justify-center">
          <span class="flex justify-between items-baseline mb-0.5">
            <span class="flex items-center gap-1.5 min-w-0 pr-2">
              <span
                class="text-[13px] font-semibold block truncate transition-colors motion-reduce:transition-none"
                :class="[
                  active
                    ? 'text-emerald-400 group-hover:text-emerald-300'
                    : 'text-slate-200 group-hover:text-white',
                  isMuted ? 'opacity-60' : '',
                ]"
              >
                {{ displayName }}
              </span>
              <BellOff
                v-if="isMuted"
                :size="11"
                class="text-slate-500 shrink-0"
                aria-hidden="true"
              />
              <Pin
                v-if="isPinned"
                :size="10"
                class="text-emerald-400 shrink-0 fill-emerald-400/20"
                aria-hidden="true"
              />
            </span>
            <span
              class="text-[10px] shrink-0 ml-2 tabular-nums"
              :class="safeUnreadCount > 0 && !isMuted ? 'text-emerald-400 font-bold' : 'text-slate-500'"
            >
              {{ formattedTime }}
            </span>
          </span>

          <span class="flex justify-between items-center gap-2 min-h-[18px]">
            <span
              v-if="isTyping"
              class="flex items-center gap-1 text-emerald-400 text-[12px] font-medium motion-safe:animate-pulse"
            >
              <span>typing</span>
              <span class="flex gap-0.5 pt-1" aria-hidden="true">
                <span class="w-1 h-1 bg-emerald-400 rounded-full motion-safe:animate-bounce [animation-delay:-0.3s]" />
                <span class="w-1 h-1 bg-emerald-400 rounded-full motion-safe:animate-bounce [animation-delay:-0.15s]" />
                <span class="w-1 h-1 bg-emerald-400 rounded-full motion-safe:animate-bounce" />
              </span>
            </span>

            <span
              v-else
              class="flex items-center gap-1 min-w-0"
              :class="isMuted ? 'opacity-60' : ''"
            >
              <Camera
                v-if="messageType === 'image'"
                :size="13"
                class="text-emerald-400 shrink-0"
                aria-hidden="true"
              />
              <Mic
                v-else-if="messageType === 'audio'"
                :size="13"
                class="text-emerald-400 shrink-0"
                aria-hidden="true"
              />
              <File
                v-else-if="messageType === 'file'"
                :size="13"
                class="text-emerald-400 shrink-0"
                aria-hidden="true"
              />
              <span v-if="hasMention" class="text-[12px] font-bold text-rose-400 shrink-0">
                @You
              </span>
              <span
                class="text-[12px] truncate block"
                :class="[
                  safeUnreadCount > 0 && !isMuted
                    ? 'text-slate-300 font-medium'
                    : 'text-slate-400/90',
                  hasMention ? 'pl-0.5' : '',
                ]"
              >
                <template v-if="messageType === 'image'">Photo</template>
                <template v-else-if="messageType === 'audio'">Voice message</template>
                <template v-else-if="messageType === 'file'">File</template>
                <template v-else>{{ message }}</template>
              </span>
            </span>

            <span class="flex gap-1 shrink-0">
              <span
                v-if="hasMention && safeUnreadCount > 0"
                class="flex items-center justify-center w-[18px] h-[18px] rounded-full bg-rose-500 text-white shadow-[0_0_8px_rgba(244,63,94,0.5)]"
              >
                <AtSign :size="12" aria-hidden="true" />
                <span class="sr-only">Unread mention</span>
              </span>
              <span
                v-else-if="safeUnreadCount > 0"
                class="flex items-center justify-center min-w-[18px] h-[18px] px-1 rounded-full text-[10px] font-bold tabular-nums shadow-[0_0_8px_rgba(16,185,129,0.4)]"
                :class="
                  isMuted
                    ? 'bg-slate-600 text-slate-300 shadow-none'
                    : 'bg-emerald-500 text-slate-950'
                "
              >
                <span aria-hidden="true">{{ formattedUnread }}</span>
                <span class="sr-only">{{ unreadSrLabel }}</span>
              </span>
            </span>
          </span>
        </span>
      </button>

      <div
        class="hidden md:flex items-center absolute right-1.5 top-1/2 -translate-y-1/2 bg-slate-900/95 backdrop-blur-md pl-2.5 pr-1 py-1 rounded-l-xl shadow-[-10px_0_14px_rgba(15,23,42,0.95)] z-20 opacity-0 translate-x-2 pointer-events-none transition-[opacity,transform] duration-200 motion-reduce:transition-none motion-reduce:transform-none group-hover:opacity-100 group-hover:translate-x-0 group-hover:pointer-events-auto group-focus-within:opacity-100 group-focus-within:translate-x-0 group-focus-within:pointer-events-auto"
      >
        <button
          type="button"
          :aria-label="muteAriaLabel"
          :aria-pressed="isMuted"
          :title="isMuted ? 'Unmute' : 'Mute'"
          @click="emit('mute', id)"
          class="p-1.5 rounded-lg hover:bg-slate-700 text-slate-400 hover:text-white transition-colors outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 cursor-pointer"
        >
          <BellOff v-if="!isMuted" :size="15" aria-hidden="true" />
          <Bell v-else :size="15" aria-hidden="true" />
        </button>
      </div>
    </div>
  </div>
</template>