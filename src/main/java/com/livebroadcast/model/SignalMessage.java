package com.livebroadcast.model;

/**
 * Generic WebRTC signaling message exchanged over WebSocket (STOMP).
 *
 * Message types:
 *   JOIN        — broadcaster or viewer announces presence
 *   OFFER       — broadcaster sends SDP offer to a specific viewer
 *   ANSWER      — viewer sends SDP answer back to broadcaster
 *   ICE         — either side sends an ICE candidate to the other
 *   LEAVE       — broadcaster or viewer disconnects
 *   VIEWER_JOINED  — server notifies broadcaster that a viewer joined
 *   VIEWER_LEFT    — server notifies broadcaster that a viewer left
 *   STREAM_ENDED   — server notifies viewers that the broadcast stopped
 *   ERROR          — server sends an error message to a client
 */
public class SignalMessage {

    /** Message type identifier (see Javadoc above) */
    private String type;

    /** Stream this message relates to */
    private String streamId;

    /** WebSocket session ID of the sender */
    private String senderId;

    /** WebSocket session ID of the intended recipient (for point-to-point messages) */
    private String targetId;

    /** SDP string for OFFER / ANSWER messages */
    private String sdp;

    /** JSON-serialised RTCIceCandidate for ICE messages */
    private String candidate;

    /** Human-readable error or info text */
    private String message;

    /** Current viewer count (sent with VIEWER_JOINED / VIEWER_LEFT) */
    private int viewerCount;

    public SignalMessage() {}

    // ── Getters & Setters ──────────────────────────────────────────────────────

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getStreamId() { return streamId; }
    public void setStreamId(String streamId) { this.streamId = streamId; }

    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }

    public String getTargetId() { return targetId; }
    public void setTargetId(String targetId) { this.targetId = targetId; }

    public String getSdp() { return sdp; }
    public void setSdp(String sdp) { this.sdp = sdp; }

    public String getCandidate() { return candidate; }
    public void setCandidate(String candidate) { this.candidate = candidate; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public int getViewerCount() { return viewerCount; }
    public void setViewerCount(int viewerCount) { this.viewerCount = viewerCount; }
}
