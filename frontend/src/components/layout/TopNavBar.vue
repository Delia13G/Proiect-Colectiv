<!-- frontend/src/components/layout/TopNavBar.vue -->
<script setup lang="ts">
import {
  ref,
  computed,
  onMounted,
  onUnmounted,
  nextTick,
  watch,
  type Component,
} from 'vue';
import { useRouter, useRoute } from 'vue-router';
import {
  Flame,
  Users,
  Briefcase,
  User,
  Settings,
  LogOut,
} from 'lucide-vue-next';
import { useChatStore } from '../../stores/useChatStore';
import { getLensTheme, normalizeLens } from '../../utils/lensTheme';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';
import type { ChatLens } from '../../types/chat';

export interface TopNavBarProps {
  /** Override opțional peste datele din store (pregătit pentru AuthStore) */
  userName?: string;
  userEmail?: string;
  userAvatarUrl?: string | null;
  /** Notificări suplimentare non-chat per lentilă (se adună cu mesajele necitite) */
  extraNotifications?: Partial<Record<ChatLens, number>>;
}

const props = withDefaults(defineProps<TopNavBarProps>(), {
  userName: undefined,
  userEmail: undefined,
  userAvatarUrl: undefined,
  extraNotifications: () => ({}),
});

const emit = defineEmits<{
  'open-profile': [];
  'open-settings': [];
  logout: [];
}>();

const router = useRouter();
const route = useRoute();
const chatStore = useChatStore();

const dropdownMenuId = 'top-nav-profile-menu';
let isUnmounted = false;

// ==========================================
// 1. LENTILA ACTIVĂ (Strict tipizată din route.meta.lens cu fallback pe path)
// ==========================================
const activeLens = computed<ChatLens>(() => {
  if (route.meta.lens) return normalizeLens(route.meta.lens);
  if (route.path.startsWith('/social')) return 'SOCIAL';
  if (route.path.startsWith('/dating')) return 'DATE';
  return 'PRO';
});

const isActiveMobileChat = computed(() => {
  if (route.meta.compactSidebar !== true) return false;
  const rawId = Array.isArray(route.params.id) ? route.params.id[0] : route.params.id;
  return typeof rawId === 'string' && rawId.trim().length > 0;
});

// ==========================================
// 2. CONFIGURARE LENTILE (Record non-nullable, clase statice Tailwind)
// ==========================================
interface LensNavConfig {
  id: ChatLens;
  label: string;
  routeName: 'dating' | 'Social' | 'pro-home';
  activeTextColor: string;
  pillClass: string;
  logoColor: string;
  badgeClass: string;
  icon: Component;
}

const LENS_ORDER: readonly ChatLens[] = ['DATE', 'SOCIAL', 'PRO'] as const;

const LENS_CONFIG: Record<ChatLens, LensNavConfig> = {
  DATE: {
    id: 'DATE',
    label: 'DATE',
    routeName: 'dating',
    activeTextColor: 'text-rose-400',
    pillClass:
      'bg-rose-500/10 border border-rose-500/40 shadow-[0_0_20px_rgba(244,63,94,0.3)]',
    logoColor: 'to-rose-500',
    badgeClass: 'bg-rose-500/20 text-rose-400 border-rose-500/30',
    icon: Flame,
  },
  SOCIAL: {
    id: 'SOCIAL',
    label: 'SOCIAL',
    routeName: 'Social',
    activeTextColor: 'text-emerald-400',
    pillClass:
      'bg-emerald-500/10 border border-emerald-400/40 shadow-[0_0_20px_rgba(16,185,129,0.3)]',
    logoColor: 'to-emerald-500',
    badgeClass: 'bg-emerald-500/20 text-emerald-400 border-emerald-500/30',
    icon: Users,
  },
  PRO: {
    id: 'PRO',
    label: 'PRO',
    routeName: 'pro-home',
    activeTextColor: 'text-indigo-400',
    pillClass:
      'bg-indigo-500/10 border border-indigo-400/40 shadow-[0_0_20px_rgba(99,102,241,0.3)]',
    logoColor: 'to-indigo-500',
    badgeClass: 'bg-indigo-500/20 text-indigo-400 border-indigo-500/30',
    icon: Briefcase,
  },
};

