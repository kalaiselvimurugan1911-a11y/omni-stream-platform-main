package com.livebroadcast.service;

import com.livebroadcast.model.StreamInfo;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Service layer managing in-memory stream state.
 * All data lives in a ConcurrentHashMap — nothing is persisted.
 * When the application restarts, all streams are gone.
 */
@Service
public class StreamService {

    /**
     * In-memory store: streamId → StreamInfo.
     * ConcurrentHashMap is used for thread safety without external synchronisation.
     */
    private final ConcurrentHashMap<String, StreamInfo> activeStreams = new ConcurrentHashMap<>();

    /**
     * Create a new stream with a generated unique ID.
     *
     * @param broadcasterId WebSocket session ID of the broadcaster
     * @return the created StreamInfo (already registered in the map)
     */
    public StreamInfo createStream(String broadcasterId) {
        String streamId = generateStreamId();
        StreamInfo info = new StreamInfo(streamId, broadcasterId);
        activeStreams.put(streamId, info);
        return info;
    }

    /**
     * Retrieve stream info by ID.
     *
     * @param streamId the stream identifier
     * @return StreamInfo or null if not found
     */
    public StreamInfo getStream(String streamId) {
        return activeStreams.get(streamId);
    }

    /**
     * Check whether a stream exists and is active.
     *
     * @param streamId the stream identifier
     * @return true if the stream is active
     */
    public boolean streamExists(String streamId) {
        StreamInfo info = activeStreams.get(streamId);
        return info != null && info.isActive();
    }

    /**
     * Mark a stream as ended and remove it from the active map.
     * Called when the broadcaster stops or disconnects.
     *
     * @param streamId the stream identifier
     */
    public void removeStream(String streamId) {
        activeStreams.remove(streamId);
    }

    /**
     * Remove a stream by broadcaster session ID.
     * Used when a broadcaster WebSocket session closes unexpectedly.
     *
     * @param broadcasterId the broadcaster's WebSocket session ID
     * @return the removed stream's ID, or null if not found
     */
    public String removeStreamByBroadcaster(String broadcasterId) {
        for (var entry : activeStreams.entrySet()) {
            if (broadcasterId.equals(entry.getValue().getBroadcasterId())) {
                activeStreams.remove(entry.getKey());
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * Increment the viewer count for a stream.
     *
     * @param streamId the stream identifier
     * @return updated viewer count, or -1 if stream not found
     */
    public int incrementViewers(String streamId) {
        StreamInfo info = activeStreams.get(streamId);
        if (info == null) return -1;
        return info.incrementViewers();
    }

    /**
     * Decrement the viewer count for a stream.
     *
     * @param streamId the stream identifier
     * @return updated viewer count, or -1 if stream not found
     */
    public int decrementViewers(String streamId) {
        StreamInfo info = activeStreams.get(streamId);
        if (info == null) return -1;
        return info.decrementViewers();
    }

    /**
     * Get all currently active streams.
     *
     * @return collection of active StreamInfo objects
     */
    public Collection<StreamInfo> getAllStreams() {
        return activeStreams.values();
    }

    /**
     * Generate a unique human-readable stream ID.
     * Format: stream-XXXX where XXXX is a 4-digit random number.
     * Falls back to UUID suffix if collision occurs.
     */
    private String generateStreamId() {
        String id;
        int attempts = 0;
        do {
            int number = ThreadLocalRandom.current().nextInt(1000, 9999);
            id = "stream-" + number;
            attempts++;
            if (attempts > 100) {
                // Extremely unlikely but safe fallback
                id = "stream-" + UUID.randomUUID().toString().substring(0, 8);
                break;
            }
        } while (activeStreams.containsKey(id));
        return id;
    }
}
