/**
 * watch.js — Viewer-side WebRTC & Signaling Logic
 *
 * Flow:
 *   1. Read streamId from the page's <meta> tag
 *   2. Check stream availability via GET /api/streams/{streamId}
 *   3. If available:
 *      a. Connect to WebSocket signaling server
 *      b. Send JOIN_VIEWER message
 *      c. Server notifies broadcaster → broadcaster sends SDP offer
 *   4. Receive SDP offer → create RTCPeerConnection → createAnswer → send answer
 *   5. Exchange ICE candidates bidirectionally
 *   6. WebRTC media stream received → attach to <video> element
 *   7. If connection drops: auto-reconnect after 5 seconds
 */

'use strict';

// ── State ─────────────────────────────────────────────────────────────────────

/** Stream ID read from the page */
const STREAM_ID = document.getElementById('stream-meta').dataset.streamId;

/** STOMP signaling client */
let stompClient = null;

/** RTCPeerConnection to broadcaster */
let peerConnection = null;

/** Viewer's WebSocket session ID */
let mySessionId = null;

/** Broadcaster's session ID (learned when we receive an OFFER) */
let broadcasterId = null;

/** Whether we are currently connected */
let isConnected = false;

/** Auto-reconnect timer handle */
let reconnectTimer = null;

/** Reconnect countdown interval */
let reconnectInterval = null;

/** Number of reconnect attempts */
let reconnectAttempts = 0;

const MAX_RECONNECT_ATTEMPTS = 5;
const RECONNECT_DELAY_MS = 5000;

// ── ICE Configuration ─────────────────────────────────────────────────────────
// STUN: discovers public IP. TURN: relays traffic across symmetric NATs
// (required for cross-network access — mobile data, different WiFi, etc.)
// Using free public TURN servers — no account needed.
const ICE_CONFIG = {
    iceServers: [
        // Google STUN (highly reliable)
        { urls: 'stun:stun.l.google.com:19302' },
        { urls: 'stun:stun1.l.google.com:19302' },
        { urls: 'stun:stun2.l.google.com:19302' },
        { urls: 'stun:stun3.l.google.com:19302' },
        { urls: 'stun:stun4.l.google.com:19302' },
        // Cloudflare STUN
        { urls: 'stun:stun.cloudflare.com:3478' },
        // OpenRelay TURN (metered.ca open relay — no account required)
        {
            urls: 'turn:openrelay.metered.ca:80',
            username: 'openrelayproject',
            credential: 'openrelayproject'
        },
        {
            urls: 'turn:openrelay.metered.ca:443',
            username: 'openrelayproject',
            credential: 'openrelayproject'
        },
        {
            urls: 'turn:openrelay.metered.ca:443?transport=tcp',
            username: 'openrelayproject',
            credential: 'openrelayproject'
        },
        {
            urls: 'turn:openrelay.metered.ca:80?transport=tcp',
            username: 'openrelayproject',
            credential: 'openrelayproject'
        },
        // FreeTURN — no account required
        {
            urls: 'turn:freeturn.net:3478',
            username: 'free',
            credential: 'free'
        },
        {
            urls: 'turns:freeturn.tel:5349',
            username: 'free',
            credential: 'free'
        }
    ],
    iceCandidatePoolSize: 10,
    iceTransportPolicy: 'all'
};

/**
 * Wait for ICE gathering to finish (or timeout).
 * Bundles ALL relay candidates into the SDP answer before sending,
 * fixing the "connecting forever" issue across different networks.
 */
function waitForIceGathering(pc, timeoutMs = 6000) {
    return new Promise((resolve) => {
        if (pc.iceGatheringState === 'complete') { resolve(); return; }
        const timer = setTimeout(resolve, timeoutMs);
        pc.addEventListener('icegatheringstatechange', function handler() {
            if (pc.iceGatheringState === 'complete') {
                clearTimeout(timer);
                pc.removeEventListener('icegatheringstatechange', handler);
                resolve();
            }
        });
    });
}

// ── Initialisation ────────────────────────────────────────────────────────────

/**
 * Entry point — runs when the page loads.
 * Populates page labels with stream ID, then checks stream availability.
 */
async function init() {
    // Populate stream ID labels
    document.getElementById('stream-id-label').textContent = STREAM_ID;
    document.getElementById('offline-stream-id').textContent = STREAM_ID;
    document.getElementById('stream-id-overlay').textContent = STREAM_ID;

    const shareLink = window.location.href;
    document.getElementById('share-link-text').textContent = shareLink;

    await checkAndConnect();
}

