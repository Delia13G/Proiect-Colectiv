<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import {
  Eye,
  EyeOff,
  Loader2,
  AlertTriangle,
  Check,
  Circle,
  KeyRound,
  CheckCircle2,
} from 'lucide-vue-next';
import { authService } from '../services/authService';
import { getApiErrorMessage } from '../services/api';

const route = useRoute();

const token = ref('');
const hasTokenFromUrl = ref(false);
const newPassword = ref('');
const confirmPassword = ref('');

const showPassword = ref(false);
const showConfirmPassword = ref(false);
const capsLockOn = ref(false);
const isLoading = ref(false);
const serverError = ref('');
const isResetSuccess = ref(false);

const touched = ref({
  token: false,
  newPassword: false,
  confirmPassword: false,
});

onMounted(() => {
  const queryToken = Array.isArray(route.query.token) ? route.query.token[0] : route.query.token;
  if (typeof queryToken === 'string' && queryToken.trim()) {
    token.value = queryToken.trim();
    hasTokenFromUrl.value = true;
  }
});

const checkCapsLock = (event: KeyboardEvent) => {
  capsLockOn.value =
    typeof event.getModifierState === 'function'
      ? event.getModifierState('CapsLock')
      : false;
};

const passwordRules = computed(() => [
  { label: 'Min. 8 characters', met: newPassword.value.length >= 8 },
  { label: 'One uppercase letter', met: /[A-Z]/.test(newPassword.value) },
  { label: 'One number', met: /[0-9]/.test(newPassword.value) },
  { label: 'One special character', met: /[^A-Za-z0-9]/.test(newPassword.value) },
]);

const passwordStrength = computed(() => passwordRules.value.filter((rule) => rule.met).length);

const strengthColor = computed(() => {
  if (passwordStrength.value <= 1) return 'bg-rose-500';
  if (passwordStrength.value === 2) return 'bg-amber-500';
  if (passwordStrength.value === 3) return 'bg-blue-400';
  return 'bg-emerald-500';
});

const errors = computed(() => ({
  token: !token.value.trim() ? 'Reset token is required' : '',
  newPassword:
    !newPassword.value || passwordStrength.value < 4
      ? 'Password does not meet all requirements'
      : '',
  confirmPassword:
    !confirmPassword.value || confirmPassword.value !== newPassword.value
      ? 'Passwords do not match'
      : '',
}));

const handleSubmit = async () => {
  touched.value.token = true;
  touched.value.newPassword = true;
  touched.value.confirmPassword = true;

  const hasErrors = Object.values(errors.value).some((err) => err !== '');
  if (hasErrors || isLoading.value) return;

  isLoading.value = true;
  serverError.value = '';

  try {
    await authService.resetPassword(token.value.trim(), newPassword.value);
    isResetSuccess.value = true;
  } catch (error) {
    console.error('Reset password failed:', error);
    serverError.value = getApiErrorMessage(
      error,
      'Reset token is invalid or has expired.'
    );
  } finally {
    isLoading.value = false;
  }
};
</script>

