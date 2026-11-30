package com.livebroadcast.model;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Represents an active live broadcast stream.
 * Stored only in memory (ConcurrentHashMap) — disappears on restart.
 */
public class StreamInfo {

    /** Unique identifier for the stream, e.g. "stream-1001" */
    private String streamId;

    /** WebSocket session ID of the broadcaster */
    private String broadcasterId;

    /** Timestamp when the stream was created */
    private LocalDateTime createdAt;

    /** Thread-safe viewer count */
    private AtomicInteger viewerCount;

    /** Whether the stream is currently active */
    private volatile boolean active;

    public StreamInfo() {
        this.viewerCount = new AtomicInteger(0);
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    public StreamInfo(String streamId, String broadcasterId) {
        this();
        this.streamId = streamId;
        this.broadcasterId = broadcasterId;
    }

    // ── Getters & Setters ──────────────────────────────────────────────────────

    public String getStreamId() { return streamId; }
    public void setStreamId(String streamId) { this.streamId = streamId; }

    public String getBroadcasterId() { return broadcasterId; }
    public void setBroadcasterId(String broadcasterId) { this.broadcasterId = broadcasterId; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public int getViewerCount() { return viewerCount.get(); }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    /** Atomically increment viewer count and return the new value. */
    public int incrementViewers() { return viewerCount.incrementAndGet(); }

    /** Atomically decrement viewer count (minimum 0) and return the new value. */
    public int decrementViewers() {
        return viewerCount.updateAndGet(count -> Math.max(0, count - 1));
    }

    @Override
    public String toString() {
        return "StreamInfo{streamId='" + streamId + "', broadcasterId='" + broadcasterId +
               "', viewerCount=" + viewerCount.get() + ", active=" + active + "}";
    }
}
