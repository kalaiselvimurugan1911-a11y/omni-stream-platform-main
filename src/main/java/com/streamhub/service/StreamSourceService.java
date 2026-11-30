package com.streamhub.service;

import com.streamhub.model.StreamItem;

import java.util.List;

/**
 * Contract for any live-streaming platform integration. Each implementation
 * is responsible for calling that platform's *official* public API using
 * credentials supplied via application.properties (or environment variables)
 * and mapping the response into the shared StreamItem shape.
 *
 * Nothing here scrapes pages or touches raw media streams directly - every
 * implementation should call a documented REST endpoint and every playback
 * should happen through that platform's own official embed player.
 */
public interface StreamSourceService {

    /**
     * @param category one of the app's logical categories (Education, News,
     *                 Games, Music, Sports, Technology, Entertainment)
     * @return live streams currently matching that category, best-effort.
     *         Implementations should return an empty list (never throw) if
     *         the platform is unreachable or misconfigured, so one broken
     *         integration doesn't take down the whole dashboard.
     */
    List<StreamItem> findLiveByCategory(String category);

    boolean isConfigured();
}
