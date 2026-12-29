package com.dswan.mtg.domain.entity;

import java.util.List;

public record UserSummaryDto(
        Long id,
        String username,
        String email,
        List<String> roles
) {}