const activeConfig = computed<LensNavConfig>(() => LENS_CONFIG[activeLens.value]);
const activeTheme = computed(() => getLensTheme(activeLens.value));

const getLensBadgeCount = (lens: ChatLens): number => {
  const unread = chatStore.getTotalUnreadMessages(lens);
  const extra = props.extraNotifications[lens] ?? 0;
  const total = (Number.isFinite(unread) ? unread : 0) + (Number.isFinite(extra) ? extra : 0);
  return Math.max(0, Math.floor(total));
};

const formatBadgeCount = (count: number): string => (count > 99 ? '99+' : String(count));

const lenses = computed(() =>
  LENS_ORDER.map((id) => {
    const cfg = LENS_CONFIG[id];
    const notifications = getLensBadgeCount(id);
    const hasCall = chatStore.activeCall?.lens === id;
    return {
      ...cfg,
      notifications,
      formattedNotifications: formatBadgeCount(notifications),
      hasCall,
    };
  })
);

const getLensAriaLabel = (lens: {
  label: string;
  notifications: number;
  hasCall: boolean;
}): string => {
  const parts = [`${lens.label} workspace`];
  if (lens.notifications > 0) parts.push(`${lens.notifications} unread`);
  if (lens.hasCall) parts.push('call in progress');
  return parts.join(' · ');
};

// ==========================================
// 3. NAVIGARE LENTILE (Instant, prin named routes)
// ==========================================
const switchLens = (lensId: ChatLens) => {
  const targetRoute = LENS_CONFIG[lensId].routeName;
  if (activeLens.value === lensId && route.name === targetRoute) return;
  router.push({ name: targetRoute });
};

const handleLogoClick = () => {
  const targetRoute = activeConfig.value.routeName;
  if (route.name === targetRoute) return;
  router.push({ name: targetRoute });
};

// ==========================================
// 4. DATE PROFIL & FALLBACK AVATAR
// ==========================================
const displayName = computed(
  () => props.userName?.trim() || chatStore.currentUserName.trim() || 'User'
);

const displaySecondaryText = computed(() => {
  if (props.userEmail?.trim()) return props.userEmail.trim();
  const handle = chatStore.currentUsername.trim().replace(/^@/, '');
  return handle ? `@${handle}` : '';
});

const safeAvatarUrl = computed(() => {
  const raw =
    props.userAvatarUrl !== undefined
      ? props.userAvatarUrl
      : chatStore.currentUserAvatarUrl;
  return sanitizeSafeUrl(raw, { allowBlob: true, allowRelative: true });
});

const avatarImgRef = ref<HTMLImageElement | null>(null);
const avatarFailed = ref(false);

