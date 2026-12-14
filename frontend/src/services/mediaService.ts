import api from './api';

export type MediaKind = 'IMAGE' | 'AUDIO' | 'FILE';

export interface MediaAssetDto {
  id: string;
  url: string;
  fileName: string;
  fileSize: number;
  mimeType: string;
  kind: MediaKind;
  createdAt: string;
}

export const extractMediaAssetId = (url: string | null | undefined): string | null => {
  if (!url) return null;
  const match = /\/api\/media\/([0-9a-fA-F-]{36})(?:[?#].*)?$/.exec(url.trim());
  return match?.[1] ?? null;
};

export const mediaService = {
  async upload(file: File | Blob, fileName?: string): Promise<MediaAssetDto> {
    const formData = new FormData();
    if (file instanceof File) {
      formData.append('file', file, fileName ?? file.name);
    } else {
      formData.append('file', file, fileName ?? 'upload.bin');
    }

    const { data } = await api.post<MediaAssetDto>('/api/media/upload', formData);
    return data;
  },

  async remove(mediaId: string): Promise<void> {
    await api.delete(`/api/media/${encodeURIComponent(mediaId)}`);
  },
};