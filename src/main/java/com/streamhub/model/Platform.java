package com.streamhub.model;

/**
 * Every live-streaming source the app knows how to query.
 * Adding a new platform means: add it here, add a *Service class that
 * implements StreamSourceService, and register it in StreamAggregatorService.
 */
public enum Platform {
    YOUTUBE,
    TWITCH
}
