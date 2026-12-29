package com.dswan.mtg.client;

import com.dswan.mtg.domain.entity.AuthRequestDto;
import com.dswan.mtg.domain.entity.UserSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class UserApiClient {

    private static final ParameterizedTypeReference<List<UserSummaryDto>> USER_LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final MtgDataClientSupport support;

    public List<UserSummaryDto> listUsers() {
        List<UserSummaryDto> result = support.client().get()
                .uri(support.buildUri("/api/v1/users"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(USER_LIST_TYPE);
        return result == null ? List.of() : result;
    }

    public void register(AuthRequestDto request) {
        support.client().post()
                .uri(support.buildUri("/api/v1/users/register"))
                .headers(support::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

    public void promoteUser(String username) {
        String encodedUsername = MtgDataClientSupport.encodePathSegment(username);
        support.client().post()
                .uri(support.buildUri("/api/v1/users/" + encodedUsername + "/promote"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .toBodilessEntity();
    }
}
