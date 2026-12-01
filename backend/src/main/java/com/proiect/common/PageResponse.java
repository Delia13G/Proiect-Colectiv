package com.proiect.common;

import java.util.List;

public record PageResponse<T>(
    List<T> items,
    int page,
    int size,
    long totalItems,
    int totalPages,
    boolean hasNext
) {
    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalItems) {
        int safeSize = Math.max(1, size);
        int totalPages = (int) Math.ceil((double) totalItems / safeSize);
        boolean hasNext = (page + 1) < totalPages;
        return new PageResponse<>(items, page, safeSize, totalItems, totalPages, hasNext);
    }
}
