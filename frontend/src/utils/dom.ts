const parseLockCount = (raw?: string): number => {
  const num = Number(raw ?? '0');
  return Number.isFinite(num) && num > 0 ? Math.floor(num) : 0;
};

export const acquireScrollLock = (): void => {
  if (typeof document === 'undefined') return;
  const body = document.body;
  const count = parseLockCount(body.dataset.scrollLockCount);
  if (count === 0) {
    body.dataset.scrollLockPrevOverflow = body.style.overflow;
    body.style.overflow = 'hidden';
  }
  body.dataset.scrollLockCount = String(count + 1);
};

export const releaseScrollLock = (): void => {
  if (typeof document === 'undefined') return;
  const body = document.body;
  const count = Math.max(0, parseLockCount(body.dataset.scrollLockCount) - 1);
  if (count === 0) {
    body.style.overflow = body.dataset.scrollLockPrevOverflow ?? '';
    delete body.dataset.scrollLockCount;
    delete body.dataset.scrollLockPrevOverflow;
  } else {
    body.dataset.scrollLockCount = String(count);
  }
};

export const prefersReducedMotion = (): boolean =>
  typeof window !== 'undefined' &&
  typeof window.matchMedia === 'function' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches;

export const getSafeScrollBehavior = (
  preferred: ScrollBehavior = 'smooth'
): ScrollBehavior =>
  preferred === 'smooth' && prefersReducedMotion() ? 'auto' : preferred;

export const copyTextToClipboard = async (
  text: string,
  vibrateMs = 0
): Promise<boolean> => {
  try {
    if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
    } else if (typeof document !== 'undefined') {
      const temp = document.createElement('textarea');
      temp.value = text;
      temp.setAttribute('readonly', '');
      temp.style.position = 'fixed';
      temp.style.opacity = '0';
      document.body.appendChild(temp);
      temp.select();
      const copied = document.execCommand('copy');
      document.body.removeChild(temp);
      if (!copied) return false;
    } else {
      return false;
    }

    if (
      vibrateMs > 0 &&
      typeof navigator !== 'undefined' &&
      typeof navigator.vibrate === 'function'
    ) {
      navigator.vibrate(vibrateMs);
    }
    return true;
  } catch {
    return false;
  }
};