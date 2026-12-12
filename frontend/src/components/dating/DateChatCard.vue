<script setup lang="ts">
import { ref, computed, watch, onUnmounted } from 'vue';
import { Camera, Mic, Check, CheckCheck, Pin, Trash2 } from 'lucide-vue-next';
import { useSwipe } from '@vueuse/core';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';

const CONFIRM_DELETE_MS = 3500;

const props = withDefaults(
  defineProps<{
    id: number;
    name: string;
    message: string;
    image?: string | null;
    unread: boolean;
    online?: boolean;
    timestamp?: string | Date;
    isTyping?: boolean;
    messageType?: 'text' | 'image' | 'audio';
    isMine?: boolean;
    status?: 'sent' | 'delivered' | 'read';
    isPinned?: boolean;
    isDeleting?: boolean;
  }>(),
  {
    image: null,
    online: false,
    timestamp: undefined,
    isTyping: false,
    messageType: 'text',
    isMine: false,
    status: undefined,
    isPinned: false,
    isDeleting: false,
  }
);

const emit = defineEmits<{
  click: [id: number];
  delete: [id: number];
}>();

const displayName = computed(() => props.name.trim() || 'Match');

const safeImageUrl = computed(() =>
  sanitizeSafeUrl(props.image, { allowBlob: true, allowRelative: true })
);

const imageError = ref(false);

watch(safeImageUrl, () => {
  imageError.value = false;
});

const hasValidImage = computed(() => Boolean(safeImageUrl.value) && !imageError.value);
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');
const avatarTone = computed(() => getAvatarTone(displayName.value));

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

const ariaLabelText = computed(() => {
  const parts = [`Chat with ${displayName.value}`, props.online ? 'Online' : 'Offline'];
  if (props.unread && !props.isMine) {
    parts.push('Unread message');
  }
  if (props.isMine) {
    parts.push(
      props.status ? `You sent the last message (${props.status})` : 'You sent the last message'
    );
  } else {
    parts.push(`Last message from ${displayName.value}`);
  }
  return `${parts.join('. ')}.`;
});

const cardRef = ref<HTMLElement | null>(null);
const isSwiped = ref(false);
const confirmDelete = ref(false);
let confirmTimer: ReturnType<typeof setTimeout> | null = null;

const clearConfirmDelete = () => {
  confirmDelete.value = false;
  if (confirmTimer !== null) {
    clearTimeout(confirmTimer);
    confirmTimer = null;
  }
};

useSwipe(cardRef, {
  onSwipeEnd(_e, direction) {
    if (direction === 'left') {
      isSwiped.value = true;
    } else if (direction === 'right') {
      isSwiped.value = false;
      clearConfirmDelete();
    }
  },
});

const handlePrimaryClick = () => {
  if (isSwiped.value) {
    isSwiped.value = false;
    clearConfirmDelete();
    return;
  }
  emit('click', props.id);
};

const handleDeleteRequest = () => {
  if (props.isDeleting) return;
  if (!confirmDelete.value) {
    confirmDelete.value = true;
    confirmTimer = setTimeout(() => {
      confirmDelete.value = false;
      confirmTimer = null;
    }, CONFIRM_DELETE_MS);
    return;
  }
  clearConfirmDelete();
  isSwiped.value = false;
  emit('delete', props.id);
};

onUnmounted(() => {
  clearConfirmDelete();
});
</script>

