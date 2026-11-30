package com.livebroadcast.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket configuration for STOMP-based signaling.
 * Enables the in-memory message broker for relaying WebRTC signaling messages
 * (SDP offers, answers, ICE candidates) between broadcaster and viewers.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /**
     * Register the STOMP WebSocket endpoint at /ws.
     * SockJS is enabled as a fallback for browsers that do not support WebSocket natively.
     * All origins are allowed for local development convenience.
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }

    /**
     * Configure the in-memory message broker.
     * /topic  — broadcast destinations (one-to-many)
     * /queue  — point-to-point destinations (one-to-one)
     * /app    — prefix for @MessageMapping annotated methods
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }
}
