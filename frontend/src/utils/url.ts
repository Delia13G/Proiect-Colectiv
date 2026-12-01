export interface SanitizeUrlOptions {
  allowBlob?: boolean;
  allowRelative?: boolean;
  allowMailto?: boolean;
}

export const sanitizeSafeUrl = (
  raw: string | null | undefined,
  options: SanitizeUrlOptions = {}
): string | null => {
  const trimmed = raw?.trim();
  if (!trimmed || /[\u0000-\u001F\u007F]/.test(trimmed)) return null;

  if (
    options.allowRelative &&
    trimmed.startsWith('/') &&
    !trimmed.startsWith('//') &&
    !trimmed.startsWith('/\\')
  ) {
    return trimmed;
  }

  try {
    const parsed = new URL(trimmed);
    const protocol = parsed.protocol.toLowerCase();
    if (protocol === 'https:' || protocol === 'http:') return parsed.href;
    if (options.allowMailto && protocol === 'mailto:') return parsed.href;
    if (options.allowBlob && protocol === 'blob:' && !/\s/.test(trimmed)) {
      return parsed.href;
    }
    return null;
  } catch {
    return null;
  }
};

export const splitTrailingUrlPunctuation = (
  rawUrl: string
): { url: string; trailing: string } => {
  let url = rawUrl;
  let trailing = '';

  while (url.length > 0) {
    const lastChar = url[url.length - 1];
    if (!lastChar) break;

    if (/[.,;:!?"'`<>]/.test(lastChar)) {
      trailing = lastChar + trailing;
      url = url.slice(0, -1);
      continue;
    }

    if (lastChar === ')' || lastChar === ']' || lastChar === '}') {
      const openChar = lastChar === ')' ? '(' : lastChar === ']' ? '[' : '{';
      const opens = url.split(openChar).length - 1;
      const closes = url.split(lastChar).length - 1;
      if (closes > opens) {
        trailing = lastChar + trailing;
        url = url.slice(0, -1);
        continue;
      }
    }

    break;
  }

  return { url, trailing };
};

export const trimTrailingUrlPunctuation = (rawUrl: string): string =>
  splitTrailingUrlPunctuation(rawUrl).url;