<template>
  <div class="relative w-full overflow-hidden rounded-xl group">
    <div
      :inert="!isSwiped"
      :aria-hidden="!isSwiped || undefined"
      class="absolute inset-y-0 right-0 w-16 bg-rose-600 flex items-center justify-center rounded-r-xl transition-opacity duration-300 motion-reduce:transition-none z-0"
      :class="isSwiped ? 'opacity-100' : 'opacity-0 pointer-events-none'"
    >
      <button
        type="button"
        :tabindex="isSwiped ? 0 : -1"
        :disabled="isDeleting"
        :aria-label="
          confirmDelete
            ? `Confirm deleting chat with ${displayName}`
            : `Delete chat with ${displayName}`
        "
        :title="confirmDelete ? 'Click again to delete' : 'Delete chat'"
        @click="handleDeleteRequest"
        class="text-white hover:scale-110 transition-transform motion-reduce:transition-none motion-reduce:transform-none p-2 rounded-lg outline-none focus-visible:ring-2 focus-visible:ring-white/80 cursor-pointer disabled:opacity-40"
      >
        <Check v-if="confirmDelete" :size="20" aria-hidden="true" />
        <Trash2 v-else :size="20" aria-hidden="true" />
      </button>
    </div>

    <div
      ref="cardRef"
      class="relative z-10 w-full flex items-center rounded-xl bg-slate-900 hover:bg-slate-800 transition-transform duration-300 motion-reduce:transition-none"
      :class="isSwiped ? '-translate-x-16' : 'translate-x-0'"
    >
      <button
        type="button"
        :aria-label="ariaLabelText"
        @click="handlePrimaryClick"
        class="flex-1 min-w-0 flex items-center gap-3 p-2.5 rounded-xl border border-transparent text-left outline-none focus-visible:ring-2 focus-visible:ring-rose-400/70 cursor-pointer"
      >
        <span
          class="shrink-0 rounded-full p-[2px] transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105 shadow-md"
          :class="
            online
              ? 'bg-gradient-to-br from-rose-500 to-rose-400/50 shadow-[0_0_10px_rgba(225,29,72,0.3)]'
              : 'bg-transparent'
          "
        >
          <span
            class="relative w-11 h-11 rounded-full overflow-hidden border-[2px] border-slate-900 flex items-center justify-center"
            :class="hasValidImage ? 'bg-slate-800' : avatarTone.surface"
          >
            <img
              v-if="hasValidImage && safeImageUrl"
              :src="safeImageUrl"
              alt=""
              loading="lazy"
              decoding="async"
              referrerpolicy="no-referrer"
              draggable="false"
              @error="imageError = true"
              class="w-full h-full object-cover"
            />
            <span v-else aria-hidden="true" class="font-bold text-sm">
              {{ avatarInitials }}
            </span>
          </span>
        </span>

        <span class="flex-1 min-w-0 flex flex-col justify-center pl-0.5">
          <span class="flex justify-between items-baseline mb-0.5">
            <span class="flex items-center gap-1.5 min-w-0 pr-2">
              <span class="text-[13px] font-semibold text-slate-100 group-hover:text-white transition-colors truncate">
                {{ displayName }}
              </span>
              <Pin
                v-if="isPinned"
                :size="10"
                class="text-rose-400 shrink-0 fill-rose-400/20"
                aria-hidden="true"
              />
            </span>

            <span class="flex items-center gap-1 shrink-0">
              <span
                class="text-[10px] tabular-nums"
                :class="unread && !isMine ? 'text-rose-400 font-bold' : 'text-slate-500'"
              >
                {{ formattedTime }}
              </span>
              <span v-if="isMine && !isTyping" class="flex items-center" aria-hidden="true">
                <Check v-if="status === 'sent'" :size="12" class="text-slate-500" />
                <CheckCheck v-else-if="status === 'delivered'" :size="12" class="text-slate-500" />
                <CheckCheck v-else-if="status === 'read'" :size="12" class="text-rose-400" />
              </span>
            </span>
          </span>

          <span class="flex items-center gap-1.5 min-h-[18px]">
            <span
              v-if="isTyping"
              class="flex items-center gap-1 text-rose-400 text-[12px] font-medium motion-safe:animate-pulse"
            >
              <span>typing</span>
              <span class="flex gap-0.5 pt-1" aria-hidden="true">
                <span class="w-1 h-1 bg-rose-400 rounded-full motion-safe:animate-bounce [animation-delay:-0.3s]" />
                <span class="w-1 h-1 bg-rose-400 rounded-full motion-safe:animate-bounce [animation-delay:-0.15s]" />
                <span class="w-1 h-1 bg-rose-400 rounded-full motion-safe:animate-bounce" />
              </span>
            </span>

            <template v-else>
              <span v-if="isMine && messageType === 'text'" class="text-[12px] text-slate-500 font-medium shrink-0">
                You:
              </span>

              <span
                v-if="messageType === 'image'"
                class="flex items-center gap-1 text-[12px] text-rose-300 font-medium truncate"
              >
                <Camera :size="13" aria-hidden="true" />
                <span>{{ isMine ? 'You sent a photo' : 'Photo' }}</span>
              </span>

              <span
                v-else-if="messageType === 'audio'"
                class="flex items-center gap-1 text-[12px] text-rose-300 font-medium truncate"
              >
                <Mic :size="13" aria-hidden="true" />
                <span>{{ isMine ? 'You sent a voice message' : 'Voice message' }}</span>
              </span>

              <span
                v-else
                class="text-[12px] truncate block pr-3"
                :class="unread && !isMine ? 'text-slate-300 font-medium' : 'text-slate-400/80'"
              >
                {{ message }}
              </span>
            </template>
          </span>
        </span>

        <span class="w-3 flex justify-end shrink-0 self-center">
          <span
            v-if="unread && !isMine"
            aria-hidden="true"
            class="w-2.5 h-2.5 rounded-full bg-rose-400 shadow-[0_0_10px_rgba(251,113,133,0.5)]"
          />
        </span>
      </button>

      <div
        class="hidden md:flex items-center absolute right-1.5 top-1/2 -translate-y-1/2 bg-slate-900/95 backdrop-blur-md pl-2.5 pr-1 py-1 rounded-l-xl shadow-[-10px_0_14px_rgba(15,23,42,0.95)] z-20 opacity-0 translate-x-2 pointer-events-none transition-[opacity,transform] duration-200 motion-reduce:transition-none motion-reduce:transform-none group-hover:opacity-100 group-hover:translate-x-0 group-hover:pointer-events-auto group-focus-within:opacity-100 group-focus-within:translate-x-0 group-focus-within:pointer-events-auto"
      >
        <button
          type="button"
          :disabled="isDeleting"
          :aria-label="
            confirmDelete
              ? `Confirm deleting chat with ${displayName}`
              : `Delete chat with ${displayName}`
          "
          :title="confirmDelete ? 'Click again to delete' : 'Delete chat'"
          @click="handleDeleteRequest"
          class="p-1.5 rounded-lg transition-colors outline-none focus-visible:ring-2 focus-visible:ring-rose-400 cursor-pointer disabled:opacity-40"
          :class="
            confirmDelete
              ? 'bg-rose-600 text-white hover:bg-rose-500'
              : 'hover:bg-rose-500/20 text-slate-400 hover:text-rose-300'
          "
        >
          <Check v-if="confirmDelete" :size="15" aria-hidden="true" />
          <Trash2 v-else :size="15" aria-hidden="true" />
        </button>
      </div>
    </div>
  </div>
</template>