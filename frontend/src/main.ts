import { createApp } from 'vue';
import { createPinia } from 'pinia';
import PrimeVue from 'primevue/config';
import Aura from '@primevue/themes/aura';

import './style.css';
import App from './App.vue';
import router, { sanitizeRedirectPath } from './router';
import { configureApiAuth } from './services/api';
import { useChatStore } from './stores/useChatStore';
import { useProfileStore } from './stores/useProfileStore';
import { useChatDrafts } from './composables/useChatDrafts';

if (typeof document !== 'undefined') {
  document.documentElement.classList.add('dark');
}

const app = createApp(App);
const pinia = createPinia();

app.use(pinia);
app.use(router);
app.use(PrimeVue, {
  theme: {
    preset: Aura,
    options: {
      darkModeSelector: '.dark',
      cssLayer: {
        name: 'primevue',
        order: 'theme, base, primevue, components, utilities',
        },
    },
  },
});

app.config.errorHandler = (err, _instance, info) => {
  if (import.meta.env.DEV) {
    console.error(`[Vue Error] (${info}):`, err);
  }
};

let isHandlingUnauthorized = false;

configureApiAuth({
  onUnauthorized: () => {
    if (isHandlingUnauthorized) return;
    isHandlingUnauthorized = true;

    const chatStore = useChatStore(pinia);
    const profileStore = useProfileStore(pinia);
    const { clearAllDrafts } = useChatDrafts();

    chatStore.cleanupResources();
    profileStore.clearAllBlobUrls();
    clearAllDrafts();

    const currentRoute = router.currentRoute.value;
    if (currentRoute.name === 'login') {
      isHandlingUnauthorized = false;
      return;
    }

    const redirect = !currentRoute.meta.hideLayout
      ? sanitizeRedirectPath(currentRoute.fullPath)
      : null;

    void router
      .replace({
        name: 'login',
        ...(redirect ? { query: { redirect } } : {}),
      })
      .finally(() => {
        isHandlingUnauthorized = false;
      });
  },
});

const bootstrap = async () => {
  try {
    await router.isReady();
  } catch (err) {
    if (import.meta.env.DEV) {
      console.error('[Router Init Error]:', err);
    }
  }

  const mountEl = document.getElementById('app');
  if (mountEl) {
    app.mount(mountEl);
  }
};

void bootstrap();