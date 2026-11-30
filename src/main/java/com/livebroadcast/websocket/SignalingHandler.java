package com.livebroadcast.websocket;

import com.livebroadcast.model.SignalMessage;
import com.livebroadcast.model.StreamInfo;
import com.livebroadcast.service.StreamService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebRTC Signaling Handler via STOMP over WebSocket.
 *
 * This controller relays all WebRTC signaling messages between the broadcaster
 * and one or more viewers. Media itself flows peer-to-peer; only control
 * messages (SDP offers/answers, ICE candidates) pass through this server.
 *
 * Routing:
 *   /app/signal/join     — client announces role (BROADCASTER or VIEWER)
 *   /app/signal/offer    — broadcaster sends SDP offer to a viewer
 *   /app/signal/answer   — viewer sends SDP answer to broadcaster
 *   /app/signal/ice      — either side forwards an ICE candidate
 *   /app/signal/leave    — explicit disconnect notification
 */
@Controller
public class SignalingHandler {

    private static final Logger log = LoggerFactory.getLogger(SignalingHandler.class);

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private StreamService streamService;

    /**
     * Maps WebSocket session ID → streamId.
     * Allows us to clean up on unexpected disconnects.
     */
    private final Map<String, String> sessionToStream = new ConcurrentHashMap<>();

    /**
     * Maps WebSocket session ID → role ("BROADCASTER" or "VIEWER").
     */
    private final Map<String, String> sessionToRole = new ConcurrentHashMap<>();

    // ── Message Handlers ───────────────────────────────────────────────────────

    /**
     * Handle JOIN messages from both broadcasters and viewers.
     *
     * For BROADCASTER: just record session → stream mapping.
     * For VIEWER: increment viewer count and notify broadcaster.
     */
    @MessageMapping("/signal/join")
    public void handleJoin(@Payload SignalMessage message,
                           SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String streamId  = message.getStreamId();
        String role      = message.getType(); // "JOIN_BROADCASTER" or "JOIN_VIEWER"

        log.info("JOIN [{}] session={} stream={}", role, sessionId, streamId);

        // Record session metadata
        sessionToStream.put(sessionId, streamId);

        if ("JOIN_BROADCASTER".equals(role)) {
            sessionToRole.put(sessionId, "BROADCASTER");
            // Update the stream with the actual WebSocket session ID of the broadcaster
            // so we can correctly route STOMP messages back to them.
            StreamInfo info = streamService.getStream(streamId);
            if (info != null) {
                info.setBroadcasterId(sessionId);
            }

        } else if ("JOIN_VIEWER".equals(role)) {
            sessionToRole.put(sessionId, "VIEWER");

            StreamInfo info = streamService.getStream(streamId);
            if (info == null || !info.isActive()) {
                // Stream does not exist — tell viewer
                SignalMessage error = new SignalMessage();
                error.setType("STREAM_NOT_FOUND");
                error.setStreamId(streamId);
                error.setMessage("Stream not found or has ended");
                sendToSession(sessionId, error);
                return;
            }

            int count = streamService.incrementViewers(streamId);

            // Tell viewer to request an offer from broadcaster
            SignalMessage viewerReady = new SignalMessage();
            viewerReady.setType("VIEWER_READY");
            viewerReady.setStreamId(streamId);
            viewerReady.setSenderId(sessionId);
            viewerReady.setViewerCount(count);
            sendToSession(sessionId, viewerReady);

            // Notify broadcaster a viewer has joined so it can send an offer
            String broadcasterId = info.getBroadcasterId();
            if (broadcasterId != null) {
                SignalMessage viewerJoined = new SignalMessage();
                viewerJoined.setType("VIEWER_JOINED");
                viewerJoined.setStreamId(streamId);
                viewerJoined.setSenderId(sessionId);   // viewer's session ID
                viewerJoined.setViewerCount(count);
                sendToSession(broadcasterId, viewerJoined);
            }

            // Broadcast updated viewer count to all subscribers on stream topic
            broadcastViewerCount(streamId, count);
        }
    }

    /**
     * Relay SDP offer from broadcaster to a specific viewer.
     * The offer includes the broadcaster's local media description.
     */
    @MessageMapping("/signal/offer")
    public void handleOffer(@Payload SignalMessage message,
                            SimpMessageHeaderAccessor headerAccessor) {

        String senderId  = headerAccessor.getSessionId();
        String targetId  = message.getTargetId();

        log.info("OFFER from={} to={} stream={}", senderId, targetId, message.getStreamId());

        message.setSenderId(senderId);
        message.setType("OFFER");

        // Forward offer to the target viewer's private queue
        sendToSession(targetId, message);
    }

