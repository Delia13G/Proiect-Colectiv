<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue';
import { ShieldCheck, Settings } from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { getLensTheme } from '../../utils/lensTheme';
import { getPresenceDotClass } from '../../utils/presence';
import { sanitizeSafeUrl } from '../../utils/url';
import type {
  ChatConnectionStatus,
  ChatLens,
  ChatPresenceStatus,
} from '../../types/chat';

export type MiniProfileStatus = ChatPresenceStatus | 'idle';

export interface UserMiniProfileLabels {
  userFallback: string;
  verifiedTitle: string;
  settingsLabel: string;
  loadingLabel: string;
  viewProfileAriaLabel: (name: string, status: string, verified: boolean) => string;
  statusOnline: string;
  statusAway: string;
  statusBusy: string;
  statusDnd: string;
  statusOffline: string;
}

const DEFAULT_LABELS: UserMiniProfileLabels = {
  userFallback: 'User',
  verifiedTitle: 'Verified Student',
  settingsLabel: 'Profile settings',
  loadingLabel: 'Loading profile',
  viewProfileAriaLabel: (name, status, verified) =>
    verified
      ? `View profile: ${name}, verified (${status})`
      : `View profile: ${name} (${status})`,
  statusOnline: 'Online',
  statusAway: 'Away',
  statusBusy: 'Busy',
  statusDnd: 'Do not disturb',
  statusOffline: 'Offline',
};

export interface UserMiniProfileProps {
  activeLens: ChatLens;
  name?: string;
  avatarUrl?: string | null;
  subtitle?: string;
  verified?: boolean;
  userStatus?: MiniProfileStatus;
  connectionStatus?: ChatConnectionStatus;
  collapsed?: boolean;
  isLoading?: boolean;
  labels?: Partial<UserMiniProfileLabels>;
}

const props = withDefaults(defineProps<UserMiniProfileProps>(), {
  name: '',
  avatarUrl: null,
  subtitle: undefined,
  verified: undefined,
  userStatus: 'online',
  connectionStatus: 'connected',
  collapsed: false,
  isLoading: false,
  labels: () => ({}),
});

const emit = defineEmits<{
  'open-settings': [];
  'open-profile': [];
}>();

const t = computed<UserMiniProfileLabels>(() => ({
  ...DEFAULT_LABELS,
  ...props.labels,
}));

const lensConfig = computed(() => getLensTheme(props.activeLens));
const theme = computed(() => lensConfig.value.miniProfile);

const displayName = computed(() => props.name.trim() || t.value.userFallback);
const displaySubtitle = computed(() => props.subtitle?.trim() || theme.value.text);

const isVerified = computed(() =>
  props.verified !== undefined ? props.verified : props.activeLens === 'PRO'
);

const safeAvatarUrl = computed(() =>
  sanitizeSafeUrl(props.avatarUrl, { allowBlob: true, allowRelative: true })
);

const avatarImgRef = ref<HTMLImageElement | null>(null);
const avatarFailed = ref(false);
let isUnmounted = false;

const syncCachedAvatarError = async () => {
  const expectedUrl = safeAvatarUrl.value;
  if (!expectedUrl || avatarFailed.value) return;

  await nextTick();
  if (isUnmounted || safeAvatarUrl.value !== expectedUrl) return;

  const img = avatarImgRef.value;
  if (img && img.complete && img.naturalWidth === 0) {
    avatarFailed.value = true;
  }
};

watch(safeAvatarUrl, () => {
  avatarFailed.value = false;
  syncCachedAvatarError();
});

watch(
  () => props.collapsed,
  () => {
    syncCachedAvatarError();
  }
);

watch(
  () => props.connectionStatus,
  (nextStatus, prevStatus) => {
    if (nextStatus === 'connected' && prevStatus && prevStatus !== 'connected') {
      avatarFailed.value = false;
      syncCachedAvatarError();
    }
  }
);

const hasValidAvatar = computed(() => Boolean(safeAvatarUrl.value) && !avatarFailed.value);
const avatarTone = computed(() => getAvatarTone(displayName.value));
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');

const normalizedStatus = computed<ChatPresenceStatus>(() => {
  if (props.connectionStatus !== 'connected') return 'offline';
  return props.userStatus === 'idle' ? 'away' : props.userStatus;
});

const statusMeta = computed<{ dotClass: string; label: string }>(() => {
  const status = normalizedStatus.value;
  const dotClass = getPresenceDotClass(status, props.connectionStatus === 'connected');
  switch (status) {
    case 'away':
      return { dotClass, label: t.value.statusAway };
    case 'busy':
      return { dotClass, label: t.value.statusBusy };
    case 'dnd':
      return { dotClass, label: t.value.statusDnd };
    case 'offline':
      return { dotClass, label: t.value.statusOffline };
    default:
      return { dotClass, label: t.value.statusOnline };
  }
});

const profileAriaLabel = computed(() =>
  t.value.viewProfileAriaLabel(displayName.value, statusMeta.value.label, isVerified.value)
);

onMounted(syncCachedAvatarError);

onUnmounted(() => {
  isUnmounted = true;
});
</script>