/**
 * Verify the stream exists, then connect.
 * Shows "Broadcast Offline" if the stream is not found.
 */
async function checkAndConnect() {
    showState('loading');

    try {
        const res = await fetch('/api/streams/' + STREAM_ID);
        if (!res.ok) {
            // Stream not found or has ended
            showState('offline');
            return;
        }
        // Stream is live — connect to signaling
        connectSignaling();
    } catch (err) {
        console.error('[Viewer] Failed to check stream:', err);
        showState('error');
        document.getElementById('error-message').textContent =
            'Could not reach the server. Please check your connection.';
    }
}

// ── Signaling Connection ──────────────────────────────────────────────────────

/**
 * Connect to the STOMP WebSocket and announce as a viewer.
 */
function connectSignaling() {
    const socket = new SockJS('/ws');
    stompClient = Stomp.over(socket);
    stompClient.debug = null;

    stompClient.connect({}, (frame) => {
        mySessionId = frame.headers['user-name'] || ('v-' + Date.now());
        console.log('[Viewer] Connected. Session:', mySessionId);

        // Listen on our private queue for signaling messages from broadcaster
        stompClient.subscribe('/user/queue/signal', (msg) => {
            handleSignalMessage(JSON.parse(msg.body));
        });

        // Subscribe to stream topic for viewer count and stream-end events
        stompClient.subscribe('/topic/stream/' + STREAM_ID, (msg) => {
            handleTopicMessage(JSON.parse(msg.body));
        });

        // Announce we are watching
        stompClient.send('/app/signal/join', {}, JSON.stringify({
            type: 'JOIN_VIEWER',
            streamId: STREAM_ID,
            senderId: mySessionId
        }));

        reconnectAttempts = 0;

    }, (error) => {
        console.error('[Viewer] WebSocket error:', error);
        scheduleReconnect();
    });

    // Handle unexpected socket close
    socket.onclose = () => {
        if (isConnected) {
            console.warn('[Viewer] Socket closed unexpectedly');
            isConnected = false;
            scheduleReconnect();
        }
    };
}

// ── WebRTC Peer Connection ────────────────────────────────────────────────────

/**
 * Create a new RTCPeerConnection as a receiver (no local tracks added).
 * The broadcaster's tracks will arrive via ontrack events.
 */
function createPeerConnection() {
    if (peerConnection) {
        peerConnection.close();
        peerConnection = null;
    }

    const pc = new RTCPeerConnection(ICE_CONFIG);
    peerConnection = pc;

    // Forward our ICE candidates to the broadcaster
    pc.onicecandidate = (event) => {
        if (event.candidate && broadcasterId && stompClient && stompClient.connected) {
            stompClient.send('/app/signal/ice', {}, JSON.stringify({
                type: 'ICE',
                streamId: STREAM_ID,
                senderId: mySessionId,
                targetId: broadcasterId,
                candidate: JSON.stringify(event.candidate)
            }));
        }
    };

    // Receive incoming media tracks from the broadcaster
    pc.ontrack = (event) => {
        console.log('[Viewer] Remote track received:', event.track.kind);
        const videoEl = document.getElementById('remote-video');

        if (!videoEl.srcObject) {
            videoEl.srcObject = event.streams[0];
        }

        // Detect resolution once video metadata loads
        if (event.track.kind === 'video') {
            videoEl.onloadedmetadata = () => {
                const w = videoEl.videoWidth;
                const h = videoEl.videoHeight;
                document.getElementById('stat-resolution').textContent = `${w}×${h}`;
            };
        }

        // Switch to playing state on first track
        if (!isConnected) {
            isConnected = true;
            showState('playing');
            setLiveBadge(true);
        }
    };

    // Monitor connection state for auto-reconnect
    pc.onconnectionstatechange = () => {
        console.log('[Viewer] PC state:', pc.connectionState);
        if (pc.connectionState === 'failed') {
            showReconnectBanner(true);
            scheduleReconnect();
        } else if (pc.connectionState === 'connected') {
            showReconnectBanner(false);
        }
    };

    // Monitor ICE connection state
    pc.oniceconnectionstatechange = () => {
        console.log('[Viewer] ICE state:', pc.iceConnectionState);
        if (pc.iceConnectionState === 'disconnected') {
            showReconnectBanner(true);
        } else if (pc.iceConnectionState === 'connected' || pc.iceConnectionState === 'completed') {
            showReconnectBanner(false);
        }
    };

    return pc;
}