<template>
  <div class="relative z-10 w-full max-w-[90%] md:max-w-md p-6 md:p-10 backdrop-blur-xl bg-white/5 border border-white/10 rounded-3xl shadow-[0_8px_32px_0_rgba(0,0,0,0.37)]">
    <div class="text-center mb-8">
      <h1 class="text-3xl md:text-4xl font-black text-transparent bg-clip-text bg-gradient-to-r from-indigo-400 via-rose-400 to-emerald-400 pb-1">
        New Password
      </h1>
      <p class="text-slate-400 mt-2 text-xs md:text-sm">
        Choose a strong password for your Cliq account.
      </p>
    </div>

    <div v-if="isResetSuccess" class="text-center py-6">
      <div class="w-16 h-16 bg-emerald-500/20 rounded-full flex items-center justify-center mx-auto mb-5">
        <CheckCircle2 class="w-8 h-8 text-emerald-400" aria-hidden="true" />
      </div>
      <h2 class="text-xl font-bold text-white mb-2">Password updated</h2>
      <p class="text-slate-400 text-sm mb-6">
        Your password has been reset successfully. You can now sign in with your new credentials.
      </p>
      <router-link
        to="/login"
        class="px-6 py-2.5 bg-gradient-to-r from-indigo-500 to-purple-600 hover:from-indigo-400 hover:to-purple-500 text-white rounded-xl transition-all inline-block font-semibold shadow-lg"
      >
        Sign in now
      </router-link>
    </div>

    <form v-else class="space-y-4 md:space-y-5" @submit.prevent="handleSubmit" novalidate>
      <div v-if="!hasTokenFromUrl">
        <label for="reset-token" class="block text-sm font-medium text-slate-300 mb-1">Reset Token</label>
        <div class="relative">
          <input
            id="reset-token"
            v-model="token"
            @blur="touched.token = true"
            type="text"
            autocomplete="off"
            placeholder="Paste your reset token"
            :aria-invalid="Boolean(touched.token && errors.token)"
            :disabled="isLoading"
            class="w-full px-4 py-3 pl-10 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.token && errors.token) ? 'border-rose-500 focus:ring-rose-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <KeyRound class="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-400" aria-hidden="true" />
        </div>
        <p v-if="touched.token && errors.token" class="text-rose-400 text-xs mt-1.5">{{ errors.token }}</p>
      </div>

      <div>
        <label for="new-password" class="block text-sm font-medium text-slate-300 mb-1">New Password</label>
        <div class="relative">
          <input
            id="new-password"
            v-model="newPassword"
            @focus="touched.newPassword = true"
            :type="showPassword ? 'text' : 'password'"
            autocomplete="new-password"
            placeholder="••••••••"
            :aria-invalid="Boolean(touched.newPassword && errors.newPassword)"
            :disabled="isLoading"
            @keyup="checkCapsLock"
            class="w-full px-4 py-3 pr-10 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.newPassword && errors.newPassword) ? 'border-amber-500/50 focus:ring-amber-500' : (touched.newPassword && !errors.newPassword) ? 'border-emerald-500/50 focus:ring-emerald-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <button
            type="button"
            @click="showPassword = !showPassword"
            :aria-pressed="showPassword"
            aria-label="Toggle password visibility"
            class="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white transition-colors cursor-pointer"
          >
            <EyeOff v-if="showPassword" class="w-4 h-4" aria-hidden="true" />
            <Eye v-else class="w-4 h-4" aria-hidden="true" />
          </button>
        </div>

        <div v-if="touched.newPassword || newPassword" class="mt-3">
          <div class="flex gap-1 mb-2">
            <div
              v-for="i in 4"
              :key="i"
              class="h-1 w-full rounded-full transition-colors duration-500"
              :class="i <= passwordStrength ? strengthColor : 'bg-white/10'"
            />
          </div>
          <ul class="space-y-1.5 mt-2">
            <li
              v-for="(rule, index) in passwordRules"
              :key="index"
              class="text-[11px] flex items-center transition-colors duration-300"
              :class="rule.met ? 'text-emerald-400' : 'text-slate-500'"
            >
              <Check v-if="rule.met" class="w-3.5 h-3.5 mr-2" aria-hidden="true" />
              <Circle v-else class="w-3 h-3 mr-2.5 opacity-40" aria-hidden="true" />
              {{ rule.label }}
            </li>
          </ul>
        </div>
      </div>

      <div>
        <label for="confirm-new-password" class="block text-sm font-medium text-slate-300 mb-1">Confirm New Password</label>
        <div class="relative">
          <input
            id="confirm-new-password"
            v-model="confirmPassword"
            @blur="touched.confirmPassword = true"
            :type="showConfirmPassword ? 'text' : 'password'"
            autocomplete="new-password"
            placeholder="••••••••"
            :aria-invalid="Boolean(touched.confirmPassword && errors.confirmPassword)"
            :disabled="isLoading"
            @keyup="checkCapsLock"
            class="w-full px-4 py-3 pr-10 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.confirmPassword && errors.confirmPassword) ? 'border-rose-500 focus:ring-rose-500' : (touched.confirmPassword && !errors.confirmPassword && confirmPassword) ? 'border-emerald-500/50 focus:ring-emerald-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <button
            type="button"
            @click="showConfirmPassword = !showConfirmPassword"
            :aria-pressed="showConfirmPassword"
            aria-label="Toggle confirm password visibility"
            class="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white transition-colors cursor-pointer"
          >
            <EyeOff v-if="showConfirmPassword" class="w-4 h-4" aria-hidden="true" />
            <Eye v-else class="w-4 h-4" aria-hidden="true" />
          </button>
        </div>
        <p v-if="touched.confirmPassword && errors.confirmPassword" class="text-rose-400 text-xs mt-1.5">
          {{ errors.confirmPassword }}
        </p>
      </div>

      <p v-if="capsLockOn" class="text-amber-400 text-xs flex items-center mt-1">
        <AlertTriangle class="w-3.5 h-3.5 mr-1.5" aria-hidden="true" /> Caps Lock is ON
      </p>

      <div
        v-if="serverError"
        role="alert"
        class="p-3 rounded-xl bg-rose-500/10 border border-rose-500/20 flex items-start gap-2"
      >
        <AlertTriangle class="w-5 h-5 text-rose-400 shrink-0 mt-0.5" aria-hidden="true" />
        <p class="text-sm text-rose-300">{{ serverError }}</p>
      </div>

      <button
        type="submit"
        :disabled="isLoading"
        class="w-full flex items-center justify-center py-3 mt-4 bg-gradient-to-r from-indigo-500 to-purple-600 hover:from-indigo-400 hover:to-purple-500 text-white font-semibold rounded-xl shadow-lg hover:shadow-indigo-500/25 transition-all duration-300 ease-out hover:-translate-y-0.5 disabled:opacity-70 disabled:hover:translate-y-0 disabled:cursor-not-allowed cursor-pointer"
      >
        <Loader2 v-if="isLoading" class="w-5 h-5 mr-2 animate-spin" aria-hidden="true" />
        {{ isLoading ? 'Updating password...' : 'Update Password' }}
      </button>
    </form>

    <div v-if="!isResetSuccess" class="text-center mt-6">
      <router-link to="/login" class="text-indigo-400 hover:text-indigo-300 text-sm font-medium transition-colors">
        &larr; Back to Login
      </router-link>
    </div>
  </div>
</template>