<template>
  <div
    v-if="isLoading"
    aria-busy="true"
    :aria-label="t.loadingLabel"
    class="rounded-2xl border border-white/10 bg-slate-800/40 shrink-0"
    :class="collapsed ? 'p-1.5' : 'flex items-center gap-3 p-3'"
  >
    <div
      class="rounded-xl bg-slate-700/60 motion-safe:animate-pulse shrink-0"
      :class="collapsed ? 'w-10 h-10' : 'w-11 h-11'"
    />
    <div v-if="!collapsed" class="flex-1 min-w-0 space-y-2">
      <div class="h-3.5 w-24 rounded bg-slate-700/60 motion-safe:animate-pulse" />
      <div class="h-2.5 w-32 rounded bg-slate-700/40 motion-safe:animate-pulse" />
    </div>
  </div>

  <button
    v-else-if="collapsed"
    type="button"
    @click="emit('open-profile')"
    :title="`${displayName} · ${displaySubtitle} (${statusMeta.label})`"
    :aria-label="profileAriaLabel"
    class="relative p-1.5 rounded-2xl border transition-[color,background-color,border-color,transform] duration-200 cursor-pointer group active:scale-95 motion-reduce:transition-none motion-reduce:transform-none outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 shrink-0"
    :class="theme.wrapper"
  >
    <div
      class="w-10 h-10 rounded-xl overflow-hidden border shadow-sm flex items-center justify-center text-xs font-bold transition-transform duration-200 group-hover:scale-105 motion-reduce:transition-none motion-reduce:transform-none"
      :class="
        hasValidAvatar
          ? 'bg-slate-800 border-white/20'
          : `${avatarTone.surface} ${avatarTone.border}`
      "
    >
      <img
        v-if="hasValidAvatar && safeAvatarUrl"
        ref="avatarImgRef"
        :key="safeAvatarUrl"
        :src="safeAvatarUrl"
        width="40"
        height="40"
        loading="eager"
        referrerpolicy="no-referrer"
        decoding="async"
        draggable="false"
        alt=""
        @error="avatarFailed = true"
        class="w-full h-full object-cover"
      />
      <span v-else aria-hidden="true">{{ avatarInitials }}</span>
    </div>

    <span
      class="absolute bottom-0.5 right-0.5 w-3 h-3 border-2 border-slate-950 rounded-full transition-colors duration-200 motion-reduce:transition-none"
      :class="statusMeta.dotClass"
      aria-hidden="true"
    />
  </button>

  <div
    v-else
    class="flex items-center gap-1.5 p-2 rounded-2xl border transition-colors duration-200 motion-reduce:transition-none shrink-0"
    :class="theme.wrapper"
  >
    <button
      type="button"
      :aria-label="profileAriaLabel"
      @click="emit('open-profile')"
      class="flex items-center gap-3 p-1 flex-1 min-w-0 text-left rounded-xl cursor-pointer group active:scale-[0.98] motion-reduce:transition-none motion-reduce:transform-none outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900"
      :class="lensConfig.focusVisibleRing"
    >
      <div class="relative shrink-0">
        <div
          class="w-11 h-11 rounded-xl overflow-hidden border shadow-sm flex items-center justify-center text-xs font-bold transition-transform duration-200 group-hover:scale-105 motion-reduce:transition-none motion-reduce:transform-none"
          :class="
            hasValidAvatar
              ? 'bg-slate-800 border-white/20'
              : `${avatarTone.surface} ${avatarTone.border}`
          "
        >
          <img
            v-if="hasValidAvatar && safeAvatarUrl"
            ref="avatarImgRef"
            :key="safeAvatarUrl"
            :src="safeAvatarUrl"
            width="44"
            height="44"
            loading="eager"
            referrerpolicy="no-referrer"
            decoding="async"
            draggable="false"
            alt=""
            @error="avatarFailed = true"
            class="w-full h-full object-cover"
          />
          <span v-else aria-hidden="true">{{ avatarInitials }}</span>
        </div>

        <span
          class="absolute -bottom-1 -right-1 w-3.5 h-3.5 border-2 border-slate-950 rounded-full transition-colors duration-200 motion-reduce:transition-none"
          :class="statusMeta.dotClass"
          :title="statusMeta.label"
          aria-hidden="true"
        />
      </div>

      <div class="flex flex-col min-w-0 flex-1">
        <div class="flex items-center gap-1.5">
          <span class="text-sm font-bold text-white truncate">{{ displayName }}</span>
          <span
            v-if="isVerified"
            class="inline-flex shrink-0"
            :title="t.verifiedTitle"
            aria-hidden="true"
          >
            <ShieldCheck :size="14" :class="lensConfig.text" />
          </span>
        </div>

        <span
          class="text-xs font-medium truncate transition-colors duration-200 motion-reduce:transition-none"
          :class="theme.subtitle"
        >
          {{ displaySubtitle }}
        </span>
      </div>
    </button>

    <button
      type="button"
      :aria-label="t.settingsLabel"
      :title="t.settingsLabel"
      @click="emit('open-settings')"
      class="min-w-[44px] min-h-[44px] md:min-w-[36px] md:min-h-[36px] flex items-center justify-center rounded-xl transition-colors motion-reduce:transition-none shrink-0 outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-900 cursor-pointer"
      :class="theme.settings"
    >
      <Settings :size="18" aria-hidden="true" />
    </button>
  </div>
</template>