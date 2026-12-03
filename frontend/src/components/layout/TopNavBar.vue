<!-- frontend/src/components/layout/TopNavBar.vue -->
<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import { Bell, Check, CheckCheck } from 'lucide-vue-next';
import api from '../../services/api';
import { useProStore } from '../../stores/useProStore';
import { getAvatarInitials } from '../../utils/avatar';

interface NotificationItem {
  id: number;
  lens: 'DATE' | 'SOCIAL' | 'PRO';
  type: string;
  title: string;
  body: string;
  referenceId: string | null;
  isRead: boolean;
  createdAt: string;
}

interface NotificationPage {
  items: NotificationItem[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
}

interface AuthMeInfo {
  id: number;
  username: string;
  displayName: string;
  email: string;
  avatarUrl: string | null;
}

const router = useRouter();
const route = useRoute();
const proStore = useProStore();

// ==========================================
// 1. STATE PENTRU NOTIFICĂRI REALE & USER
// ==========================================
const dynamicNotifications = ref({
  DATE: 0,
  SOCIAL: 0,
  PRO: 0
});

const notificationsList = ref<NotificationItem[]>([]);
const isNotificationsOpen = ref(false);
const isLoadingNotifications = ref(false);
const selectedNotifFilter = ref<'ALL' | 'PRO' | 'SOCIAL' | 'DATE'>('ALL');
const notifContainerRef = ref<HTMLElement | null>(null);

const currentUser = ref<AuthMeInfo | null>(null);

let pollingInterval: ReturnType<typeof setInterval>;

const totalUnreadCount = computed(
  () =>
    dynamicNotifications.value.DATE +
    dynamicNotifications.value.SOCIAL +
    dynamicNotifications.value.PRO
);

const filteredNotifications = computed(() => {
  if (selectedNotifFilter.value === 'ALL') return notificationsList.value;
  return notificationsList.value.filter((n) => n.lens === selectedNotifFilter.value);
});

const fetchCurrentUser = async () => {
  if (!localStorage.getItem('token')) return;
  try {
    const { data } = await api.get<AuthMeInfo>('/api/auth/me');
    currentUser.value = data;
  } catch (error) {
    console.error('Error fetching current user:', error);
  }
};

// Fetch unread badge counts across ALL lenses (including current active lens)
const fetchNotifications = async () => {
  if (!localStorage.getItem('token')) return;
  try {
    const { data } = await api.get<{ DATE?: number; SOCIAL?: number; PRO?: number }>(
      '/api/notifications/unread'
    );
    const prevPro = dynamicNotifications.value.PRO;
    dynamicNotifications.value.DATE = data.DATE ?? 0;
    dynamicNotifications.value.SOCIAL = data.SOCIAL ?? 0;
    dynamicNotifications.value.PRO = data.PRO ?? 0;

    // If new PRO notifications arrived while on /pro, refresh PRO workspace data
    if (activeLens.value === 'PRO' && dynamicNotifications.value.PRO > prevPro) {
      proStore.fetchProData();
      proStore.fetchTalents();
    }
  } catch (error) {
    console.error('Error fetching notifications:', error);
  }
};

const fetchNotificationItems = async () => {
  if (!localStorage.getItem('token')) return;
  isLoadingNotifications.value = true;
  try {
    const { data } = await api.get<NotificationPage>('/api/notifications', {
      params: { page: 0, size: 25 }
    });
    notificationsList.value = data.items;
  } catch (error) {
    console.error('Error loading notifications list:', error);
  } finally {
    isLoadingNotifications.value = false;
  }
};

const toggleNotificationsDropdown = async () => {
  isDropdownOpen.value = false;
  isNotificationsOpen.value = !isNotificationsOpen.value;
  if (isNotificationsOpen.value) {
    await Promise.all([fetchNotifications(), fetchNotificationItems()]);
  }
};

const handleNotificationClick = async (item: NotificationItem) => {
  if (!item.isRead) {
    try {
      await api.put(`/api/notifications/${item.id}/read`);
      item.isRead = true;
      if (dynamicNotifications.value[item.lens] > 0) {
        dynamicNotifications.value[item.lens]--;
      }
    } catch (error) {
      console.error('Failed to mark notification as read:', error);
    }
  }

  isNotificationsOpen.value = false;
  if (item.lens === 'PRO') {
    if (!route.path.startsWith('/pro')) {
      await router.push('/pro');
    }
    proStore.fetchProData();
    proStore.fetchTalents();
  } else if (item.lens === 'SOCIAL') {
    await router.push('/social');
  } else if (item.lens === 'DATE') {
    await router.push('/dating');
  }
};

const markFilterRead = async () => {
  if (!localStorage.getItem('token')) return;
  try {
    const targetLenses: Array<'DATE' | 'SOCIAL' | 'PRO'> =
      selectedNotifFilter.value === 'ALL'
        ? ['PRO', 'SOCIAL', 'DATE']
        : [selectedNotifFilter.value];

    await Promise.all(
      targetLenses
        .filter((lens) => dynamicNotifications.value[lens] > 0)
        .map((lens) => api.post(`/api/notifications/mark-read/${lens}`))
    );

    for (const lens of targetLenses) {
      dynamicNotifications.value[lens] = 0;
    }
    notificationsList.value.forEach((n) => {
      if (targetLenses.includes(n.lens)) {
        n.isRead = true;
      }
    });
  } catch (error) {
    console.error('Failed to mark notifications read:', error);
  }
};

const formatRelativeTime = (isoDate: string): string => {
  const diffSec = Math.max(0, Math.floor((Date.now() - new Date(isoDate).getTime()) / 1000));
  if (diffSec < 60) return 'chiar acum';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `acum ${diffMin} min`;
  const diffHours = Math.floor(diffMin / 60);
  if (diffHours < 24) return `acum ${diffHours} h`;
  const diffDays = Math.floor(diffHours / 24);
  return `acum ${diffDays} zile`;
};

const lensBadgeStyle = (lens: 'DATE' | 'SOCIAL' | 'PRO'): string => {
  if (lens === 'PRO') return 'bg-indigo-500/20 text-indigo-300 border-indigo-500/30';
  if (lens === 'SOCIAL') return 'bg-emerald-500/20 text-emerald-300 border-emerald-500/30';
  return 'bg-rose-500/20 text-rose-300 border-rose-500/30';
};

const handleWindowFocus = () => {
  fetchNotifications();
  if (isNotificationsOpen.value) {
    fetchNotificationItems();
  }
};

const handleVisibilityChange = () => {
  if (document.visibilityState === 'visible') {
    handleWindowFocus();
  }
};

const startPolling = () => {
  fetchCurrentUser();
  fetchNotifications();
  pollingInterval = setInterval(fetchNotifications, 8000);
};

// ==========================================
// 2. STATE & ROUTES
// ==========================================
const activeLens = computed(() => {
  if (route.path.includes('/social')) return 'SOCIAL';
  if (route.path.includes('/dating')) return 'DATE';
  return 'PRO';
});

// ==========================================
// 3. LENSES CONFIGURATION
// ==========================================
const LENSES = computed(() => [
  {
    id: 'DATE',
    label: 'DATE',
    activeTextColor: 'text-[#F43F5E]',
    pillClass: 'bg-[#F43F5E]/10 border-[#F43F5E]/40 shadow-[0_0_20px_rgba(244,63,94,0.35)] border',
    logoColor: 'to-[#F43F5E]',
    badgeClass: 'bg-[#F43F5E]/20 text-[#F43F5E] border-[#F43F5E]/30',
    notifications: dynamicNotifications.value.DATE,
    iconPath:
      'M4.318 6.318a4.5 4.5 0 000 6.364L12 20.364l7.682-7.682a4.5 4.5 0 00-6.364-6.364L12 7.636l-1.318-1.318a4.5 4.5 0 00-6.364 0z'
  },
  {
    id: 'SOCIAL',
    label: 'SOCIAL',
    activeTextColor: 'text-emerald-400',
    pillClass: 'bg-emerald-500/10 border-emerald-400/40 shadow-[0_0_20px_rgba(16,185,129,0.35)] border',
    logoColor: 'to-emerald-500',
    badgeClass: 'bg-emerald-500/20 text-emerald-400 border-emerald-500/30',
    notifications: dynamicNotifications.value.SOCIAL,
    iconPath:
      'M17 20h5v-2a3 3 0 00-5.356-1.857M17 20H7m10 0v-2c0-.656-.126-1.283-.356-1.857M7 20H2v-2a3 3 0 015.356-1.857M7 20v-2c0-.656.126-1.283.356-1.857m0 0a5.002 5.002 0 019.288 0M15 7a3 3 0 11-6 0 3 3 0 016 0zm6 3a2 2 0 11-4 0 2 2 0 014 0zM7 10a2 2 0 11-4 0 2 2 0 014 0z'
  },
  {
    id: 'PRO',
    label: 'PRO',
    activeTextColor: 'text-indigo-400',
    pillClass: 'bg-indigo-500/10 border-indigo-400/40 shadow-[0_0_20px_rgba(79,70,229,0.35)] border',
    logoColor: 'to-indigo-500',
    badgeClass: 'bg-indigo-500/20 text-indigo-400 border-indigo-500/30',
    notifications: dynamicNotifications.value.PRO,
    iconPath:
      'M21 13.255A23.931 23.931 0 0112 15c-3.183 0-6.22-.62-9-1.745M16 6V4a2 2 0 00-2-2h-4a2 2 0 00-2 2v2m4 6h.01M5 20h14a2 2 0 002-2V8a2 2 0 00-2-2H5a2 2 0 00-2 2v10a2 2 0 002 2z'
  }
]);

const activeConfig = computed(
  () => LENSES.value.find((l) => l.id === activeLens.value) || LENSES.value[2]
);

// ==========================================
// 4. LENS SWITCHING & LOGOUT LOGIC
// ==========================================
const switchLens = async (lensId: string) => {
  const key = lensId as 'DATE' | 'SOCIAL' | 'PRO';
  const hadUnread = dynamicNotifications.value[key] > 0;

  if (activeLens.value === lensId && !hadUnread) return;

  if (hadUnread && localStorage.getItem('token')) {
    dynamicNotifications.value[key] = 0;
    try {
      await api.post(`/api/notifications/mark-read/${lensId}`);
    } catch (error) {
      console.error('Failed to sync notification read status:', error);
    }
  }

  if (activeLens.value !== lensId) {
    if (lensId === 'PRO') router.push('/pro');
    if (lensId === 'SOCIAL') router.push('/social');
    if (lensId === 'DATE') router.push('/dating');
  }
};

const handleLogout = async () => {
  try {
    if (localStorage.getItem('token')) {
      await api.post('/api/auth/logout');
    }
  } catch {
    // ignore logout network error
  } finally {
    localStorage.removeItem('token');
    localStorage.removeItem('isStudent');
    isDropdownOpen.value = false;
    router.push('/login');
  }
};

// ==========================================
// 5. DROPDOWN & ACCESSIBILITY LOGIC
// ==========================================
const isDropdownOpen = ref(false);
const profileContainerRef = ref<HTMLElement | null>(null);
const isReady = ref(false);

const toggleDropdown = () => {
  isNotificationsOpen.value = false;
  isDropdownOpen.value = !isDropdownOpen.value;
};

const handleClickOutside = (event: MouseEvent) => {
  const target = event.target as Node;
  if (isDropdownOpen.value && profileContainerRef.value && !profileContainerRef.value.contains(target)) {
    isDropdownOpen.value = false;
  }
  if (isNotificationsOpen.value && notifContainerRef.value && !notifContainerRef.value.contains(target)) {
    isNotificationsOpen.value = false;
  }
};

const handleKeydown = (event: KeyboardEvent) => {
  if (event.key === 'Escape') {
    isDropdownOpen.value = false;
    isNotificationsOpen.value = false;
  }
};

// ==========================================
// 6. SLIDING PILL ANIMATION (Desktop)
// ==========================================
const buttonRefs = ref<HTMLElement[]>([]);
const pillStyle = ref({ left: '0px', width: '0px', height: '0px', top: '0px' });

const updatePillPosition = async () => {
  await nextTick();
  const index = LENSES.value.findIndex((l) => l.id === activeLens.value);
  const btn = buttonRefs.value[index];

  if (btn) {
    pillStyle.value = {
      left: `${btn.offsetLeft}px`,
      top: `${btn.offsetTop}px`,
      width: `${btn.offsetWidth}px`,
      height: `${btn.offsetHeight}px`
    };
  }
};

watch(activeLens, () => {
  updatePillPosition();
  fetchNotifications();
});

// ==========================================
// 7. SMART SCROLL LOGIC (Mobile)
// ==========================================
const showNav = ref(true);
const lastScrollY = ref(0);

const handleScroll = () => {
  const currentScrollY = window.scrollY;
  if (currentScrollY < 60) showNav.value = true;
  else if (currentScrollY > lastScrollY.value) showNav.value = false;
  else showNav.value = true;
  lastScrollY.value = currentScrollY;
};

// ==========================================
// LIFECYCLE HOOKS
// ==========================================
onMounted(() => {
  window.addEventListener('resize', updatePillPosition);
  window.addEventListener('scroll', handleScroll, { passive: true });
  window.addEventListener('focus', handleWindowFocus);
  document.addEventListener('visibilitychange', handleVisibilityChange);
  document.addEventListener('click', handleClickOutside);
  document.addEventListener('keydown', handleKeydown);

  startPolling();

  updatePillPosition();
  setTimeout(() => {
    isReady.value = true;
  }, 50);
});

onUnmounted(() => {
  window.removeEventListener('resize', updatePillPosition);
  window.removeEventListener('scroll', handleScroll);
  window.removeEventListener('focus', handleWindowFocus);
  document.removeEventListener('visibilitychange', handleVisibilityChange);
  document.removeEventListener('click', handleClickOutside);
  document.removeEventListener('keydown', handleKeydown);

  if (pollingInterval) clearInterval(pollingInterval);
});
</script>

<template>
  <!-- HEADER DESKTOP & MOBILE TOP -->
  <header class="sticky top-0 h-16 md:h-20 px-4 md:px-8 border-b border-white/5 bg-slate-900/50 backdrop-blur-xl flex items-center justify-between select-none z-50">
    <!-- Logo Area -->
    <div class="flex items-center gap-2">
      <span
        :class="[
          'text-2xl md:text-3xl font-extrabold tracking-tight bg-gradient-to-r from-white via-slate-200 bg-clip-text text-transparent transition-colors duration-500',
          activeConfig.logoColor
        ]"
      >
        Cliq
      </span>
      <span
        :class="[
          'text-[9px] md:text-[10px] font-semibold uppercase tracking-wider px-1.5 py-0.5 rounded border transition-colors duration-500 mt-1',
          activeConfig.badgeClass
        ]"
      >
        {{ activeLens }}
      </span>
    </div>

    <!-- DESKTOP NAV -->
    <nav class="hidden md:flex relative items-center bg-slate-950/60 p-1.5 rounded-full ring-1 ring-white/10 shadow-2xl space-x-2">
      <!-- Visual background pill -->
      <div
        class="absolute rounded-full ease-[cubic-bezier(0.25,1,0.5,1)] backdrop-blur-md"
        :style="pillStyle"
        :class="[activeConfig.pillClass, isReady ? 'transition-all duration-500' : 'transition-none']"
      ></div>

      <button
        v-for="(lens, index) in LENSES"
        :key="lens.id"
        :ref="(el) => { if (el) buttonRefs[index] = el as HTMLElement; }"
        type="button"
        @click="switchLens(lens.id)"
        class="relative z-10 px-6 py-2 rounded-full text-sm font-bold transition-colors duration-300 outline-none focus-visible:ring-2 focus-visible:ring-slate-400 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 cursor-pointer"
        :class="activeLens === lens.id ? activeConfig.activeTextColor : 'text-slate-400 hover:text-white'"
        :aria-current="activeLens === lens.id ? 'page' : undefined"
      >
        {{ lens.label }}

        <!-- Desktop Notification Badge -->
        <span
          v-if="lens.notifications > 0"
          class="absolute top-0.5 right-1.5 min-w-[16px] h-4 px-1 flex items-center justify-center rounded-full bg-rose-500 border-2 border-slate-950 text-[9px] font-bold text-white shadow-[0_0_8px_rgba(244,63,94,0.6)]"
        >
          {{ lens.notifications > 99 ? '99+' : lens.notifications }}
        </span>
      </button>
    </nav>

    <!-- RIGHT ACTIONS: NOTIFICATIONS BELL + USER PROFILE -->
    <div class="flex items-center gap-3">
      <!-- Notification Bell & Dropdown -->
      <div class="relative" ref="notifContainerRef">
        <button
          type="button"
          @click="toggleNotificationsDropdown"
          aria-label="Notifications"
          class="relative w-9 h-9 md:w-10 md:h-10 rounded-full bg-slate-900/80 border border-white/10 hover:border-indigo-400/50 hover:bg-slate-800 text-slate-300 hover:text-white flex items-center justify-center transition-all cursor-pointer outline-none"
        >
          <Bell :size="18" />
          <span
            v-if="totalUnreadCount > 0"
            class="absolute -top-1 -right-1 min-w-[18px] h-[18px] px-1 flex items-center justify-center rounded-full bg-rose-500 border-2 border-slate-950 text-[9px] font-extrabold text-white shadow-[0_0_10px_rgba(244,63,94,0.7)]"
          >
            {{ totalUnreadCount > 99 ? '99+' : totalUnreadCount }}
          </span>
        </button>

        <!-- Notifications Center Panel -->
        <transition
          enter-active-class="transition ease-out duration-200"
          enter-from-class="opacity-0 translate-y-2 scale-95"
          enter-to-class="opacity-100 translate-y-0 scale-100"
          leave-active-class="transition ease-in duration-150"
          leave-from-class="opacity-100 translate-y-0 scale-100"
          leave-to-class="opacity-0 translate-y-2 scale-95"
        >
          <div
            v-if="isNotificationsOpen"
            class="absolute right-0 top-12 md:top-14 w-80 sm:w-96 bg-slate-900 border border-white/10 rounded-2xl shadow-2xl overflow-hidden z-50 flex flex-col max-h-[75vh]"
          >
            <!-- Panel Header -->
            <div class="px-4 py-3 border-b border-white/10 flex items-center justify-between bg-slate-950/50">
              <div class="flex items-center gap-2">
                <h3 class="text-sm font-bold text-white">Notificări</h3>
                <span
                  v-if="totalUnreadCount > 0"
                  class="px-1.5 py-0.5 rounded-full text-[10px] font-bold bg-rose-500/20 text-rose-300 border border-rose-500/30"
                >
                  {{ totalUnreadCount }} noi
                </span>
              </div>
              <button
                v-if="totalUnreadCount > 0"
                type="button"
                @click="markFilterRead"
                class="flex items-center gap-1 text-[11px] font-semibold text-indigo-400 hover:text-indigo-300 transition-colors cursor-pointer"
              >
                <CheckCheck :size="14" />
                <span>Marchează citite</span>
              </button>
            </div>

            <!-- Lens Filter Tabs -->
            <div class="px-3 py-2 border-b border-white/5 flex items-center gap-1.5 bg-slate-900/80">
              <button
                v-for="tab in (['ALL', 'PRO', 'SOCIAL', 'DATE'] as const)"
                :key="tab"
                type="button"
                @click="selectedNotifFilter = tab"
                class="px-2.5 py-1 rounded-lg text-[11px] font-bold transition-all cursor-pointer flex items-center gap-1"
                :class="
                  selectedNotifFilter === tab
                    ? 'bg-indigo-600 text-white'
                    : 'text-slate-400 hover:text-white hover:bg-white/5'
                "
              >
                <span>{{ tab === 'ALL' ? 'Toate' : tab }}</span>
                <span
                  v-if="tab !== 'ALL' && dynamicNotifications[tab] > 0"
                  class="px-1 rounded-full text-[9px] bg-black/30 text-white"
                >
                  {{ dynamicNotifications[tab] }}
                </span>
              </button>
            </div>

            <!-- Notification Items List -->
            <div class="overflow-y-auto divide-y divide-white/5 flex-1">
              <div v-if="isLoadingNotifications" class="p-6 text-center text-xs text-slate-400">
                Se încarcă notificările...
              </div>

              <button
                v-else-if="filteredNotifications.length > 0"
                v-for="item in filteredNotifications"
                :key="item.id"
                type="button"
                @click="handleNotificationClick(item)"
                class="w-full text-left px-4 py-3 hover:bg-white/[0.06] transition-colors flex items-start gap-3 cursor-pointer"
                :class="!item.isRead ? 'bg-indigo-500/[0.07]' : ''"
              >
                <span
                  class="mt-0.5 px-1.5 py-0.5 rounded text-[9px] font-extrabold uppercase border shrink-0"
                  :class="lensBadgeStyle(item.lens)"
                >
                  {{ item.lens }}
                </span>

                <div class="flex-1 min-w-0">
                  <div class="flex items-start justify-between gap-2">
                    <p
                      class="text-xs leading-snug line-clamp-1"
                      :class="!item.isRead ? 'font-bold text-white' : 'font-medium text-slate-300'"
                    >
                      {{ item.title }}
                    </p>
                    <span
                      v-if="!item.isRead"
                      class="w-2 h-2 rounded-full bg-rose-500 shrink-0 mt-1 shadow-[0_0_6px_rgba(244,63,94,0.8)]"
                    ></span>
                    <Check v-else :size="12" class="text-slate-600 shrink-0 mt-0.5" />
                  </div>
                  <p class="text-[11px] text-slate-400 line-clamp-2 mt-0.5">{{ item.body }}</p>
                  <span class="text-[10px] text-slate-500 mt-1 block">
                    {{ formatRelativeTime(item.createdAt) }}
                  </span>
                </div>
              </button>

              <div v-else class="p-8 text-center flex flex-col items-center gap-2">
                <Bell :size="22" class="text-slate-600" />
                <p class="text-xs font-medium text-slate-400">Nicio notificare încă.</p>
              </div>
            </div>
          </div>
        </transition>
      </div>

      <!-- User Profile Area -->
      <div class="relative" ref="profileContainerRef">
        <button
          @click="toggleDropdown"
          class="w-9 h-9 md:w-10 md:h-10 rounded-full border-2 border-slate-700 hover:border-slate-400 transition-colors overflow-hidden outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-offset-slate-950 focus-visible:ring-indigo-500 shadow-lg cursor-pointer flex items-center justify-center bg-indigo-600/30 text-xs font-bold text-white"
          aria-haspopup="true"
          :aria-expanded="isDropdownOpen"
        >
          <img
            v-if="currentUser?.avatarUrl"
            :src="currentUser.avatarUrl"
            alt="User Profile"
            class="w-full h-full object-cover"
          />
          <span v-else>{{ getAvatarInitials(currentUser?.displayName || 'User') }}</span>
        </button>

        <!-- Dropdown Menu -->
        <transition
          enter-active-class="transition ease-out duration-200"
          enter-from-class="opacity-0 translate-y-2 scale-95"
          enter-to-class="opacity-100 translate-y-0 scale-100"
          leave-active-class="transition ease-in duration-150"
          leave-from-class="opacity-100 translate-y-0 scale-100"
          leave-to-class="opacity-0 translate-y-2 scale-95"
        >
          <div
            v-if="isDropdownOpen"
            class="absolute right-0 top-12 md:top-14 w-52 bg-slate-900 border border-slate-800 rounded-xl shadow-2xl overflow-hidden py-1 z-50"
          >
            <div class="px-4 py-2.5 border-b border-slate-800 mb-1">
              <p class="text-sm font-semibold text-white truncate">
                {{ currentUser?.displayName || 'Utilizator Cliq' }}
              </p>
              <p class="text-xs text-slate-400 truncate">{{ currentUser?.email || '' }}</p>
            </div>
            <button
              type="button"
              @click="handleLogout"
              class="w-full text-left block px-4 py-2 text-sm text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer"
            >
              Log Out
            </button>
          </div>
        </transition>
      </div>
    </div>
  </header>

  <!-- MOBILE BOTTOM NAVIGATION (Smart Scroll) -->
  <div
    class="md:hidden fixed left-1/2 -translate-x-1/2 z-50 w-max transition-all duration-500 ease-in-out"
    :class="showNav ? 'bottom-4 translate-y-0 opacity-100' : '-bottom-24 translate-y-24 opacity-0 pointer-events-none'"
  >
    <div class="bg-slate-900/60 backdrop-blur-2xl border border-white/10 rounded-full px-5 py-1.5 flex items-center justify-center gap-5 shadow-[0_8px_32px_rgba(0,0,0,0.5)]">
      <button
        v-for="lens in LENSES"
        :key="'mobile-' + lens.id"
        @click="switchLens(lens.id)"
        class="relative flex flex-col items-center justify-center gap-0.5 w-11 outline-none group cursor-pointer"
      >
        <span
          v-if="lens.notifications > 0"
          class="absolute top-0 right-1.5 flex h-3.5 w-3.5 items-center justify-center rounded-full bg-rose-500 border-[1.5px] border-slate-900 text-[8px] text-white z-10"
        >
          {{ lens.notifications }}
        </span>

        <svg
          class="w-5 h-5 transition-all duration-300 group-active:scale-90"
          :class="activeLens === lens.id ? lens.activeTextColor + ' drop-shadow-md' : 'text-slate-500'"
          fill="none"
          stroke="currentColor"
          viewBox="0 0 24 24"
        >
          <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" :d="lens.iconPath" />
        </svg>

        <span
          class="text-[8px] font-bold tracking-wider transition-colors duration-300"
          :class="activeLens === lens.id ? lens.activeTextColor : 'text-slate-500'"
        >
          {{ lens.label }}
        </span>
      </button>
    </div>
  </div>
</template>
