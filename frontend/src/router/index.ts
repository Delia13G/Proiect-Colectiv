import {
  createRouter,
  createWebHistory,
  isNavigationFailure,
  type RouteLocationNormalized,
  type RouteLocationRaw,
} from 'vue-router';
import LoginView from '../views/LoginView.vue';
import type { ChatEntityId, ChatLens } from '../types/chat';
import { getSafeScrollBehavior } from '../utils/dom';
import { getChatRouteNameForLens, normalizeLens } from '../utils/lensTheme';

declare module 'vue-router' {
  interface RouteMeta {
    title?: string;
    lens?: ChatLens;
    hideLayout?: boolean;
    compactSidebar?: boolean;
    requiresAuth?: boolean;
    guestOnly?: boolean;
  }
}

export interface RouterAuthConfig {
  isAuthenticated: () => boolean | Promise<boolean>;
  defaultAuthenticatedRoute?: RouteLocationRaw;
}

const APP_TITLE = 'Cliq';
const CHUNK_RELOAD_KEY_PREFIX = 'cliq:chunk-reload:';
const CHUNK_ERROR_RE =
  /Failed to fetch dynamically imported module|Importing a module script failed|Loading chunk [\d]+ failed|error loading dynamically imported module/i;

let authGuardConfig: RouterAuthConfig | null = null;

export const configureRouterAuth = (config: RouterAuthConfig): void => {
  authGuardConfig = config;
};

export const resetRouterAuth = (): void => {
  authGuardConfig = null;
};

export const sanitizeRedirectPath = (raw: unknown): string | null => {
  const value = Array.isArray(raw) ? raw[0] : raw;
  if (typeof value !== 'string') return null;

  const trimmed = value.trim();
  if (
    trimmed === '/login' ||
    trimmed.startsWith('/login?') ||
    trimmed === '/register' ||
    trimmed.startsWith('/register?') ||
    trimmed === '/forgot-password' ||
    trimmed.startsWith('/forgot-password?') ||
    trimmed === '/reset-password' ||
    trimmed.startsWith('/reset-password?')
  ) {
    return null;
  }

  if (
    trimmed === '/login' ||
    trimmed.startsWith('/login?') ||
    trimmed === '/register' ||
    trimmed.startsWith('/register?')
  ) {
    return null;
  }

  return trimmed;
};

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

    if (to.hash) {
      return { el: to.hash, behavior: getSafeScrollBehavior('smooth') };
    }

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
      meta: { title: 'Sign in', hideLayout: true, guestOnly: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('../views/RegisterView.vue'),
      meta: { title: 'Create account', hideLayout: true, guestOnly: true },
    },
    {
      path: '/forgot-password',
      name: 'forgot-password',
      component: () => import('../views/ForgotPasswordView.vue'),
      meta: { title: 'Reset password', hideLayout: true, guestOnly: true },
    },
    {
      path: '/reset-password',
      name: 'reset-password',
      component: () => import('../views/ResetPasswordView.vue'),
      meta: { title: 'Choose new password', hideLayout: true, guestOnly: true },
    },
    {
      path: '/terms',
      name: 'terms',
      component: () => import('../views/TermsView.vue'),
      meta: { title: 'Terms of Service', hideLayout: true },
    },
    {
      path: '/privacy',
      name: 'privacy',
      component: () => import('../views/PrivacyView.vue'),
      meta: { title: 'Privacy Policy', hideLayout: true },
    },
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
            const rawId = Array.isArray(to.params.id) ? to.params.id[0] : to.params.id;
            const cleanId = typeof rawId === 'string' ? rawId.trim() : '';

            const restQuery = Object.fromEntries(
              Object.entries(to.query).filter(([key]) => key !== 'lens')
            );

            return {
              name: getChatRouteNameForLens(targetLens),
              ...(cleanId ? { params: { id: cleanId } } : {}),
              query: restQuery,
            };
          },
        },
      ],
    },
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
    {
      path: '/profile',
      name: 'profile',
      component: () => import('../views/ProfileEditView.vue'),
      meta: { title: 'Edit Profile', compactSidebar: true, requiresAuth: true },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: () => ({ name: 'login' }),
    },
  ],
});

router.beforeEach(async (to) => {
  if (!authGuardConfig) return true;

  const authenticated = await authGuardConfig.isAuthenticated();

  if (to.meta.requiresAuth && !authenticated) {
    const redirect = sanitizeRedirectPath(to.fullPath);
    return {
      name: 'login',
      ...(redirect ? { query: { redirect } } : {}),
    };
  }

  if (to.meta.guestOnly && authenticated) {
    const redirect = sanitizeRedirectPath(to.query.redirect);
    return redirect ?? authGuardConfig.defaultAuthenticatedRoute ?? { name: 'pro-home' };
  }

  return true;
});

router.afterEach((to, _from, failure) => {
  if (isNavigationFailure(failure)) return;

  if (typeof sessionStorage !== 'undefined') {
    try {
      sessionStorage.removeItem(`${CHUNK_RELOAD_KEY_PREFIX}${to.fullPath}`);
    } catch {
      // Ignore storage restrictions
    }
  }

  if (typeof document === 'undefined') return;
  document.title = to.meta.title ? `${to.meta.title} · ${APP_TITLE}` : APP_TITLE;
});

router.onError((error, to) => {
  if (typeof window === 'undefined' || typeof sessionStorage === 'undefined') return;

  const message = error instanceof Error ? error.message : String(error ?? '');
  if (!CHUNK_ERROR_RE.test(message)) return;

  const reloadKey = `${CHUNK_RELOAD_KEY_PREFIX}${to.fullPath}`;
  try {
    if (sessionStorage.getItem(reloadKey)) return;
    sessionStorage.setItem(reloadKey, '1');
    window.location.assign(router.resolve(to.fullPath).href);
  } catch {
    // Ignore storage restrictions
  }
});

export default router;