package com.livebroadcast.controller;

import com.livebroadcast.model.StreamInfo;
import com.livebroadcast.service.StreamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.Map;

/**
 * REST API for stream lifecycle management.
 *
 * Endpoints:
 *   POST   /api/streams               — create a new stream (called by broadcaster)
 *   GET    /api/streams               — list all active streams
 *   GET    /api/streams/{streamId}    — get info for a specific stream
 *   DELETE /api/streams/{streamId}    — remove a stream (called when broadcaster stops)
 */
@RestController
@RequestMapping("/api/streams")
public class StreamController {

    @Autowired
    private StreamService streamService;

    /**
     * Create a new broadcast stream.
     * Called by the broadcaster's JavaScript before starting the WebRTC session.
     *
     * Request body (optional JSON):
     *   { "broadcasterId": "<session-hint>" }
     *
     * Response:
     *   { "streamId": "stream-1234", "watchUrl": "/watch/stream-1234" }
     */
    @PostMapping
    public ResponseEntity<Map<String, String>> createStream(
            @RequestBody(required = false) Map<String, String> body) {

        String broadcasterId = (body != null) ? body.getOrDefault("broadcasterId", "unknown") : "unknown";
        StreamInfo info = streamService.createStream(broadcasterId);

        Map<String, String> response = Map.of(
                "streamId", info.getStreamId(),
                "watchUrl", "/watch/" + info.getStreamId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Get all active streams.
     * Useful for a future dashboard or admin view.
     */
    @GetMapping
    public ResponseEntity<Collection<StreamInfo>> getAllStreams() {
        return ResponseEntity.ok(streamService.getAllStreams());
    }

    /**
     * Get info for a specific stream.
     * Called by the Watch page to check whether a stream is live before connecting.
     *
     * @return 200 with StreamInfo if found, 404 if not found or inactive
     */
    @GetMapping("/{streamId}")
    public ResponseEntity<?> getStream(@PathVariable String streamId) {
        StreamInfo info = streamService.getStream(streamId);
        if (info == null || !info.isActive()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Stream not found", "streamId", streamId));
        }
        return ResponseEntity.ok(info);
    }

    /**
     * Stop a stream.
     * Called by the broadcaster's JavaScript when clicking "Stop Broadcast".
     * The SignalingHandler also listens for session disconnects as a safety net.
     *
     * @return 200 if removed, 404 if not found
     */
    @DeleteMapping("/{streamId}")
    public ResponseEntity<Map<String, String>> stopStream(@PathVariable String streamId) {
        if (!streamService.streamExists(streamId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Stream not found", "streamId", streamId));
        }
        streamService.removeStream(streamId);
        return ResponseEntity.ok(Map.of("message", "Stream stopped", "streamId", streamId));
    }
}
