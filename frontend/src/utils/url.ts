// frontend/src/utils/url.ts
export interface SanitizeUrlOptions {
  allowBlob?: boolean;
  allowRelative?: boolean;
}

/**
 * Permite strict URL-uri http(s), și opțional blob: sau căi relative (/...),
 * blocând scheme periculoase (javascript:, data:, vbscript:) și protocol-relative (//).
 */
export const sanitizeSafeUrl = (
  raw: string | null | undefined,
  options: SanitizeUrlOptions = {}
): string | null => {
  const trimmed = raw?.trim();
  if (!trimmed || /[\u0000-\u001F\u007F]/.test(trimmed)) return null;

  if (options.allowRelative && trimmed.startsWith('/') && !trimmed.startsWith('//')) {
    return trimmed;
  }

  try {
    const parsed = new URL(trimmed);
    const protocol = parsed.protocol.toLowerCase();
    if (protocol === 'https:' || protocol === 'http:') return parsed.href;
    if (options.allowBlob && protocol === 'blob:') return trimmed;
    return null;
  } catch {
    return null;
  }
};