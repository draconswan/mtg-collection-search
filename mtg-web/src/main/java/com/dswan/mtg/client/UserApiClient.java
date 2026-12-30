package com.dswan.mtg.client;

import com.dswan.mtg.domain.entity.AuthRequestDto;
import com.dswan.mtg.domain.entity.UserSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class UserApiClient {

    private static final ParameterizedTypeReference<List<UserSummaryDto>> USER_LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final MtgDataClientSupport support;

    public List<UserSummaryDto> listUsers() {
        return support.getList("/api/v1/users", USER_LIST_TYPE);
    }

    public void register(AuthRequestDto request) {
        support.postJson("/api/v1/users/register", request);
    }

    public void promoteUser(String username) {
        support.post("/api/v1/users/" + MtgDataClientSupport.encodeComponent(username) + "/promote");
    }
}
