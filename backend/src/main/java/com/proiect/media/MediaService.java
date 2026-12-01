package com.proiect.media;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@ApplicationScoped
public class MediaService {

    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024; // 10 MB
    private static final long MAX_AUDIO_BYTES = 15L * 1024 * 1024; // 15 MB
    private static final long MAX_FILE_BYTES = 25L * 1024 * 1024;  // 25 MB

    private static final Set<String> IMAGE_MIME_TYPES = Set.of(
        "image/jpeg",
        "image/png",
        "image/webp",
        "image/gif"
    );

    private static final Set<String> AUDIO_MIME_TYPES = Set.of(
        "audio/mpeg",
        "audio/mp4",
        "audio/ogg",
        "audio/webm",
        "audio/wav",
        "audio/x-wav"
    );

    private static final Set<String> FILE_MIME_TYPES = Set.of(
        "application/pdf",
        "text/plain",
        "text/csv",
        "application/json",
        "application/zip",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    );

    @ConfigProperty(name = "app.media.storage-dir", defaultValue = "target/media-uploads")
    String storageDir;

    public record MediaContent(MediaAsset asset, Path filePath) {
    }

    @Transactional
    public MediaAssetDto upload(Long ownerId, FileUpload fileUpload) {
        if (fileUpload == null || fileUpload.uploadedFile() == null) {
            throw new BadRequestException("File part is required.");
        }

        long size = fileUpload.size();
        if (size <= 0) {
            throw new BadRequestException("Uploaded file cannot be empty.");
        }

        String rawContentType = fileUpload.contentType();
        if (rawContentType == null || rawContentType.isBlank()) {
            throw new BadRequestException("Content-Type header is required for uploaded files.");
        }
        String mimeType = normalizeMimeType(rawContentType);
        MediaKind kind = resolveMediaKind(mimeType);
        validateSizeLimit(kind, size);

        String safeOriginalName = sanitizeFileName(fileUpload.fileName());
        String id = UUID.randomUUID().toString();
        String ext = extractSafeExtension(safeOriginalName);
        String storageKey = id + ext;

        Path rootDir = resolveStorageRoot();
        Path targetPath = rootDir.resolve(storageKey).normalize();
        if (!targetPath.startsWith(rootDir)) {
            throw new BadRequestException("Invalid storage path.");
        }

        try {
            Files.createDirectories(rootDir);
            Files.copy(fileUpload.uploadedFile(), targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist uploaded file.", ex);
        }

        MediaAsset asset = new MediaAsset();
        asset.id = id;
        asset.ownerId = ownerId;
        asset.storageKey = storageKey;
        asset.originalFileName = safeOriginalName;
        asset.mimeType = mimeType;
        asset.kind = kind;
        asset.fileSize = size;
        asset.persist();

        return MediaAssetDto.from(asset);
    }

    public MediaContent getMediaContent(String id) {
        if (id == null || id.isBlank()) {
            throw new NotFoundException("Media asset not found.");
        }
        MediaAsset asset = MediaAsset.findById(id.trim());
        if (asset == null) {
            throw new NotFoundException("Media asset not found.");
        }
        Path rootDir = resolveStorageRoot();
        Path filePath = rootDir.resolve(asset.storageKey).normalize();
        if (!filePath.startsWith(rootDir) || !Files.exists(filePath)) {
            throw new NotFoundException("Media file is no longer available.");
        }
        return new MediaContent(asset, filePath);
    }

    @Transactional
    public void delete(Long currentUserId, String id) {
        if (id == null || id.isBlank()) {
            throw new NotFoundException("Media asset not found.");
        }
        MediaAsset asset = MediaAsset.findById(id.trim());
        if (asset == null) {
            throw new NotFoundException("Media asset not found.");
        }
        if (!asset.ownerId.equals(currentUserId)) {
            throw new ForbiddenException("You do not have permission to delete this media asset.");
        }

        Path rootDir = resolveStorageRoot();
        Path filePath = rootDir.resolve(asset.storageKey).normalize();
        asset.delete();

        if (filePath.startsWith(rootDir)) {
            try {
                Files.deleteIfExists(filePath);
            } catch (IOException ignored) {
                // DB record already deleted; log or clean up asynchronously
            }
        }
    }

    private Path resolveStorageRoot() {
        return Paths.get(storageDir).toAbsolutePath().normalize();
    }

    private static String normalizeMimeType(String rawContentType) {
        String base = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        return base;
    }

    private static MediaKind resolveMediaKind(String mimeType) {
        if (IMAGE_MIME_TYPES.contains(mimeType)) {
            return MediaKind.IMAGE;
        }
        if (AUDIO_MIME_TYPES.contains(mimeType)) {
            return MediaKind.AUDIO;
        }
        if (FILE_MIME_TYPES.contains(mimeType)) {
            return MediaKind.FILE;
        }
        throw new BadRequestException("Unsupported media MIME type: " + mimeType);
    }

    private static void validateSizeLimit(MediaKind kind, long size) {
        long maxBytes = switch (kind) {
            case IMAGE -> MAX_IMAGE_BYTES;
            case AUDIO -> MAX_AUDIO_BYTES;
            case FILE -> MAX_FILE_BYTES;
        };
        if (size > maxBytes) {
            long maxMb = maxBytes / (1024 * 1024);
            throw new WebApplicationException(
                Response.status(Response.Status.REQUEST_ENTITY_TOO_LARGE)
                    .entity(Map.of("message", "File exceeds maximum allowed size of " + maxMb + " MB for " + kind + "."))
                    .build()
            );
        }
    }

    private static String sanitizeFileName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "upload.bin";
        }
        String justName = rawName.replace('\\', '/');
        int lastSlash = justName.lastIndexOf('/');
        if (lastSlash >= 0) {
            justName = justName.substring(lastSlash + 1);
        }
        String cleaned = justName.replaceAll("[^A-Za-z0-9._-]", "_").trim();
        if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")) {
            return "upload.bin";
        }
        return cleaned.length() > 200 ? cleaned.substring(0, 200) : cleaned;
    }

    private static String extractSafeExtension(String safeFileName) {
        int dotIdx = safeFileName.lastIndexOf('.');
        if (dotIdx <= 0 || dotIdx == safeFileName.length() - 1) {
            return "";
        }
        String ext = safeFileName.substring(dotIdx).toLowerCase(Locale.ROOT);
        return ext.matches("\\.[a-z0-9]{1,10}") ? ext : "";
    }
}
