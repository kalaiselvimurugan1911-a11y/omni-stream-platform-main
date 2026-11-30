package com.streamhub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.streamhub.model.Platform;
import com.streamhub.model.StreamItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Talks to the official YouTube Data API v3 (https://developers.google.com/youtube/v3)
 * using a simple API key - no OAuth needed for public search/read calls.
 *
 * Get a key: Google Cloud Console -> APIs & Services -> Credentials -> API key,
 * with "YouTube Data API v3" enabled on the project.
 *
 * This only ever queries the search endpoint for metadata. Actual playback in
 * watch.html still goes through YouTube's own IFrame embed player, so no
 * video bytes are ever touched or rehosted by this app.
 */
@Service
public class YouTubeService implements StreamSourceService {

    private static final String SEARCH_URL = "https://www.googleapis.com/youtube/v3/search";

    private final WebClient webClient;

    @Value("${youtube.api.key:}")
    private String apiKey;

    @Value("${streamhub.fetch.limit:24}")
    private int fetchLimit;

    public YouTubeService(WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.equals("YOUR_YOUTUBE_API_KEY");
    }

    @Override
    public List<StreamItem> findLiveByCategory(String category) {
        List<StreamItem> results = new ArrayList<>();
        if (!isConfigured()) {
            return results; // fail soft: dashboard just shows other platforms
        }

        try {
            int effectiveLimit = Math.max(1, Math.min(fetchLimit, 50));
            String url = UriComponentsBuilder.fromHttpUrl(SEARCH_URL)
                    .queryParam("part", "snippet")
                    .queryParam("type", "video")
                    .queryParam("eventType", "live")
                    .queryParam("maxResults", effectiveLimit)
                    .queryParam("q", category)
                    .queryParam("key", apiKey)
                    .toUriString();

            JsonNode response = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            if (response == null || !response.has("items")) {
                return results;
            }

            for (JsonNode item : response.get("items")) {
                JsonNode snippet = item.path("snippet");
                String videoId = item.path("id").path("videoId").asText(null);
                if (videoId == null) continue;

                results.add(new StreamItem(
                        Platform.YOUTUBE,
                        snippet.path("title").asText(""),
                        snippet.path("channelTitle").asText(""),
                        category,
                        snippet.path("thumbnails").path("medium").path("url").asText(""),
                        videoId,
                        null,
                        0L
                ));
            }
        } catch (Exception e) {
            // Log and degrade gracefully rather than breaking the whole dashboard
            System.err.println("YouTubeService error: " + e.getMessage());
        }
        return results;
    }
}
