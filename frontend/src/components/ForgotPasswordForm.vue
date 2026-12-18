<script setup lang="ts">
import { ref } from 'vue';
import { Loader2, Mail, CheckCircle2, AlertCircle } from 'lucide-vue-next';
import { authService } from '../services/authService';
import { getApiErrorMessage } from '../services/api';

const email = ref('');
const isLoading = ref(false);
const emailError = ref('');
const statusMessage = ref('');
const statusType = ref<'success' | 'error' | null>(null);

const validateEmail = () => {
  const trimmed = email.value.trim();
  if (!trimmed) {
    emailError.value = 'Email is required';
    return false;
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
    emailError.value = 'Please enter a valid email address';
    return false;
  }
  emailError.value = '';
  return true;
};

const handleReset = async () => {
  if (!validateEmail() || isLoading.value) return;

  isLoading.value = true;
  statusMessage.value = '';
  statusType.value = null;

  try {
    await authService.forgotPassword(email.value.trim());
    statusType.value = 'success';
    statusMessage.value = 'If an account with that email exists, a reset link has been sent.';
  } catch (error) {
    console.error('Password reset request failed:', error);
    statusType.value = 'error';
    statusMessage.value = getApiErrorMessage(
      error,
      'An error occurred while attempting to send the reset link.'
    );
  } finally {
    isLoading.value = false;
  }
};
</script>

<template>
  <div class="relative z-10 w-full max-w-[90%] md:max-w-md p-6 md:p-10 backdrop-blur-xl bg-white/5 border border-white/10 rounded-3xl shadow-[0_8px_32px_0_rgba(0,0,0,0.37)]">
    <div class="text-center mb-8 md:mb-10">
      <h1 class="text-3xl md:text-4xl font-black text-transparent bg-clip-text bg-gradient-to-r from-indigo-400 via-rose-400 to-emerald-400 pb-1">
        Reset Password
      </h1>
      <p class="text-slate-400 mt-2 text-xs md:text-sm">
        Enter your email to receive a reset link.
      </p>
    </div>

    <div
      v-if="statusMessage"
      :role="statusType === 'error' ? 'alert' : 'status'"
      class="mb-6 p-3 rounded-xl border flex items-start gap-2.5 text-sm"
      :class="
        statusType === 'error'
          ? 'bg-rose-500/10 border-rose-500/20 text-rose-300'
          : 'bg-emerald-500/10 border-emerald-500/20 text-emerald-300'
      "
    >
      <AlertCircle v-if="statusType === 'error'" class="w-5 h-5 shrink-0 mt-0.5 text-rose-400" aria-hidden="true" />
      <CheckCircle2 v-else class="w-5 h-5 shrink-0 mt-0.5 text-emerald-400" aria-hidden="true" />
      <span>{{ statusMessage }}</span>
    </div>

    <form class="space-y-4 md:space-y-5" @submit.prevent="handleReset" novalidate>
      <div>
        <label for="reset-email" class="block text-sm font-medium text-slate-300 mb-1">Email Address</label>
        <div class="relative">
          <input
            id="reset-email"
            v-model="email"
            type="email"
            autocomplete="email"
            placeholder="e.g., andrei@example.com"
            :aria-invalid="!!emailError"
            :disabled="isLoading"
            class="w-full px-4 py-3 pl-10 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="emailError ? 'border-rose-500 focus:ring-rose-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <Mail class="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-400" aria-hidden="true" />
        </div>
        <p v-if="emailError" class="text-rose-400 text-xs mt-1.5">{{ emailError }}</p>
      </div>

      <button
        type="submit"
        :disabled="isLoading"
        class="w-full flex items-center justify-center py-3 mt-4 bg-gradient-to-r from-indigo-500 to-purple-600 hover:from-indigo-400 hover:to-purple-500 text-white font-semibold rounded-xl shadow-lg hover:shadow-indigo-500/25 transition-all duration-300 ease-out hover:-translate-y-0.5 disabled:opacity-70 disabled:hover:translate-y-0 disabled:cursor-not-allowed cursor-pointer"
      >
        <Loader2 v-if="isLoading" class="w-5 h-5 mr-2 animate-spin" aria-hidden="true" />
        {{ isLoading ? 'Sending...' : 'Send Reset Link' }}
      </button>
    </form>

    <div class="text-center mt-6 space-y-2">
      <p>
        <router-link to="/reset-password" class="text-slate-400 hover:text-slate-200 text-xs transition-colors">
          Already have a reset token?
        </router-link>
      </p>
      <p>
        <router-link to="/login" class="text-indigo-400 hover:text-indigo-300 text-sm font-medium transition-colors">
          &larr; Back to Login
        </router-link>
      </p>
    </div>
  </div>
</template>