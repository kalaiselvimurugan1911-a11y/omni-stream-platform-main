package com.streamhub.service;

import com.streamhub.model.StreamItem;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Fans a category lookup out to every registered platform integration and
 * merges the results into one list for the dashboard. To add a new source:
 * implement StreamSourceService and list it in the constructor below - the
 * controller and templates don't need to change.
 */
@Service
public class StreamAggregatorService {

    public static final List<String> CATEGORIES = List.of(
            "Education", "News", "Games", "Music", "Sports", "Technology", "Entertainment"
    );

    private final List<StreamSourceService> sources;

    public StreamAggregatorService(YouTubeService youTubeService, TwitchService twitchService) {
        this.sources = List.of(youTubeService, twitchService);
    }

    /** Cached briefly so flipping category tabs doesn't hammer both APIs on every click. */
    @Cacheable(value = "liveStreams", key = "#category")
    public List<StreamItem> getLiveStreams(String category) {
        List<StreamItem> combined = new ArrayList<>();
        for (StreamSourceService source : sources) {
            combined.addAll(source.findLiveByCategory(category));
        }
        return combined;
    }

    public boolean anySourceConfigured() {
        return sources.stream().anyMatch(StreamSourceService::isConfigured);
    }

    public List<String> configuredPlatformNames() {
        List<String> names = new ArrayList<>();
        for (StreamSourceService s : sources) {
            if (s.isConfigured()) {
                names.add(s.getClass().getSimpleName().replace("Service", ""));
            }
        }
        return names;
    }
}
