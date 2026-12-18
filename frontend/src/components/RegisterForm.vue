<script setup lang="ts">
import { ref, computed } from 'vue';
import {
  Eye,
  EyeOff,
  Loader2,
  AlertTriangle,
  Check,
  Circle,
  Info,
  CheckCircle2,
} from 'lucide-vue-next';
import { getApiErrorMessage, isApiError } from '../services/api';
import { useAuthStore } from '../stores/useAuthStore';

const firstName = ref('');
const lastName = ref('');
const personalEmail = ref('');
const studentEmail = ref('');
const phone = ref('');
const password = ref('');
const confirmPassword = ref('');

const showPassword = ref(false);
const showConfirmPassword = ref(false);
const acceptTerms = ref(false);
const capsLockOn = ref(false);
const isLoading = ref(false);
const serverError = ref('');
const isRegistered = ref(false);

const authStore = useAuthStore();

const touched = ref({
  firstName: false,
  lastName: false,
  personalEmail: false,
  studentEmail: false,
  phone: false,
  password: false,
  confirmPassword: false,
  terms: false,
});

const checkCapsLock = (event: KeyboardEvent) => {
  capsLockOn.value =
    typeof event.getModifierState === 'function'
      ? event.getModifierState('CapsLock')
      : false;
};

const isValidEmail = (emailStr: string) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(emailStr.trim());

const isAcademicEmail = (emailStr: string) => {
  const trimmed = emailStr.trim();
  if (!trimmed) return true;
  if (!isValidEmail(trimmed)) return false;

  const domain = trimmed.split('@')[1].toLowerCase();
  return (
    domain.includes('.edu') ||
    domain.includes('.ac.') ||
    domain.includes('stud') ||
    domain.includes('univ') ||
    domain.endsWith('ubbcluj.ro') ||
    domain.endsWith('utcluj.ro') ||
    domain.endsWith('umfcluj.ro')
  );
};

const passwordRules = computed(() => [
  { label: 'Min. 8 characters', met: password.value.length >= 8 },
  { label: 'One uppercase letter', met: /[A-Z]/.test(password.value) },
  { label: 'One number', met: /[0-9]/.test(password.value) },
  { label: 'One special character', met: /[^A-Za-z0-9]/.test(password.value) },
]);

const passwordStrength = computed(() => passwordRules.value.filter((rule) => rule.met).length);

const strengthColor = computed(() => {
  if (passwordStrength.value <= 1) return 'bg-rose-500';
  if (passwordStrength.value === 2) return 'bg-amber-500';
  if (passwordStrength.value === 3) return 'bg-blue-400';
  return 'bg-emerald-500';
});

const errors = computed(() => {
  const errs = {
    firstName: '',
    lastName: '',
    personalEmail: '',
    studentEmail: '',
    phone: '',
    password: '',
    confirmPassword: '',
    terms: '',
  };

  if (!firstName.value.trim()) errs.firstName = 'First name is required';
  if (!lastName.value.trim()) errs.lastName = 'Last name is required';

  if (!personalEmail.value.trim()) {
    errs.personalEmail = 'Personal email is required';
  } else if (!isValidEmail(personalEmail.value)) {
    errs.personalEmail = 'Please enter a valid email address';
  }

  if (studentEmail.value.trim() && !isAcademicEmail(studentEmail.value)) {
    errs.studentEmail = 'Must be a valid university email (.edu, stud.*, ubbcluj.ro, etc.)';
  }

  if (phone.value.trim() && !/^\+?[0-9\s\-()]{7,15}$/.test(phone.value.trim())) {
    errs.phone = 'Please enter a valid phone number';
  }

  if (!password.value || passwordStrength.value < 4) {
    errs.password = 'Password does not meet all requirements';
  }

  if (!confirmPassword.value || confirmPassword.value !== password.value) {
    errs.confirmPassword = 'Passwords do not match';
  }

  if (!acceptTerms.value) {
    errs.terms = 'You must accept the terms';
  }

  return errs;
});

