package com.dswan.mtg.client;

import com.dswan.mtg.config.MTGProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class MtgDataClientSupport {

    private final MTGProperties mtgProperties;
    private final RestClient restClient;

    public MtgDataClientSupport(MTGProperties mtgProperties) {
        this.mtgProperties = mtgProperties;
        this.restClient = RestClient.builder()
                .requestFactory(new HttpComponentsClientHttpRequestFactory())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public <T> T get(String path, Class<T> responseType) {
        return restClient.get()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .body(responseType);
    }

    public <T> T get(String path, Map<String, List<String>> queryParams, Class<T> responseType) {
        return restClient.get()
                .uri(buildUri(path, queryParams))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .body(responseType);
    }

    public <T> List<T> getList(String path, ParameterizedTypeReference<List<T>> responseType) {
        List<T> result = restClient.get()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .body(responseType);
        return result == null ? List.of() : result;
    }

    public <T> List<T> getList(String path,
                               Map<String, List<String>> queryParams,
                               ParameterizedTypeReference<List<T>> responseType) {
        List<T> result = restClient.get()
                .uri(buildUri(path, queryParams))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .body(responseType);
        return result == null ? List.of() : result;
    }

    public <T> T postJson(String path, Object body, Class<T> responseType) {
        return restClient.post()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(responseType);
    }

    public <T> List<T> postJsonForList(String path,
                                       Object body,
                                       ParameterizedTypeReference<List<T>> responseType) {
        List<T> result = restClient.post()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(responseType);
        return result == null ? List.of() : result;
    }

    public void postJson(String path, Object body) {
        restClient.post()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    public void post(String path) {
        restClient.post()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .toBodilessEntity();
    }

    public void delete(String path) {
        restClient.delete()
                .uri(buildUri(path))
                .headers(this::applyForwardedAuthHeaders)
                .retrieve()
                .toBodilessEntity();
    }

    public URI buildUri(String path) {
        return URI.create(resolveBaseUrl() + path);
    }

    public URI buildUri(String path, Map<String, List<String>> queryParams) {
        StringBuilder url = new StringBuilder(resolveBaseUrl()).append(path);
        List<String> pairs = new ArrayList<>();
        for (var entry : queryParams.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            String encodedKey = encodeComponent(entry.getKey());
            for (String value : entry.getValue()) {
                if (value == null) {
                    continue;
                }
                pairs.add(encodedKey + "=" + encodeComponent(value));
            }
        }
        if (!pairs.isEmpty()) {
            url.append('?').append(String.join("&", pairs));
        }
        return URI.create(url.toString());
    }

    public void applyForwardedAuthHeaders(HttpHeaders headers) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return;
        }
        String cookie = request.getHeader(HttpHeaders.COOKIE);
        if (cookie != null && !cookie.isBlank()) {
            headers.set(HttpHeaders.COOKIE, cookie);
        }
        Object csrfAttr = request.getAttribute(CsrfToken.class.getName());
        if (csrfAttr instanceof CsrfToken csrfToken) {
            headers.set(csrfToken.getHeaderName(), csrfToken.getToken());
        }
    }

    private String resolveBaseUrl() {
        String configured = mtgProperties.api() != null ? mtgProperties.api().baseUrl() : null;
        if (configured != null && !configured.isBlank()) {
            return configured.endsWith("/") ? configured.substring(0, configured.length() - 1) : configured;
        }
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return "http://localhost:8080";
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        boolean isDefaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return isDefaultPort
                ? scheme + "://" + host
                : scheme + "://" + host + ":" + port;
    }

    private static HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return (attrs instanceof ServletRequestAttributes servletAttrs) ? servletAttrs.getRequest() : null;
    }

    public static String encodeComponent(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