    /**
     * Relay SDP answer from a viewer back to the broadcaster.
     * The answer completes the SDP handshake needed before ICE negotiation.
     */
    @MessageMapping("/signal/answer")
    public void handleAnswer(@Payload SignalMessage message,
                             SimpMessageHeaderAccessor headerAccessor) {

        String senderId  = headerAccessor.getSessionId();
        String targetId  = message.getTargetId();

        log.info("ANSWER from={} to={} stream={}", senderId, targetId, message.getStreamId());

        message.setSenderId(senderId);
        message.setType("ANSWER");

        // Forward answer to the broadcaster's private queue
        sendToSession(targetId, message);
    }

    /**
     * Relay an ICE candidate from one peer to another.
     * ICE candidates are used to discover the best network path.
     */
    @MessageMapping("/signal/ice")
    public void handleIce(@Payload SignalMessage message,
                          SimpMessageHeaderAccessor headerAccessor) {

        String senderId = headerAccessor.getSessionId();
        String targetId = message.getTargetId();

        log.debug("ICE from={} to={}", senderId, targetId);

        message.setSenderId(senderId);
        message.setType("ICE");

        // Forward ICE candidate to the target peer's private queue
        sendToSession(targetId, message);
    }

    /**
     * Handle explicit LEAVE / stop messages.
     * If broadcaster leaves, notify all viewers that the stream has ended.
     */
    @MessageMapping("/signal/leave")
    public void handleLeave(@Payload SignalMessage message,
                            SimpMessageHeaderAccessor headerAccessor) {

        String sessionId = headerAccessor.getSessionId();
        String streamId  = message.getStreamId();
        String role      = sessionToRole.getOrDefault(sessionId, "VIEWER");

        log.info("LEAVE role={} session={} stream={}", role, sessionId, streamId);

        if ("BROADCASTER".equals(role)) {
            endStream(streamId);
        } else {
            handleViewerLeave(sessionId, streamId);
        }

        sessionToStream.remove(sessionId);
        sessionToRole.remove(sessionId);
    }

    // ── Disconnect Event Listener ──────────────────────────────────────────────

    /**
     * Automatically triggered when a WebSocket session closes (tab closed, network drop, etc.).
     * Performs cleanup identical to an explicit LEAVE message.
     */
    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        String streamId  = sessionToStream.remove(sessionId);
        String role      = sessionToRole.remove(sessionId);

        if (streamId == null) return; // Session was not part of any stream

        log.info("DISCONNECT role={} session={} stream={}", role, sessionId, streamId);

        if ("BROADCASTER".equals(role)) {
            endStream(streamId);
        } else if ("VIEWER".equals(role)) {
            handleViewerLeave(sessionId, streamId);
        }
    }

    // ── Private Helpers ────────────────────────────────────────────────────────

    /**
     * End a stream: remove from service, notify all viewers.
     */
    private void endStream(String streamId) {
        if (streamId == null) return;

        StreamInfo info = streamService.getStream(streamId);
        if (info != null) {
            info.setActive(false);
        }
        streamService.removeStream(streamId);

        // Notify all viewers watching this stream
        SignalMessage ended = new SignalMessage();
        ended.setType("STREAM_ENDED");
        ended.setStreamId(streamId);
        ended.setMessage("The broadcaster has ended the stream");
        messagingTemplate.convertAndSend("/topic/stream/" + streamId, ended);

        log.info("Stream {} ended and removed", streamId);
    }

    /**
     * Handle a viewer leaving: decrement count and notify broadcaster.
     */
    private void handleViewerLeave(String sessionId, String streamId) {
        if (streamId == null) return;

        int count = streamService.decrementViewers(streamId);
        broadcastViewerCount(streamId, count);

        StreamInfo info = streamService.getStream(streamId);
        if (info != null && info.getBroadcasterId() != null) {
            SignalMessage viewerLeft = new SignalMessage();
            viewerLeft.setType("VIEWER_LEFT");
            viewerLeft.setStreamId(streamId);
            viewerLeft.setSenderId(sessionId);
            viewerLeft.setViewerCount(count);
            sendToSession(info.getBroadcasterId(), viewerLeft);
        }
    }

    /**
     * Broadcast the current viewer count to the stream's public topic.
     * Both broadcaster and viewers subscribe to this topic for live count updates.
     */
    private void broadcastViewerCount(String streamId, int count) {
        SignalMessage countUpdate = new SignalMessage();
        countUpdate.setType("VIEWER_COUNT");
        countUpdate.setStreamId(streamId);
        countUpdate.setViewerCount(count);
        messagingTemplate.convertAndSend("/topic/stream/" + streamId, countUpdate);
    }

    /**
     * Safely send a message to a specific WebSocket session even if unauthenticated.
     */
    private void sendToSession(String sessionId, Object payload) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(org.springframework.messaging.simp.SimpMessageType.MESSAGE);
        accessor.setSessionId(sessionId);
        accessor.setLeaveMutable(true);
        messagingTemplate.convertAndSendToUser(sessionId, "/queue/signal", payload, accessor.getMessageHeaders());
    }
}