const handleRegister = async () => {
  (Object.keys(touched.value) as Array<keyof typeof touched.value>).forEach((key) => {
    touched.value[key] = true;
  });

  const hasErrors = Object.values(errors.value).some((error) => error !== '');
  if (hasErrors || isLoading.value) return;

  isLoading.value = true;
  serverError.value = '';

  try {
    await authStore.register({
      username: null,
      firstName: firstName.value.trim(),
      lastName: lastName.value.trim(),
      email: personalEmail.value.trim(),
      studentEmail: studentEmail.value.trim() || null,
      phone: phone.value.trim() || null,
      password: password.value,
    });

    isRegistered.value = true;
  } catch (error) {
    console.error('Registration failed:', error);
    if (isApiError(error) && error.status === 409) {
      serverError.value = getApiErrorMessage(error, 'An account with this email already exists.');
    } else {
      serverError.value = getApiErrorMessage(
        error,
        'Something went wrong. Please try again later.'
      );
    }
  } finally {
    isLoading.value = false;
  }
};
</script>

<template>
  <div class="relative z-10 w-full max-w-[90%] md:max-w-lg p-6 md:p-10 backdrop-blur-xl bg-white/5 border border-white/10 rounded-3xl shadow-[0_8px_32px_0_rgba(0,0,0,0.37)]">
    <div class="text-center mb-8">
      <h1 class="text-3xl md:text-4xl font-black text-transparent bg-clip-text bg-gradient-to-r from-indigo-400 via-rose-400 to-emerald-400 bg-[length:200%_auto] animate-gradient tracking-widest drop-shadow-[0_0_20px_rgba(255,255,255,0.1)] pb-1 ml-2">
        Vibe Check
      </h1>
      <p class="text-slate-400 mt-2 text-[10px] md:text-xs font-bold tracking-[0.2em] uppercase">
        Create your account
      </p>
    </div>

    <div v-if="isRegistered" class="text-center py-8">
      <div class="w-16 h-16 bg-emerald-500/20 rounded-full flex items-center justify-center mx-auto mb-6">
        <CheckCircle2 class="w-8 h-8 text-emerald-400" aria-hidden="true" />
      </div>
      <h2 class="text-2xl font-bold text-white mb-2">You're all set!</h2>
      <p class="text-slate-400 text-sm mb-6">
        Your Cliq account for <span class="text-white font-medium">{{ personalEmail.trim() }}</span> has been created. Sign in to start exploring.
      </p>
      <router-link
        :to="{ name: 'login', query: { email: personalEmail.trim() } }"
        class="px-6 py-2.5 bg-gradient-to-r from-emerald-500 to-indigo-600 hover:from-emerald-400 hover:to-indigo-500 text-white rounded-xl transition-all inline-block font-semibold shadow-lg"
      >
        Continue to Login
      </router-link>
    </div>

    <form v-else class="space-y-4 md:space-y-5" @submit.prevent="handleRegister" novalidate>
      <div class="grid grid-cols-1 md:grid-cols-2 gap-4 md:gap-5">
        <div>
          <label for="firstName" class="block text-sm font-medium text-slate-300 mb-1">First Name</label>
          <input
            id="firstName"
            v-model="firstName"
            @blur="touched.firstName = true"
            type="text"
            autocomplete="given-name"
            placeholder="John"
            :aria-invalid="Boolean(touched.firstName && errors.firstName)"
            :disabled="isLoading"
            class="w-full px-4 py-3 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.firstName && errors.firstName) ? 'border-rose-500 focus:ring-rose-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <p v-if="touched.firstName && errors.firstName" class="text-rose-400 text-xs mt-1.5">{{ errors.firstName }}</p>
        </div>

        <div>
          <label for="lastName" class="block text-sm font-medium text-slate-300 mb-1">Last Name</label>
          <input
            id="lastName"
            v-model="lastName"
            @blur="touched.lastName = true"
            type="text"
            autocomplete="family-name"
            placeholder="Doe"
            :aria-invalid="Boolean(touched.lastName && errors.lastName)"
            :disabled="isLoading"
            class="w-full px-4 py-3 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.lastName && errors.lastName) ? 'border-rose-500 focus:ring-rose-500' : 'border-white/5 focus:ring-indigo-500'"
          />
          <p v-if="touched.lastName && errors.lastName" class="text-rose-400 text-xs mt-1.5">{{ errors.lastName }}</p>
        </div>
      </div>

      <div>
        <label for="personalEmail" class="block text-sm font-medium text-slate-300 mb-1">Personal Email</label>
        <input
          id="personalEmail"
          v-model="personalEmail"
          @blur="touched.personalEmail = true"
          type="email"
          autocomplete="email"
          placeholder="e.g., john.doe@gmail.com"
          :aria-invalid="Boolean(touched.personalEmail && errors.personalEmail)"
          :disabled="isLoading"
          class="w-full px-4 py-3 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
          :class="(touched.personalEmail && errors.personalEmail) ? 'border-rose-500 focus:ring-rose-500' : (touched.personalEmail && !errors.personalEmail) ? 'border-emerald-500/50 focus:ring-emerald-500' : 'border-white/5 focus:ring-indigo-500'"
        />
        <p v-if="touched.personalEmail && errors.personalEmail" class="text-rose-400 text-xs mt-1.5">{{ errors.personalEmail }}</p>
      </div>

      <div>
        <label for="studentEmail" class="flex items-center text-sm font-medium text-slate-300 mb-1">
          Student Email <span class="text-slate-500 font-normal ml-1">(Optional)</span>
        </label>
        <input
          id="studentEmail"
          v-model="studentEmail"
          @blur="touched.studentEmail = true"
          type="email"
          placeholder="e.g., name@stud.ubbcluj.ro"
          :aria-invalid="Boolean(touched.studentEmail && errors.studentEmail)"
          :disabled="isLoading"
          class="w-full px-4 py-3 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
          :class="(touched.studentEmail && errors.studentEmail) ? 'border-rose-500 focus:ring-rose-500' : (touched.studentEmail && !errors.studentEmail && studentEmail.trim()) ? 'border-emerald-500/50 focus:ring-emerald-500' : 'border-white/5 focus:ring-indigo-500'"
        />
        <div class="flex items-start mt-2">
          <Info class="w-4 h-4 text-indigo-400 mr-1.5 shrink-0 mt-0.5" aria-hidden="true" />
          <p class="text-xs text-slate-400">
            Providing a university email unlocks verified student status across PRO, SOCIAL, and DATE.
          </p>
        </div>
        <p v-if="touched.studentEmail && errors.studentEmail" class="text-rose-400 text-xs mt-1.5">{{ errors.studentEmail }}</p>
      </div>

      <div>
        <label for="phone" class="block text-sm font-medium text-slate-300 mb-1">
          Phone Number <span class="text-slate-500 font-normal">(Optional)</span>
        </label>
        <input
          id="phone"
          v-model="phone"
          @blur="touched.phone = true"
          type="tel"
          autocomplete="tel"
          placeholder="+40 700 000 000"
          :aria-invalid="Boolean(touched.phone && errors.phone)"
          :disabled="isLoading"
          class="w-full px-4 py-3 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
          :class="(touched.phone && errors.phone) ? 'border-rose-500 focus:ring-rose-500' : 'border-white/5 focus:ring-indigo-500'"
        />
        <p v-if="touched.phone && errors.phone" class="text-rose-400 text-xs mt-1.5">{{ errors.phone }}</p>
      </div>

      <div>
        <label for="password" class="block text-sm font-medium text-slate-300 mb-1">Password</label>
        <div class="relative">
          <input
            id="password"
            v-model="password"
            @focus="touched.password = true"
            :type="showPassword ? 'text' : 'password'"
            autocomplete="new-password"
            placeholder="••••••••"
            :aria-invalid="Boolean(touched.password && errors.password)"
            :disabled="isLoading"
            @keyup="checkCapsLock"
            class="w-full px-4 py-3 pr-10 bg-black/20 border rounded-xl text-white placeholder-slate-500 focus:outline-none focus:ring-2 transition-all disabled:opacity-50"
            :class="(touched.password && errors.password) ? 'border-amber-500/50 focus:ring-amber-500' : (touched.password && !errors.password) ? 'border-emerald-500/50 focus:ring-emerald-500' : 'border-white/5 focus:ring-indigo-500'"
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

        <div v-if="touched.password || password" class="mt-3">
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
        <label for="confirmPassword" class="block text-sm font-medium text-slate-300 mb-1">Confirm Password</label>
        <div class="relative">
          <input
            id="confirmPassword"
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

      <transition
        enter-active-class="transition ease-out duration-200"
        enter-from-class="opacity-0 -translate-y-1"
        enter-to-class="opacity-100 translate-y-0"
        leave-active-class="transition ease-in duration-150"
        leave-from-class="opacity-100 translate-y-0"
        leave-to-class="opacity-0 -translate-y-1"
      >
        <p v-if="capsLockOn" class="text-amber-400 text-xs flex items-center mt-1">
          <AlertTriangle class="w-3.5 h-3.5 mr-1.5" aria-hidden="true" /> Caps Lock is ON
        </p>
      </transition>

      <div class="flex flex-col mt-2">
        <label class="flex items-start text-xs md:text-sm text-slate-400 hover:text-slate-300 cursor-pointer transition-colors group relative">
          <input
            type="checkbox"
            v-model="acceptTerms"
            @change="touched.terms = true"
            :disabled="isLoading"
            class="sr-only peer"
          />
          <div
            class="mr-2.5 mt-0.5 w-4.5 h-4.5 rounded flex shrink-0 items-center justify-center border transition-all duration-200 ease-in-out
                   peer-focus-visible:ring-2 peer-focus-visible:ring-indigo-500 peer-focus-visible:ring-offset-2 peer-focus-visible:ring-offset-slate-900
                   bg-black/20 border-white/10 group-hover:border-white/30
                   peer-checked:bg-indigo-500 peer-checked:border-indigo-500"
            :class="(touched.terms && errors.terms) ? 'border-rose-500' : ''"
          >
            <Check
              class="w-3.5 h-3.5 text-white stroke-[3] transition-transform duration-200 ease-out"
              :class="acceptTerms ? 'scale-100 opacity-100' : 'scale-50 opacity-0'"
              aria-hidden="true"
            />
          </div>
          <span>
            I agree to the
            <router-link
              to="/terms"
              target="_blank"
              rel="noopener noreferrer"
              class="text-indigo-400 hover:text-indigo-300 underline underline-offset-2 mx-1"
              @click.stop
            >
              Terms of Service
            </router-link>
            and
            <router-link
              to="/privacy"
              target="_blank"
              rel="noopener noreferrer"
              class="text-indigo-400 hover:text-indigo-300 underline underline-offset-2 ml-1"
              @click.stop
            >
              Privacy Policy
            </router-link>
          </span>
        </label>
        <p v-if="touched.terms && errors.terms" class="text-rose-400 text-xs mt-1.5 ml-7">
          {{ errors.terms }}
        </p>
      </div>

      <transition
        enter-active-class="transition ease-out duration-300"
        enter-from-class="opacity-0 -translate-y-2"
        enter-to-class="opacity-100 translate-y-0"
        leave-active-class="transition ease-in duration-200"
        leave-from-class="opacity-100 translate-y-0"
        leave-to-class="opacity-0 -translate-y-2"
      >
        <div
          v-if="serverError"
          role="alert"
          class="p-3 mt-4 rounded-xl bg-rose-500/10 border border-rose-500/20 flex items-start"
        >
          <AlertTriangle class="w-5 h-5 text-rose-400 mr-2 shrink-0 mt-0.5" aria-hidden="true" />
          <p class="text-sm text-rose-400">{{ serverError }}</p>
        </div>
      </transition>

      <button
        type="submit"
        :disabled="isLoading"
        class="w-full flex items-center justify-center py-3 mt-6 bg-gradient-to-r from-emerald-500 to-indigo-600 hover:from-emerald-400 hover:to-indigo-500 text-white font-semibold rounded-xl shadow-lg hover:shadow-emerald-500/25 transition-all duration-300 ease-out hover:-translate-y-0.5 disabled:opacity-70 disabled:hover:translate-y-0 disabled:cursor-not-allowed cursor-pointer"
      >
        <Loader2 v-if="isLoading" class="w-5 h-5 mr-2 animate-spin" aria-hidden="true" />
        {{ isLoading ? 'Creating account...' : 'Join Cliq' }}
      </button>
    </form>

    <p v-if="!isRegistered" class="text-center text-xs md:text-sm text-slate-400 mt-6">
      Already have an account?
      <router-link to="/login" class="text-emerald-400 hover:text-emerald-300 font-medium transition-colors">
        Sign in here
      </router-link>
    </p>
  </div>
</template>

<style scoped>
@keyframes text-gradient {
  0% { background-position: 0% 50%; }
  50% { background-position: 100% 50%; }
  100% { background-position: 0% 50%; }
}
.animate-gradient {
  animation: text-gradient 8s ease infinite;
}
</style>