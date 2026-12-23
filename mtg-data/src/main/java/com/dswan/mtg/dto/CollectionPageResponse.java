package com.dswan.mtg.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record CollectionPageResponse<T>(
        List<T> content,
        int number,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        int numberOfElements
) {
    public static <T> CollectionPageResponse<T> from(Page<T> page) {
        return new CollectionPageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.getNumberOfElements()
        );
    }
}