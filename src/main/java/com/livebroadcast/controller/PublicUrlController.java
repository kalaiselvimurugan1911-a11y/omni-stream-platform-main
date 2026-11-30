package com.livebroadcast.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Returns the public base URL of the application.
 *
 * When running behind a tunnel (localhost.run, ngrok, Cloudflare, etc.)
 * the tunnel sets standard HTTP forwarding headers:
 *   X-Forwarded-Proto  →  https
 *   X-Forwarded-Host   →  abc123.lhr.life
 *
 * Spring's server.forward-headers-strategy=native makes
 * HttpServletRequest#getScheme() and #getServerName() return these values,
 * so we can build the correct public origin and hand it back to the browser.
 */
@RestController
@RequestMapping("/api/public-url")
public class PublicUrlController {

    @GetMapping
    public ResponseEntity<Map<String, Object>> getPublicUrl(HttpServletRequest request) {
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        String forwardedHost = request.getHeader("X-Forwarded-Host");

        boolean isTunneled = forwardedProto != null && forwardedHost != null
                && !forwardedHost.contains("localhost")
                && !forwardedHost.contains("127.0.0.1");

        String publicUrl;
        if (isTunneled) {
            publicUrl = forwardedProto + "://" + forwardedHost;
        } else {
            String scheme = request.getScheme();
            String host = request.getServerName();
            int port = request.getServerPort();

            if (("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443)) {
                publicUrl = scheme + "://" + host;
            } else {
                publicUrl = scheme + "://" + host + ":" + port;
            }
        }

        return ResponseEntity.ok(Map.of(
                "publicUrl", publicUrl,
                "isTunneled", isTunneled
        ));
    }
}