const syncCachedAvatarError = async () => {
  if (!safeAvatarUrl.value || avatarFailed.value) return;
  await nextTick();
  if (isUnmounted) return;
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
  () => chatStore.connectionStatus,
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

// ==========================================
// 5. DROPDOWN PROFIL (Listeneri dinamici, Keyboard A11y & Focus Restore)
// ==========================================
const isDropdownOpen = ref(false);
const profileContainerRef = ref<HTMLElement | null>(null);
const profileTriggerRef = ref<HTMLButtonElement | null>(null);
const dropdownMenuRef = ref<HTMLElement | null>(null);

const detachDropdownListeners = () => {
  if (typeof document === 'undefined') return;
  document.removeEventListener('pointerdown', handleOutsidePointerDown);
  document.removeEventListener('keydown', handleDropdownKeyDown);
};

const closeDropdown = (restoreFocus = false) => {
  if (!isDropdownOpen.value) return;
  isDropdownOpen.value = false;
  if (restoreFocus) {
    nextTick(() => {
      if (!isUnmounted) profileTriggerRef.value?.focus();
    });
  }
};

const toggleDropdown = () => {
  if (isDropdownOpen.value) {
    closeDropdown(false);
    return;
  }
  isDropdownOpen.value = true;
};

const handleOutsidePointerDown = (event: PointerEvent) => {
  const target = event.target as Node | null;
  if (target && profileContainerRef.value?.contains(target)) return;
  closeDropdown(false);
};

const handleDropdownKeyDown = (event: KeyboardEvent) => {
  if (event.defaultPrevented || !isDropdownOpen.value) return;

  if (event.key === 'Escape') {
    event.preventDefault();
    event.stopPropagation();
    closeDropdown(true);
    return;
  }

  if (event.key === 'Tab') {
    closeDropdown(false);
    return;
  }

  const items = Array.from(
    dropdownMenuRef.value?.querySelectorAll<HTMLButtonElement>('[role="menuitem"]') ?? []
  );
  if (items.length === 0) return;

  const idx = items.indexOf(document.activeElement as HTMLButtonElement);
  if (event.key === 'ArrowDown') {
    event.preventDefault();
    items[(idx + 1) % items.length]?.focus();
  } else if (event.key === 'ArrowUp') {
    event.preventDefault();
    items[(idx - 1 + items.length) % items.length]?.focus();
  } else if (event.key === 'Home') {
    event.preventDefault();
    items[0]?.focus();
  } else if (event.key === 'End') {
    event.preventDefault();
    items[items.length - 1]?.focus();
  }
};

watch(isDropdownOpen, (open) => {
  if (open) {
    if (typeof document !== 'undefined') {
      document.addEventListener('pointerdown', handleOutsidePointerDown);
      document.addEventListener('keydown', handleDropdownKeyDown);
    }
    nextTick(() => {
      if (!isUnmounted && isDropdownOpen.value) {
        dropdownMenuRef.value?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus();
      }
    });
  } else {
    detachDropdownListeners();
  }
});

const triggerMenuAction = (action: 'open-profile' | 'open-settings' | 'logout') => {
  closeDropdown(false);
  if (action === 'open-profile') emit('open-profile');
  else if (action === 'open-settings') emit('open-settings');
  else emit('logout');
};

// ==========================================
// 6. SLIDING PILL GPU-ACCELERATED (Fără fly-in din 0,0 la mobil -> desktop)
// ==========================================
const desktopNavRef = ref<HTMLElement | null>(null);
const desktopBtnRefs = new Map<ChatLens, HTMLButtonElement>();
const isPillTransitionEnabled = ref(false);
const pillMetrics = ref({ x: 0, y: 0, width: 0, height: 0, visible: false });

let pillEnableRafId: number | null = null;
let navResizeObserver: ResizeObserver | null = null;

const setDesktopBtnRef = (lensId: ChatLens, el: unknown) => {
  if (el instanceof HTMLButtonElement) desktopBtnRefs.set(lensId, el);
  else desktopBtnRefs.delete(lensId);
};

const pillStyle = computed(() => ({
  transform: `translate3d(${pillMetrics.value.x}px, ${pillMetrics.value.y}px, 0)`,
  width: `${pillMetrics.value.width}px`,
  height: `${pillMetrics.value.height}px`,
  opacity: pillMetrics.value.visible ? 1 : 0,
}));

const updatePillPosition = async () => {
  await nextTick();
  if (isUnmounted) return;

  const btn = desktopBtnRefs.get(activeLens.value);
  if (!btn || btn.offsetWidth === 0 || btn.offsetHeight === 0) {
    isPillTransitionEnabled.value = false;
    pillMetrics.value = { ...pillMetrics.value, visible: false };
    return;
  }

  const wasVisible = pillMetrics.value.visible;
  if (!wasVisible) {
    isPillTransitionEnabled.value = false;
  }

  pillMetrics.value = {
    x: btn.offsetLeft,
    y: btn.offsetTop,
    width: btn.offsetWidth,
    height: btn.offsetHeight,
    visible: true,
  };

  if (!wasVisible && typeof window !== 'undefined') {
    if (pillEnableRafId !== null) window.cancelAnimationFrame(pillEnableRafId);
    pillEnableRafId = window.requestAnimationFrame(() => {
      pillEnableRafId = null;
      if (!isUnmounted && pillMetrics.value.visible) {
        isPillTransitionEnabled.value = true;
      }
    });
  }
};

watch(activeLens, updatePillPosition);

// ==========================================
// 7. SMART SCROLL MOBIL (rAF-throttled + prag anti-jitter)
// ==========================================
const showMobileNav = ref(true);
let lastScrollY = 0;
let scrollRafId: number | null = null;
const SCROLL_DELTA_THRESHOLD = 10;

const handleScroll = () => {
  if (scrollRafId !== null || typeof window === 'undefined') return;
  scrollRafId = window.requestAnimationFrame(() => {
    scrollRafId = null;
    if (isUnmounted) return;
    const currentY = Math.max(0, window.scrollY || document.documentElement.scrollTop || 0);
    if (currentY < 60) {
      showMobileNav.value = true;
    } else if (currentY - lastScrollY > SCROLL_DELTA_THRESHOLD) {
      showMobileNav.value = false;
    } else if (lastScrollY - currentY > SCROLL_DELTA_THRESHOLD) {
      showMobileNav.value = true;
    }
    lastScrollY = currentY;
  });
};

// Închide dropdown-ul și resetează bara mobilă la schimbarea rutei
watch(
  () => route.fullPath,
  () => {
    closeDropdown(false);
    showMobileNav.value = true;
  }
);

// ==========================================
// LIFECYCLE HOOKS & CLEANUP COMPLET
// ==========================================
onMounted(() => {
  window.addEventListener('scroll', handleScroll, { passive: true });

  if (typeof ResizeObserver !== 'undefined' && desktopNavRef.value) {
    navResizeObserver = new ResizeObserver(updatePillPosition);
    navResizeObserver.observe(desktopNavRef.value);
  } else {
    window.addEventListener('resize', updatePillPosition);
  }

  syncCachedAvatarError();
  updatePillPosition();

  if (typeof document !== 'undefined' && 'fonts' in document) {
    document.fonts.ready.then(() => {
      if (!isUnmounted) updatePillPosition();
    });
  }
});

onUnmounted(() => {
  isUnmounted = true;
  detachDropdownListeners();
  window.removeEventListener('scroll', handleScroll);
  window.removeEventListener('resize', updatePillPosition);

  if (navResizeObserver) {
    navResizeObserver.disconnect();
    navResizeObserver = null;
  }
  if (pillEnableRafId !== null) {
    window.cancelAnimationFrame(pillEnableRafId);
    pillEnableRafId = null;
  }
  if (scrollRafId !== null) {
    window.cancelAnimationFrame(scrollRafId);
    scrollRafId = null;
  }
});
</script>

<template>
  <!-- HEADER UNIC ROOT (Nav-ul mobil e teleportat direct în body pentru fixed/overflow safety) -->
  <header
    class="sticky top-0 h-16 md:h-20 px-4 md:px-8 border-b border-white/5 bg-slate-900/50 backdrop-blur-xl flex items-center justify-between select-none z-50 shrink-0"
  >
    <!-- Logo Area -->
    <button
      type="button"
      @click="handleLogoClick"
      aria-label="Cliq home"
      class="flex items-center gap-2 rounded-lg cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950"
      :class="activeTheme.focusVisibleRing"
    >
      <span
        :class="[
          'text-2xl md:text-3xl font-extrabold tracking-tight bg-gradient-to-r from-white via-slate-200 bg-clip-text text-transparent',
          activeConfig.logoColor,
        ]"
      >
        Cliq
      </span>
      <span
        :class="[
          'text-[9px] md:text-[10px] font-semibold uppercase tracking-wider px-1.5 py-0.5 rounded border transition-colors duration-300 mt-1',
          activeConfig.badgeClass,
        ]"
      >
        {{ activeLens }}
      </span>
    </button>

    <!-- DESKTOP LENS NAV -->
    <nav
      ref="desktopNavRef"
      aria-label="Workspace lenses"
      class="hidden md:flex relative items-center bg-slate-950/60 p-1.5 rounded-full ring-1 ring-white/10 shadow-2xl gap-2"
    >
      <!-- Sliding background pill (GPU translate3d, fără layout reflow) -->
      <div
        aria-hidden="true"
        class="pointer-events-none absolute top-0 left-0 rounded-full ease-[cubic-bezier(0.25,1,0.5,1)] backdrop-blur-md motion-reduce:transition-none"
        :style="pillStyle"
        :class="[
          activeConfig.pillClass,
          isPillTransitionEnabled
            ? 'transition-[transform,width,height,background-color,border-color,opacity] duration-300'
            : 'transition-none',
        ]"
      />

      <button
        v-for="lens in lenses"
        :key="lens.id"
        :ref="(el) => setDesktopBtnRef(lens.id, el)"
        type="button"
        @click="switchLens(lens.id)"
        :aria-label="getLensAriaLabel(lens)"
        :aria-current="activeLens === lens.id ? 'page' : undefined"
        class="relative z-10 px-6 py-2 rounded-full text-sm font-bold transition-colors duration-200 outline-none focus-visible:ring-2 focus-visible:ring-slate-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 cursor-pointer"
        :class="
          activeLens === lens.id
            ? lens.activeTextColor
            : 'text-slate-400 hover:text-white'
        "
      >
        <span>{{ lens.label }}</span>

        <span
          v-if="lens.notifications > 0"
          aria-hidden="true"
          class="absolute -top-0.5 right-1 min-w-[18px] h-[18px] px-1 flex items-center justify-center rounded-full bg-rose-500 border-2 border-slate-950 text-[9px] font-bold leading-none tabular-nums text-white"
        >
          {{ lens.formattedNotifications }}
        </span>

        <span
          v-if="lens.hasCall"
          aria-hidden="true"
          class="absolute bottom-1 right-2 w-2 h-2 rounded-full bg-emerald-400 motion-safe:animate-pulse"
        />
      </button>
    </nav>

    <!-- User Profile Area -->
    <div ref="profileContainerRef" class="flex items-center gap-3 relative">
      <button
        ref="profileTriggerRef"
        type="button"
        @click="toggleDropdown"
        aria-label="Account menu"
        aria-haspopup="menu"
        :aria-expanded="isDropdownOpen"
        :aria-controls="dropdownMenuId"
        class="w-10 h-10 rounded-full border-2 border-slate-700 hover:border-slate-400 transition-colors overflow-hidden outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 shadow-lg cursor-pointer flex items-center justify-center text-xs font-bold"
        :class="[
          activeTheme.focusVisibleRing,
          hasValidAvatar
            ? 'bg-slate-800'
            : `${avatarTone.surface} ${avatarTone.border}`,
        ]"
      >
        <img
          v-if="hasValidAvatar"
          ref="avatarImgRef"
          :key="safeAvatarUrl!"
          :src="safeAvatarUrl!"
          width="40"
          height="40"
          loading="eager"
          decoding="async"
          referrerpolicy="no-referrer"
          draggable="false"
          alt=""
          @error="avatarFailed = true"
          class="w-full h-full object-cover"
        />
        <span v-else aria-hidden="true">{{ avatarInitials }}</span>
      </button>

      <!-- Dropdown Menu -->
      <transition
        enter-active-class="transition ease-out duration-150 motion-reduce:transition-none"
        enter-from-class="opacity-0 translate-y-1.5 scale-95"
        enter-to-class="opacity-100 translate-y-0 scale-100"
        leave-active-class="transition ease-in duration-100 motion-reduce:transition-none"
        leave-from-class="opacity-100 translate-y-0 scale-100"
        leave-to-class="opacity-0 translate-y-1.5 scale-95"
      >
        <div
          v-if="isDropdownOpen"
          :id="dropdownMenuId"
          ref="dropdownMenuRef"
          role="menu"
          aria-label="Account options"
          class="absolute right-0 top-12 md:top-14 w-52 bg-slate-900/95 backdrop-blur-md border border-slate-800 rounded-xl shadow-2xl overflow-hidden py-1 z-50"
        >
          <div class="px-4 py-2.5 border-b border-slate-800 mb-1">
            <p class="text-sm font-semibold text-white truncate">{{ displayName }}</p>
            <p v-if="displaySecondaryText" class="text-xs text-slate-400 truncate">
              {{ displaySecondaryText }}
            </p>
          </div>

          <button
            type="button"
            role="menuitem"
            @click="triggerMenuAction('open-profile')"
            class="w-full text-left px-4 py-2 text-sm text-slate-300 hover:bg-white/5 hover:text-white focus-visible:bg-white/10 focus-visible:text-white flex items-center gap-2.5 transition-colors cursor-pointer outline-none"
          >
            <User :size="15" class="text-slate-400" aria-hidden="true" />
            <span>My Profile</span>
          </button>

          <button
            type="button"
            role="menuitem"
            @click="triggerMenuAction('open-settings')"
            class="w-full text-left px-4 py-2 text-sm text-slate-300 hover:bg-white/5 hover:text-white focus-visible:bg-white/10 focus-visible:text-white flex items-center gap-2.5 transition-colors cursor-pointer outline-none"
          >
            <Settings :size="15" class="text-slate-400" aria-hidden="true" />
            <span>Account Settings</span>
          </button>

          <div class="border-t border-slate-800 my-1" role="separator" />

          <button
            type="button"
            role="menuitem"
            @click="triggerMenuAction('logout')"
            class="w-full text-left px-4 py-2 text-sm text-rose-400 hover:bg-rose-500/10 focus-visible:bg-rose-500/15 flex items-center gap-2.5 transition-colors cursor-pointer outline-none"
          >
            <LogOut :size="15" aria-hidden="true" />
            <span>Log Out</span>
          </button>
        </div>
      </transition>
    </div>

    <!-- MOBILE BOTTOM NAVIGATION (Teleportat în body, ascuns pe chat activ, safe-area iOS) -->
    <Teleport to="body">
      <nav
        v-if="!isActiveMobileChat"
        aria-label="Mobile workspace lenses"
        :aria-hidden="!showMobileNav"
        class="md:hidden fixed left-1/2 -translate-x-1/2 z-50 w-max transition-[transform,opacity] duration-300 ease-out motion-reduce:transition-none bottom-[calc(1rem+env(safe-area-inset-bottom))]"
        :class="
          showMobileNav
            ? 'translate-y-0 opacity-100'
            : 'translate-y-24 opacity-0 pointer-events-none'
        "
      >
        <div
          class="bg-slate-900/75 backdrop-blur-2xl border border-white/10 rounded-full px-5 py-1.5 flex items-center justify-center gap-5 shadow-[0_8px_32px_rgba(0,0,0,0.5)]"
        >
          <button
            v-for="lens in lenses"
            :key="'mobile-' + lens.id"
            type="button"
            :tabindex="showMobileNav ? 0 : -1"
            @click="switchLens(lens.id)"
            :aria-label="getLensAriaLabel(lens)"
            :aria-current="activeLens === lens.id ? 'page' : undefined"
            class="relative min-w-[44px] min-h-[44px] flex flex-col items-center justify-center gap-0.5 rounded-full outline-none focus-visible:ring-2 focus-visible:ring-slate-400 group cursor-pointer"
          >
            <span
              v-if="lens.notifications > 0"
              aria-hidden="true"
              class="absolute top-0.5 right-0.5 min-w-[16px] h-[16px] px-1 flex items-center justify-center rounded-full bg-rose-500 border-[1.5px] border-slate-900 text-[8px] font-bold leading-none tabular-nums text-white z-10"
            >
              {{ lens.formattedNotifications }}
            </span>

            <span
              v-if="lens.hasCall"
              aria-hidden="true"
              class="absolute top-1 left-1 w-2 h-2 rounded-full bg-emerald-400 motion-safe:animate-pulse z-10"
            />

            <component
              :is="lens.icon"
              :size="20"
              aria-hidden="true"
              class="transition-transform duration-200 group-active:scale-90 motion-reduce:transition-none"
              :class="activeLens === lens.id ? `${lens.activeTextColor} drop-shadow-md` : 'text-slate-500'"
            />

            <span
              class="text-[9px] font-bold tracking-wider transition-colors duration-200"
              :class="activeLens === lens.id ? lens.activeTextColor : 'text-slate-500'"
            >
              {{ lens.label }}
            </span>
          </button>
        </div>
      </nav>
    </Teleport>
  </header>
</template>