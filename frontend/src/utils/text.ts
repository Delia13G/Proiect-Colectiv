export interface HighlightSegment {
  text: string;
  match: boolean;
}

export const collapseWhitespace = (value: string): string =>
  value.replace(/\s+/g, ' ').trim();

export const foldText = (input: string): string =>
  input
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();

export const splitHighlightedParts = (
  text: string,
  foldedQuery: string
): HighlightSegment[] => {
  if (!text) return [];
  if (!foldedQuery) return [{ text, match: false }];

  let folded = '';
  const charMap: Array<{ start: number; end: number }> = [];

  for (let i = 0; i < text.length; ) {
    const codePoint = text.codePointAt(i);
    const step = codePoint !== undefined && codePoint > 0xffff ? 2 : 1;
    const rawChar = text.slice(i, i + step);
    const foldedChar = foldText(rawChar);

    for (let k = 0; k < foldedChar.length; k++) {
      folded += foldedChar[k];
      charMap.push({ start: i, end: i + step });
    }
    i += step;
  }

  const segments: HighlightSegment[] = [];
  let cursor = 0;
  let searchFrom = 0;

  while (searchFrom < folded.length) {
    const idx = folded.indexOf(foldedQuery, searchFrom);
    if (idx === -1) break;

    const firstMap = charMap[idx];
    const lastMap = charMap[idx + foldedQuery.length - 1];
    if (!firstMap || !lastMap) break;

    if (firstMap.start > cursor) {
      segments.push({ text: text.slice(cursor, firstMap.start), match: false });
    }
    segments.push({ text: text.slice(firstMap.start, lastMap.end), match: true });
    cursor = lastMap.end;
    searchFrom = idx + foldedQuery.length;
  }

  if (cursor < text.length) {
    segments.push({ text: text.slice(cursor), match: false });
  }

  return segments.length > 0 ? segments : [{ text, match: false }];
};