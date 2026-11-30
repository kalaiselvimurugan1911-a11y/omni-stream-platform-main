package com.streamhub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.streamhub.model.Platform;
import com.streamhub.model.StreamItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Talks to the official Twitch Helix API (https://dev.twitch.tv/docs/api/).
 *
 * Setup (all official, via the Twitch Developer Console at dev.twitch.tv/console):
 *   1. Register an application to get a Client ID + Client Secret.
 *   2. This service exchanges those for a short-lived app access token via
 *      the OAuth "client credentials" flow (id.twitch.tv/oauth2/token).
 *   3. That token + Client-Id header authorize calls to /helix/streams and
 *      /helix/search/categories.
 *
 * Playback in watch.html uses Twitch's own official embed player
 * (player.twitch.tv), so this app never touches raw stream data.
 */
@Service
public class TwitchService implements StreamSourceService {

    private static final String TOKEN_URL = "https://id.twitch.tv/oauth2/token";
    private static final String CATEGORY_SEARCH_URL = "https://api.twitch.tv/helix/search/categories";
    private static final String STREAMS_URL = "https://api.twitch.tv/helix/streams";

    private final WebClient webClient;

    @Value("${twitch.client.id:}")
    private String clientId;

    @Value("${twitch.client.secret:}")
    private String clientSecret;

    @Value("${streamhub.fetch.limit:24}")
    private int fetchLimit;

    private volatile String cachedToken;
    private volatile Instant tokenExpiresAt = Instant.EPOCH;

    public TwitchService(WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public boolean isConfigured() {
        return clientId != null && !clientId.isBlank() && !clientId.equals("YOUR_TWITCH_CLIENT_ID")
                && clientSecret != null && !clientSecret.isBlank();
    }

    /** Fetches (and caches) an app access token via the client-credentials OAuth flow. */
    private synchronized String getAppAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiresAt)) {
            return cachedToken;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("grant_type", "client_credentials");

        JsonNode response = webClient.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(form)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();

        if (response == null || !response.has("access_token")) {
            throw new IllegalStateException("Twitch token exchange failed");
        }

        cachedToken = response.get("access_token").asText();
        long expiresInSeconds = response.path("expires_in").asLong(3600);
        // refresh a minute early to avoid edge-of-expiry failures
        tokenExpiresAt = Instant.now().plusSeconds(Math.max(60, expiresInSeconds - 60));
        return cachedToken;
    }

    private String resolveGameId(String category, String token) {
        String url = UriComponentsBuilder.fromHttpUrl(CATEGORY_SEARCH_URL)
                .queryParam("query", category)
                .queryParam("first", 1)
                .toUriString();

        JsonNode response = webClient.get()
                .uri(url)
                .header("Client-Id", clientId)
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();

        if (response == null || !response.has("data") || response.get("data").isEmpty()) {
            return null;
        }
        return response.get("data").get(0).path("id").asText(null);
    }

    @Override
    public List<StreamItem> findLiveByCategory(String category) {
        List<StreamItem> results = new ArrayList<>();
        if (!isConfigured()) {
            return results; // fail soft
        }

        try {
            int effectiveLimit = Math.max(1, Math.min(fetchLimit, 100));
            String token = getAppAccessToken();
            String gameId = resolveGameId(category, token);
            if (gameId == null) {
                return results; // no matching Twitch category, that's fine
            }

            String url = UriComponentsBuilder.fromHttpUrl(STREAMS_URL)
                    .queryParam("game_id", gameId)
                    .queryParam("first", effectiveLimit)
                    .toUriString();

            JsonNode response = webClient.get()
                    .uri(url)
                    .header("Client-Id", clientId)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            if (response == null || !response.has("data")) {
                return results;
            }

            for (JsonNode stream : response.get("data")) {
                String thumb = stream.path("thumbnail_url").asText("")
                        .replace("{width}", "320").replace("{height}", "180");

                results.add(new StreamItem(
                        Platform.TWITCH,
                        stream.path("title").asText(""),
                        stream.path("user_name").asText(""),
                        category,
                        thumb,
                        null,
                        stream.path("user_login").asText(""),
                        stream.path("viewer_count").asLong(0)
                ));
            }
        } catch (Exception e) {
            System.err.println("TwitchService error: " + e.getMessage());
        }
        return results;
    }
}