// ── Signaling Message Dispatcher ──────────────────────────────────────────────

/**
 * Dispatch private-queue signaling messages from the server.
 */
async function handleSignalMessage(msg) {
    console.log('[Viewer] Signal message:', msg.type);

    switch (msg.type) {
        case 'VIEWER_READY':
            // Server confirmed we joined; update viewer count
            updateViewerCount(msg.viewerCount);
            break;

        case 'OFFER':
            await handleOffer(msg);
            break;

        case 'ICE':
            await handleIceCandidate(msg);
            break;

        case 'STREAM_NOT_FOUND':
            showState('offline');
            break;

        default:
            console.warn('[Viewer] Unknown message type:', msg.type);
    }
}

/**
 * Handle stream-topic messages (viewer count updates, stream end).
 */
function handleTopicMessage(msg) {
    switch (msg.type) {
        case 'VIEWER_COUNT':
            updateViewerCount(msg.viewerCount);
            break;
        case 'STREAM_ENDED':
            handleStreamEnded();
            break;
    }
}

// ── SDP Negotiation ───────────────────────────────────────────────────────────

/**
 * Receive SDP offer from broadcaster:
 *  1. Create peer connection
 *  2. Set remote description (the offer)
 *  3. Create an answer
 *  4. Set local description
 *  5. Send answer back to broadcaster
 */
async function handleOffer(msg) {
    broadcasterId = msg.senderId;
    console.log('[Viewer] Received offer from broadcaster:', broadcasterId);

    try {
        const pc = createPeerConnection();

        const remoteDesc = JSON.parse(msg.sdp);
        await pc.setRemoteDescription(new RTCSessionDescription(remoteDesc));

        const answer = await pc.createAnswer();
        await pc.setLocalDescription(answer);

        // ── Key fix: wait for ALL ICE candidates (including TURN relay)
        // before sending the answer, so the broadcaster can reach us
        // even across different networks / NATs.
        console.log('[Viewer] Waiting for ICE gathering to complete...');
        await waitForIceGathering(pc);
        console.log('[Viewer] ICE gathering complete. Sending answer with', pc.localDescription.sdp.match(/a=candidate/g)?.length || 0, 'candidates.');

        // Send answer to broadcaster (SDP now contains all relay candidates)
        stompClient.send('/app/signal/answer', {}, JSON.stringify({
            type: 'ANSWER',
            streamId: STREAM_ID,
            senderId: mySessionId,
            targetId: broadcasterId,
            sdp: JSON.stringify(pc.localDescription)
        }));

        console.log('[Viewer] Answer sent to broadcaster');
    } catch (err) {
        console.error('[Viewer] Failed to handle offer:', err);
        document.getElementById('error-message').textContent = 'WebRTC negotiation failed: ' + err.message;
        showState('error');
    }
}

/**
 * Add received ICE candidate to the peer connection.
 */
async function handleIceCandidate(msg) {
    if (!peerConnection) return;
    try {
        const candidate = JSON.parse(msg.candidate);
        await peerConnection.addIceCandidate(new RTCIceCandidate(candidate));
    } catch (err) {
        console.warn('[Viewer] ICE candidate error:', err);
    }
}

// ── Stream Ended ──────────────────────────────────────────────────────────────

/**
 * Broadcaster ended the stream — clean up and show offline state.
 */
function handleStreamEnded() {
    console.log('[Viewer] Stream ended by broadcaster');
    isConnected = false;

    if (peerConnection) {
        peerConnection.close();
        peerConnection = null;
    }

    clearReconnectTimer();
    setLiveBadge(false);
    showState('offline');
    showToast('info', 'Broadcast Ended', 'The broadcaster has ended the stream.');
}

// ── Auto-Reconnect ────────────────────────────────────────────────────────────

/**
 * Schedule an automatic reconnection attempt.
 */
function scheduleReconnect() {
    if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
        showState('error');
        document.getElementById('error-message').textContent =
            'Failed to reconnect after ' + MAX_RECONNECT_ATTEMPTS + ' attempts.';
        return;
    }

    clearReconnectTimer();
    showReconnectBanner(true);

    let countdown = RECONNECT_DELAY_MS / 1000;
    document.getElementById('reconnect-countdown').textContent = countdown;

    reconnectInterval = setInterval(() => {
        countdown--;
        const el = document.getElementById('reconnect-countdown');
        if (el) el.textContent = countdown;
    }, 1000);

    reconnectTimer = setTimeout(async () => {
        clearInterval(reconnectInterval);
        reconnectAttempts++;
        console.log('[Viewer] Reconnecting... attempt', reconnectAttempts);

        // Clean up old connection
        if (stompClient) {
            try { stompClient.disconnect(); } catch (e) { /* ignore */ }
            stompClient = null;
        }
        if (peerConnection) {
            peerConnection.close();
            peerConnection = null;
        }

        // Retry
        await checkAndConnect();
    }, RECONNECT_DELAY_MS);
}

