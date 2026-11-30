
import {
  createRouter,
  createWebHistory,
  type RouteLocationNormalized,
} from 'vue-router';
import LoginView from '../views/LoginView.vue';
import type { ChatEntityId, ChatLens } from '../types/chat';
import { getChatRouteNameForLens, normalizeLens } from '../utils/lensTheme';

declare module 'vue-router' {
  interface RouteMeta {
    title?: string;
    lens?: ChatLens;
    hideLayout?: boolean;
    compactSidebar?: boolean;
    requiresAuth?: boolean;
  }
}

const APP_TITLE = 'Cliq';

const parseChatRouteProps =
  (lens: ChatLens) =>
  (route: RouteLocationNormalized): { activeLens: ChatLens; chatId: ChatEntityId | null } => {
    const rawParam = Array.isArray(route.params.id) ? route.params.id[0] : route.params.id;
    const trimmed = typeof rawParam === 'string' ? rawParam.trim() : '';

    return {
      activeLens: lens,
      chatId: trimmed.length > 0 ? trimmed : null,
    };
  };

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition;

    // Nu reseta scroll-ul la schimbarea conversației active în același workspace split-view
    if (to.name && to.name === from.name && to.meta.compactSidebar) {
      return false;
    }

    return { top: 0 };
  },
  routes: [
    {
      path: '/',
      redirect: { name: 'login' },
    },
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { title: 'Sign in', hideLayout: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('../views/RegisterView.vue'),
      meta: { title: 'Create account', hideLayout: true },
    },

    // ==========================================
    // LENTILA DATE + SPLIT-VIEW CHAT
    // ==========================================
    {
      path: '/dating',
      name: 'dating',
      component: () => import('../views/DatingView.vue'),
      meta: { title: 'Date', lens: 'DATE', requiresAuth: true },
    },
    {
      path: '/dating/chats/:id?',
      name: 'dating-chats',
      component: () => import('../views/ChatWorkspaceView.vue'),
      meta: { title: 'Date Chats', lens: 'DATE', compactSidebar: true, requiresAuth: true },
      props: parseChatRouteProps('DATE'),
    },

    // ==========================================
    // LENTILA PRO
    // ==========================================
    {
      path: '/pro',
      component: () => import('../views/ProView.vue'),
      meta: { lens: 'PRO', requiresAuth: true },
      children: [
        {
          path: '',
          name: 'pro-home',
          component: () => import('../components/pro/ProExploreView.vue'),
          meta: { title: 'Pro Explore', lens: 'PRO', requiresAuth: true },
        },
        {
          path: 'chats/:id?',
          name: 'pro-chats',
          component: () => import('../views/ChatWorkspaceView.vue'),
          meta: { title: 'Pro Chats', lens: 'PRO', compactSidebar: true, requiresAuth: true },
          props: parseChatRouteProps('PRO'),
        },
        {
          path: 'chat/:id',
          name: 'chat-detail',
          redirect: (to) => {
            const rawLens = Array.isArray(to.query.lens) ? to.query.lens[0] : to.query.lens;
            const targetLens = typeof rawLens === 'string' ? normalizeLens(rawLens) : 'PRO';
            const { lens: _droppedLens, ...restQuery } = to.query;

            return {
              name: getChatRouteNameForLens(targetLens),
              params: { id: to.params.id },
              query: restQuery,
            };
          },
        },
      ],
    },

    // ==========================================
    // LENTILA SOCIAL + SPLIT-VIEW CHAT
    // ==========================================
    {
      path: '/social',
      name: 'Social',
      component: () => import('../views/SocialView.vue'),
      meta: { title: 'Social', lens: 'SOCIAL', requiresAuth: true },
    },
    {
      path: '/social/chats/:id?',
      name: 'social-chats',
      component: () => import('../views/ChatWorkspaceView.vue'),
      meta: { title: 'Social Chats', lens: 'SOCIAL', compactSidebar: true, requiresAuth: true },
      props: parseChatRouteProps('SOCIAL'),
    },
    {
      path: '/social/groups',
      name: 'social-groups',
      component: () => import('../views/SocialGroupsView.vue'),
      meta: { title: 'Social Groups', lens: 'SOCIAL', requiresAuth: true },
    },

    // ==========================================
    // EDITARE PROFIL
    // ==========================================
    {
      path: '/profile',
      name: 'profile',
      component: () => import('../views/ProfileEditView.vue'),
      meta: { title: 'Edit Profile', compactSidebar: true, requiresAuth: true },
    },

    // Fallback pentru rute inexistente
    {
      path: '/:pathMatch(.*)*',
      redirect: { name: 'login' },
    },
  ],
});

router.afterEach((to) => {
  if (typeof document === 'undefined') return;
  document.title = to.meta.title ? `${to.meta.title} · ${APP_TITLE}` : APP_TITLE;
});

export default router;