/**
 * Manually retry the connection (called by UI buttons).
 */
async function retryConnection() {
    clearReconnectTimer();
    reconnectAttempts = 0;
    await checkAndConnect();
}

function clearReconnectTimer() {
    if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
    if (reconnectInterval) { clearInterval(reconnectInterval); reconnectInterval = null; }
    showReconnectBanner(false);
}

// ── UI State Management ───────────────────────────────────────────────────────

/**
 * Show one of the four viewer UI states:
 *   'loading' | 'playing' | 'offline' | 'error'
 */
function showState(state) {
    const states = ['loading', 'playing', 'offline', 'error'];
    states.forEach(s => {
        const el = document.getElementById('state-' + s);
        if (el) el.classList.toggle('hidden', s !== state);
    });

    // Show stream info row only when playing
    const infoRow = document.getElementById('stream-info-row');
    if (infoRow) infoRow.classList.toggle('hidden', state !== 'playing');

    // Update nav badge
    const navBadge = document.getElementById('nav-status-badge');
    if (state === 'playing') {
        navBadge.className = 'badge badge-live';
        navBadge.textContent = '🔴 LIVE';
    } else if (state === 'loading') {
        navBadge.className = 'badge badge-waiting';
        navBadge.textContent = '⏳ Connecting...';
    } else {
        navBadge.className = 'badge badge-offline';
        navBadge.textContent = '📴 Offline';
    }
}

function setLiveBadge(live) {
    const badges = [
        document.getElementById('live-badge-nav'),
        document.getElementById('live-badge-video')
    ];
    const viewerChip = document.getElementById('viewer-chip-nav');

    badges.forEach(b => { if (b) b.classList.toggle('hidden', !live); });
    if (viewerChip) viewerChip.classList.toggle('hidden', !live);
}

function updateViewerCount(count) {
    const els = [
        document.getElementById('nav-viewer-count'),
        document.getElementById('video-viewer-count'),
        document.getElementById('stat-viewers')
    ];
    els.forEach(el => { if (el) el.textContent = count; });
}

function showReconnectBanner(show) {
    const banner = document.getElementById('reconnect-banner');
    if (banner) banner.classList.toggle('hidden', !show);
}

/**
 * Copy the share link to clipboard.
 */
async function copyShareLink() {
    try {
        await navigator.clipboard.writeText(window.location.href);
        const btn = document.getElementById('btn-share-copy');
        if (btn) {
            btn.textContent = '✅';
            setTimeout(() => btn.textContent = '📋', 2000);
        }
        showToast('success', 'Link Copied!', 'Share this link with others.');
    } catch (e) {
        showToast('info', 'Copy Manually', 'Select the URL bar and copy it.');
    }
}

// ── Toast ─────────────────────────────────────────────────────────────────────

function showToast(type, title, message, duration = 4000) {
    const icons = { success: '✅', error: '❌', info: 'ℹ️', warning: '⚠️' };
    const container = document.getElementById('toast-container');
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.innerHTML = `
        <span class="toast-icon">${icons[type] || 'ℹ️'}</span>
        <div class="toast-body">
            <div class="toast-title">${title}</div>
            <div class="toast-message">${message}</div>
        </div>
    `;
    container.appendChild(toast);
    setTimeout(() => {
        toast.classList.add('toast-out');
        setTimeout(() => toast.remove(), 320);
    }, duration);
}

// ── Cleanup on Page Unload ────────────────────────────────────────────────────

window.addEventListener('beforeunload', () => {
    clearReconnectTimer();

    if (stompClient && stompClient.connected) {
        stompClient.send('/app/signal/leave', {}, JSON.stringify({
            type: 'LEAVE',
            streamId: STREAM_ID,
            senderId: mySessionId
        }));
        stompClient.disconnect();
    }

    if (peerConnection) {
        peerConnection.close();
    }
});

// ── Start ─────────────────────────────────────────────────────────────────────
init();
