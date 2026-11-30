/**
 * broadcast.js — Broadcaster-side WebRTC & Signaling Logic
 *
 * Flow:
 *   1. User clicks "Enable Camera & Mic" → getUserMedia()
 *   2. Preview shown in local <video> element
 *   3. User clicks "Start Broadcast"
 *      a. POST /api/streams → get streamId
 *      b. Connect to WebSocket signaling server
 *      c. Send JOIN_BROADCASTER message
 *   4. When a viewer joins:
 *      a. Server sends VIEWER_JOINED to broadcaster
 *      b. Broadcaster creates RTCPeerConnection for that viewer
 *      c. Broadcaster adds local tracks to connection
 *      d. Broadcaster creates an SDP offer and sends it to viewer
 *   5. Viewer sends back SDP answer → broadcaster sets remote description
 *   6. ICE candidates exchanged bidirectionally
 *   7. WebRTC P2P connection established — video streams to viewer
 */

'use strict';

// ── State ─────────────────────────────────────────────────────────────────────

/** Active WebRTC peer connections keyed by viewer session ID */
const peerConnections = new Map();

/** Local media stream from getUserMedia */
let localStream = null;

/** STOMP client for signaling */
let stompClient = null;

/** Stream ID assigned by the server */
let currentStreamId = null;

/** Broadcaster's WebSocket session ID (assigned by server via STOMP header) */
let mySessionId = null;

/** Whether we are currently live */
let isLive = false;

/** Viewer count */
let viewerCount = 0;

/**
 * The public base URL of this server (may be a tunnel like https://abc.lhr.life).
 * Fetched from /api/public-url right before broadcast starts.
 */
let publicBaseUrl = window.location.origin;

// ── STUN / ICE Configuration ─────────────────────────────────────────────────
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
 * This bundles ALL relay candidates (TURN) directly into the SDP,
 * avoiding trickle-ICE failures through HTTP tunnels.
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

// ── Camera / Microphone ───────────────────────────────────────────────────────

/**
 * Request camera + microphone access from the browser.
 * On success, show preview; on failure, show an error toast.
 */
async function enableCamera() {
    const placeholder = document.getElementById('camera-placeholder');
    const videoEl    = document.getElementById('local-video');
    const startBtn   = document.getElementById('btn-start-broadcast');
    const toggleCam  = document.getElementById('btn-toggle-camera');
    const toggleMic  = document.getElementById('btn-toggle-mic');

    try {
        placeholder.innerHTML = `
            <div class="spinner"></div>
            <div class="video-placeholder-text">Requesting permissions...</div>
        `;

        // Request video only first (works even without a mic)
        const videoStream = await navigator.mediaDevices.getUserMedia({
            video: { width: { ideal: 1280 }, height: { ideal: 720 }, frameRate: { ideal: 30 } },
            audio: false
        });

        // Optionally try to get microphone audio separately
        let micTrack = null;
        try {
            const audioStream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true }, video: false });
            micTrack = audioStream.getAudioTracks()[0];
        } catch (e) {
            console.warn('No microphone found, continuing with video only:', e.name);
        }

        // Combine into one stream
        const tracks = [...videoStream.getTracks()];
        if (micTrack) tracks.push(micTrack);
        localStream = new MediaStream(tracks);

        videoEl.srcObject = localStream;
        placeholder.classList.add('hidden');

        const hasMic = !!micTrack;
        document.getElementById('preview-label').textContent = hasMic ? 'Camera + Mic Ready' : '📷 Camera Ready (no mic)';
        document.getElementById('preview-label').className = 'badge badge-success';

        // Enable controls
        startBtn.disabled  = false;
        toggleCam.disabled = false;
        toggleMic.disabled = !hasMic;

        showToast('success', 'Camera Ready', hasMic ? 'Camera and microphone are active.' : 'Camera active — no microphone detected.');

    } catch (err) {
        console.error('getUserMedia error:', err);

        let msg = 'Could not access camera or microphone.';
        let showScreenShareOption = false;

        if (err.name === 'NotAllowedError')  { msg = 'Permission denied. Please allow camera and microphone access in your browser settings.'; }
        if (err.name === 'NotFoundError')    { msg = 'No camera or microphone found on this device.'; showScreenShareOption = true; }
        if (err.name === 'NotReadableError') { msg = 'Camera or microphone is in use by another app. Close Teams, Zoom, or similar apps.'; showScreenShareOption = true; }

        showPlaceholderControls(msg, "🚫");

        showToast('error', 'Permission Error', msg);
    }
}

/**
 * Use getDisplayMedia() to capture the screen as a broadcast source.
 * Works even without a physical camera.
 */
async function enableScreenShare() {
    const placeholder = document.getElementById('camera-placeholder');
    const videoEl    = document.getElementById('local-video');
    const startBtn   = document.getElementById('btn-start-broadcast');
    const toggleCam  = document.getElementById('btn-toggle-camera');
    const toggleMic  = document.getElementById('btn-toggle-mic');

    try {
        placeholder.innerHTML = `
            <div class="spinner"></div>
            <div class="video-placeholder-text">Select a screen or window to share...</div>
        `;

        // Capture screen video
        const screenStream = await navigator.mediaDevices.getDisplayMedia({
            video: { frameRate: { ideal: 30 } },
            audio: true   // capture system audio if browser supports it
        });

        // Try to also get microphone audio and mix it in
        let micStream = null;
        try {
            micStream = await navigator.mediaDevices.getUserMedia({ audio: true, video: false });
        } catch (e) {
            console.warn('No mic available, broadcasting screen audio only:', e);
        }

        // Combine tracks into a single MediaStream
        const tracks = [...screenStream.getTracks()];
        if (micStream) tracks.push(...micStream.getAudioTracks());
        localStream = new MediaStream(tracks);

        videoEl.srcObject = localStream;
        placeholder.classList.add('hidden');
        document.getElementById('preview-label').textContent = '🖥️ Screen Share Ready';
        document.getElementById('preview-label').className = 'badge badge-success';

        // Update camera toggle to reflect screen share mode
        toggleCam.textContent = '🖥️ Screen On';
        toggleCam.disabled = false;
        toggleMic.disabled = micStream ? false : true;

        startBtn.disabled = false;

        // If user stops screen share from browser UI, reset the page
        screenStream.getVideoTracks()[0].addEventListener('ended', () => {
            showToast('warning', 'Screen Share Ended', 'Screen sharing was stopped.');
            resetToPlaceholder();
        });

        showToast('success', 'Screen Share Ready', 'Your screen is ready to broadcast!');

    } catch (err) {
        console.error('getDisplayMedia error:', err);
        let msg = 'Screen share was cancelled or not supported.';
        if (err.name === 'NotAllowedError') msg = 'You cancelled the screen share selection.';

        showPlaceholderControls(msg, "🖥️");
        showToast('error', 'Screen Share Failed', msg);
    }
}

/**
 * Reset video preview to initial placeholder state.
 */
function resetToPlaceholder() {
    if (localStream) {
        localStream.getTracks().forEach(t => t.stop());
        localStream = null;
    }
    const videoEl = document.getElementById('local-video');
    videoEl.srcObject = null;
    videoEl.controls = false;
    if (videoEl.src && videoEl.src.startsWith('blob:')) {
        URL.revokeObjectURL(videoEl.src);
    }
    videoEl.removeAttribute('src');

    const fileInput = document.getElementById('video-file-input');
    if (fileInput) fileInput.value = '';

    showPlaceholderControls("Camera not started", "📷");

    document.getElementById('preview-label').textContent = 'Initializing...';
    document.getElementById('preview-label').className = 'badge badge-waiting';
    document.getElementById('btn-start-broadcast').disabled = true;
    document.getElementById('btn-toggle-camera').disabled = true;
    document.getElementById('btn-toggle-mic').disabled = true;
    document.getElementById('btn-toggle-camera').textContent = '📷 Camera On';
    document.getElementById('btn-toggle-camera').style.opacity = '1';
    document.getElementById('btn-toggle-mic').textContent = '🎤 Mic On';
    document.getElementById('btn-toggle-mic').style.opacity = '1';
}

/**
 * Toggle camera video track on/off.
 */
function toggleCamera() {
    if (!localStream) return;
    const tracks = localStream.getVideoTracks();
    const btn = document.getElementById('btn-toggle-camera');
    if (tracks.length === 0) return;
    const enabled = !tracks[0].enabled;
    tracks.forEach(t => t.enabled = enabled);
    btn.textContent = enabled ? '📷 Camera On' : '📷 Camera Off';
    btn.style.opacity = enabled ? '1' : '0.6';
}

/**
 * Toggle microphone audio track on/off.
 */
function toggleMic() {
    if (!localStream) return;
    const tracks = localStream.getAudioTracks();
    const btn = document.getElementById('btn-toggle-mic');
    if (tracks.length === 0) return;
    const enabled = !tracks[0].enabled;
    tracks.forEach(t => t.enabled = enabled);
    btn.textContent = enabled ? '🎤 Mic On' : '🎤 Mic Off';
    btn.style.opacity = enabled ? '1' : '0.6';
}

/**
 * Render the consolidated stream source selection controls in the camera placeholder.
 */
function showPlaceholderControls(message, statusIcon = "📷") {
    const placeholder = document.getElementById('camera-placeholder');
    placeholder.classList.remove('hidden');
    placeholder.innerHTML = `
        <div class="video-placeholder-icon">${statusIcon}</div>
        <div class="video-placeholder-text" style="${statusIcon === '🚫' ? 'color:var(--color-error); margin-bottom:0.5rem;' : ''}">${message}</div>
        <div style="display:flex; gap:0.75rem; flex-wrap:wrap; justify-content:center;">
            <button class="btn btn-primary" id="btn-enable-camera" onclick="enableCamera()">
                📷 Enable Camera &amp; Mic
            </button>
            <button class="btn btn-secondary" onclick="enableScreenShare()">
                🖥️ Share Screen
            </button>
            <button class="btn btn-secondary" onclick="triggerOfflineVideoSelect()">
                🎞️ Stream Offline Video
            </button>
        </div>
    `;
}

/**
 * Trigger the hidden file input element to let the user select a video file.
 */
function triggerOfflineVideoSelect() {
    document.getElementById('video-file-input').click();
}

/**
 * Handle selection of local offline video file.
 */
function handleOfflineVideoSelected(event) {
    const file = event.target.files[0];
    if (!file) return;

    const placeholder = document.getElementById('camera-placeholder');
    const videoEl    = document.getElementById('local-video');
    const startBtn   = document.getElementById('btn-start-broadcast');
    const toggleCam  = document.getElementById('btn-toggle-camera');
    const toggleMic  = document.getElementById('btn-toggle-mic');

    placeholder.innerHTML = `
        <div class="spinner"></div>
        <div class="video-placeholder-text">Loading video file...</div>
    `;

    // Revoke any previous object URLs to prevent leaks
    if (videoEl.src && videoEl.src.startsWith('blob:')) {
        URL.revokeObjectURL(videoEl.src);
    }
    videoEl.srcObject = null;

    const fileUrl = URL.createObjectURL(file);
    videoEl.src = fileUrl;
    videoEl.loop = true;
    videoEl.muted = true; // Mute locally to prevent feedback echo

    videoEl.oncanplay = () => {
        // Once video is ready, start playing and capture the stream
        videoEl.play().then(() => {
            let stream;
            if (videoEl.captureStream) {
                stream = videoEl.captureStream();
            } else if (videoEl.mozCaptureStream) {
                stream = videoEl.mozCaptureStream();
            } else {
                showToast('error', 'Unsupported Browser', 'Your browser does not support captureStream() for video playback.');
                resetToPlaceholder();
                return;
            }

            localStream = stream;

            placeholder.classList.add('hidden');
            document.getElementById('preview-label').textContent = '🎞️ Video File Ready';
            document.getElementById('preview-label').className = 'badge badge-success';

            // Show video playback controls in the preview so user can seek/pause
            videoEl.controls = true;

            // Enable start button
            startBtn.disabled  = false;

            // Disable toggle buttons as they control camera/mic tracks, not file playback
            toggleCam.disabled = true;
            toggleMic.disabled = true;
            toggleCam.textContent = '📷 Camera On';
            toggleMic.textContent = '🎤 Mic On';

            showToast('success', 'Video Loaded', `"${file.name}" is ready to stream!`);
        }).catch(err => {
            console.error('Error playing video file:', err);
            showToast('error', 'Playback Failed', 'Could not play the selected video file.');
            resetToPlaceholder();
        });
        
        // Remove the handler to avoid triggering multiple times
        videoEl.oncanplay = null;
    };
}

// ── Broadcast Lifecycle ───────────────────────────────────────────────────────

/**
 * Start the broadcast:
 *  1. Create stream via REST API
 *  2. Connect to WebSocket signaling
 *  3. Register as BROADCASTER
 */
async function startBroadcast() {
    if (!localStream) {
        showToast('error', 'No Camera', 'Please enable camera first.');
        return;
    }
    if (isLive) return;

    const startBtn = document.getElementById('btn-start-broadcast');
    startBtn.disabled = true;
    startBtn.textContent = '⏳ Starting...';

    try {
        // Step 1: Resolve the public URL (works behind localhost.run / ngrok / any tunnel)
        try {
            const urlRes = await fetch('/api/public-url');
            if (urlRes.ok) {
                const urlData = await urlRes.json();
                publicBaseUrl = urlData.publicUrl || window.location.origin;

                if (!urlData.isTunneled) {
                    // Warn the user that the link will only work on local network
                    showTunnelWarning();
                } else {
                    hideTunnelWarning();
                }
            }
        } catch (e) {
            console.warn('[Broadcaster] Could not resolve public URL, using window.location.origin:', e);
        }

        // Step 2: Create stream via REST
        const res = await fetch('/api/streams', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ broadcasterId: 'browser-' + Date.now() })
        });

        if (!res.ok) throw new Error('Failed to create stream: ' + res.status);
        const data = await res.json();
        currentStreamId = data.streamId;

        // Step 3: Connect signaling WebSocket
        connectSignaling();

    } catch (err) {
        console.error('startBroadcast error:', err);
        showToast('error', 'Start Failed', err.message || 'Could not start broadcast.');
        startBtn.disabled = false;
        startBtn.textContent = '🔴 Start Broadcast';
    }
}

/**
 * Connect to the STOMP WebSocket signaling server.
 * After connection, register as a broadcaster for the current stream.
 */
function connectSignaling() {
    const socket = new SockJS('/ws');
    stompClient = Stomp.over(socket);
    stompClient.debug = null; // suppress verbose logs

    stompClient.connect({}, (frame) => {
        // Extract session ID from STOMP headers
        mySessionId = frame.headers['user-name'] || ('b-' + Date.now());
        console.log('[Broadcaster] Connected. Session:', mySessionId);

        // Subscribe to our private queue for incoming signaling messages
        stompClient.subscribe('/user/queue/signal', (msg) => {
            handleSignalMessage(JSON.parse(msg.body));
        });

        // Subscribe to stream topic for viewer count updates
        stompClient.subscribe('/topic/stream/' + currentStreamId, (msg) => {
            handleTopicMessage(JSON.parse(msg.body));
        });

        // Announce presence as broadcaster
        stompClient.send('/app/signal/join', {}, JSON.stringify({
            type: 'JOIN_BROADCASTER',
            streamId: currentStreamId,
            senderId: mySessionId
        }));

        // Update UI to LIVE state
        setLiveState(true);

    }, (error) => {
        console.error('[Broadcaster] WebSocket error:', error);
        showToast('error', 'Connection Failed', 'Could not connect to signaling server.');
        resetBroadcastUI();
    });
}

/**
 * Update UI to reflect LIVE or STOPPED state.
 */
function setLiveState(live) {
    isLive = live;
    const startBtn = document.getElementById('btn-start-broadcast');
    const stopBtn  = document.getElementById('btn-stop-broadcast');
    const copyBtn  = document.getElementById('btn-copy-link-2');
    const linkCard = document.getElementById('link-card');
    const liveBadge = document.getElementById('live-badge-preview');
    const viewerChip = document.getElementById('preview-viewer-chip');
    const navBadge  = document.getElementById('nav-status-badge');
    const statusBadge = document.getElementById('status-badge');
    const streamIdDisplay = document.getElementById('stream-id-display');
    const streamIdText = document.getElementById('stream-id-text');

    if (live) {
        startBtn.classList.add('hidden');
        stopBtn.classList.remove('hidden');
        copyBtn.classList.remove('hidden');
        liveBadge.classList.remove('hidden');
        viewerChip.classList.remove('hidden');

        linkCard.style.display = 'block';
        streamIdDisplay.classList.remove('hidden');

        const link = publicBaseUrl + '/watch/' + currentStreamId;
        document.getElementById('broadcast-link-text').textContent = link;
        streamIdText.textContent = currentStreamId;

        statusBadge.className = 'badge badge-live';
        statusBadge.textContent = '🔴 LIVE';
        navBadge.className = 'badge badge-live';
        navBadge.textContent = '🔴 LIVE';

        showToast('success', 'Broadcast Started!',
            'Share the link with viewers. Stream ID: ' + currentStreamId);

    } else {
        startBtn.classList.remove('hidden');
        startBtn.disabled = false;
        startBtn.textContent = '🔴 Start Broadcast';
        stopBtn.classList.add('hidden');
        copyBtn.classList.add('hidden');
        liveBadge.classList.add('hidden');
        viewerChip.classList.add('hidden');

        statusBadge.className = 'badge badge-offline';
        statusBadge.textContent = '⏹ Stopped';
        navBadge.className = 'badge badge-offline';
        navBadge.textContent = '⏹ Stopped';
    }
}

// ── Confirm Stop Dialog ───────────────────────────────────────────────────────

function confirmStopBroadcast() {
    document.getElementById('modal-viewer-count').textContent = viewerCount;
    document.getElementById('stop-modal').classList.add('active');
}

function closeStopModal() {
    document.getElementById('stop-modal').classList.remove('active');
}

// Close modal on overlay click
document.getElementById('stop-modal').addEventListener('click', (e) => {
    if (e.target === e.currentTarget) closeStopModal();
});

/**
 * Stop the broadcast:
 *  1. Send LEAVE signal to all peers
 *  2. Close all peer connections
 *  3. Delete stream via REST
 *  4. Disconnect WebSocket
 *  5. Stop media tracks
 */
async function stopBroadcast() {
    closeStopModal();
    if (!isLive) return;

    // Signal leave
    if (stompClient && stompClient.connected) {
        stompClient.send('/app/signal/leave', {}, JSON.stringify({
            type: 'LEAVE',
            streamId: currentStreamId,
            senderId: mySessionId
        }));
    }

    // Close all peer connections
    peerConnections.forEach((pc, viewerId) => {
        pc.close();
        console.log('[Broadcaster] Closed peer connection to', viewerId);
    });
    peerConnections.clear();

    // Remove stream via REST
    if (currentStreamId) {
        try {
            await fetch('/api/streams/' + currentStreamId, { method: 'DELETE' });
        } catch (e) { /* ignore */ }
    }

    // Disconnect WebSocket
    if (stompClient) {
        try { stompClient.disconnect(); } catch (e) { /* ignore */ }
        stompClient = null;
    }

    // Stop media
    if (localStream) {
        localStream.getTracks().forEach(t => t.stop());
        localStream = null;
    }
    const videoEl = document.getElementById('local-video');
    videoEl.srcObject = null;
    videoEl.controls = false;
    if (videoEl.src && videoEl.src.startsWith('blob:')) {
        URL.revokeObjectURL(videoEl.src);
    }
    videoEl.removeAttribute('src');

    const fileInput = document.getElementById('video-file-input');
    if (fileInput) fileInput.value = '';

    showPlaceholderControls("Camera stopped", "📷");

    // Reset state
    currentStreamId = null;
    mySessionId = null;
    viewerCount = 0;
    updateViewerCountUI(0);

    setLiveState(false);
    document.getElementById('btn-toggle-camera').disabled = true;
    document.getElementById('btn-toggle-mic').disabled = true;
    document.getElementById('preview-label').textContent = 'Initializing...';
    document.getElementById('preview-label').className = 'badge badge-waiting';
    document.getElementById('link-card').style.display = 'none';
    document.getElementById('stream-id-display').classList.add('hidden');

    showToast('info', 'Broadcast Stopped', 'Your live stream has ended.');
}

function resetBroadcastUI() {
    const startBtn = document.getElementById('btn-start-broadcast');
    startBtn.disabled = false;
    startBtn.textContent = '🔴 Start Broadcast';
}

// ── WebRTC Peer Connection ────────────────────────────────────────────────────

/**
 * Create a new RTCPeerConnection for a viewer and initiate the offer.
 *
 * @param {string} viewerId - WebSocket session ID of the viewer
 */
async function createPeerConnectionForViewer(viewerId) {
    console.log('[Broadcaster] Creating peer connection for viewer:', viewerId);

    const pc = new RTCPeerConnection(ICE_CONFIG);
    peerConnections.set(viewerId, pc);

    // Add all local tracks (video + audio) to the connection
    localStream.getTracks().forEach(track => {
        pc.addTrack(track, localStream);
    });

    // Send ICE candidates to the viewer as they are discovered
    pc.onicecandidate = (event) => {
        if (event.candidate) {
            stompClient.send('/app/signal/ice', {}, JSON.stringify({
                type: 'ICE',
                streamId: currentStreamId,
                senderId: mySessionId,
                targetId: viewerId,
                candidate: JSON.stringify(event.candidate)
            }));
        }
    };

    // Handle connection state changes
    pc.onconnectionstatechange = () => {
        console.log('[Broadcaster] PC state for', viewerId, ':', pc.connectionState);
        if (pc.connectionState === 'failed' || pc.connectionState === 'disconnected') {
            // Clean up failed connection
            pc.close();
            peerConnections.delete(viewerId);
        }
    };

    // Create SDP offer
    const offer = await pc.createOffer({
        offerToReceiveVideo: false,
        offerToReceiveAudio: false
    });
    await pc.setLocalDescription(offer);

    // ── Key fix: wait for ALL ICE candidates (including TURN relay) to be
    // gathered before sending the offer. This embeds relay candidates directly
    // in the SDP so the viewer can connect even across different networks.
    console.log('[Broadcaster] Waiting for ICE gathering to complete...');
    await waitForIceGathering(pc);
    console.log('[Broadcaster] ICE gathering complete. Sending offer with', pc.localDescription.sdp.match(/a=candidate/g)?.length || 0, 'candidates.');

    // Send offer to viewer (SDP now contains all relay candidates)
    stompClient.send('/app/signal/offer', {}, JSON.stringify({
        type: 'OFFER',
        streamId: currentStreamId,
        senderId: mySessionId,
        targetId: viewerId,
        sdp: JSON.stringify(pc.localDescription)
    }));

    console.log('[Broadcaster] Offer sent to viewer:', viewerId);
}

// ── Signaling Message Handlers ────────────────────────────────────────────────

/**
 * Dispatch incoming private-queue signaling messages.
 */
async function handleSignalMessage(msg) {
    console.log('[Broadcaster] Signal message:', msg.type, 'from', msg.senderId);

    switch (msg.type) {
        case 'VIEWER_JOINED':
            await handleViewerJoined(msg);
            break;
        case 'VIEWER_LEFT':
            handleViewerLeft(msg);
            break;
        case 'ANSWER':
            await handleAnswer(msg);
            break;
        case 'ICE':
            await handleIceCandidate(msg);
            break;
        default:
            console.warn('[Broadcaster] Unknown message type:', msg.type);
    }
}

/**
 * Handle viewer count updates from the stream topic.
 */
function handleTopicMessage(msg) {
    if (msg.type === 'VIEWER_COUNT') {
        updateViewerCountUI(msg.viewerCount);
    }
}

/**
 * A new viewer has joined the stream — create a peer connection and send offer.
 */
async function handleViewerJoined(msg) {
    const viewerId = msg.senderId;
    viewerCount = msg.viewerCount;
    updateViewerCountUI(viewerCount);

    showToast('info', 'Viewer Joined', 'A new viewer connected. Total: ' + viewerCount);

    try {
        await createPeerConnectionForViewer(viewerId);
    } catch (err) {
        console.error('[Broadcaster] Failed to create offer for viewer:', viewerId, err);
    }
}

/**
 * A viewer has left — clean up their peer connection.
 */
function handleViewerLeft(msg) {
    const viewerId = msg.senderId;
    viewerCount = msg.viewerCount;
    updateViewerCountUI(viewerCount);

    const pc = peerConnections.get(viewerId);
    if (pc) {
        pc.close();
        peerConnections.delete(viewerId);
    }
}

/**
 * Handle SDP answer from a viewer — complete the WebRTC handshake.
 */
async function handleAnswer(msg) {
    const viewerId = msg.senderId;
    const pc = peerConnections.get(viewerId);

    if (!pc) {
        console.warn('[Broadcaster] No peer connection found for viewer:', viewerId);
        return;
    }

    try {
        const remoteDesc = JSON.parse(msg.sdp);
        await pc.setRemoteDescription(new RTCSessionDescription(remoteDesc));
        console.log('[Broadcaster] Remote description set for viewer:', viewerId);
    } catch (err) {
        console.error('[Broadcaster] Failed to set remote description:', err);
    }
}

/**
 * Handle an ICE candidate from a viewer.
 */
async function handleIceCandidate(msg) {
    const viewerId = msg.senderId;
    const pc = peerConnections.get(viewerId);

    if (!pc) return;

    try {
        const candidate = JSON.parse(msg.candidate);
        await pc.addIceCandidate(new RTCIceCandidate(candidate));
    } catch (err) {
        console.warn('[Broadcaster] ICE candidate error:', err);
    }
}

// ── UI Helpers ────────────────────────────────────────────────────────────────

function updateViewerCountUI(count) {
    viewerCount = count;
    document.getElementById('stat-viewers').textContent = count;
    document.getElementById('preview-viewer-count').textContent = count;
}

/**
 * Copy the broadcast watch link to the clipboard.
 */
async function copyBroadcastLink() {
    if (!currentStreamId) return;
    const link = publicBaseUrl + '/watch/' + currentStreamId;
    try {
        await navigator.clipboard.writeText(link);
        const btns = [
            document.getElementById('btn-copy-link'),
            document.getElementById('btn-copy-link-2')
        ];
        btns.forEach(btn => {
            if (btn) {
                const original = btn.innerHTML;
                btn.innerHTML = '✅ Copied!';
                btn.classList.add('btn-copy-success');
                setTimeout(() => {
                    btn.innerHTML = original;
                    btn.classList.remove('btn-copy-success');
                }, 2000);
            }
        });
        showToast('success', 'Link Copied!', 'Share this link with your viewers.');
    } catch (err) {
        // Fallback: select text
        const textEl = document.getElementById('broadcast-link-text');
        const range = document.createRange();
        range.selectNode(textEl);
        window.getSelection().removeAllRanges();
        window.getSelection().addRange(range);
        showToast('info', 'Copy Manually', 'Press Ctrl+C to copy the highlighted link.');
    }
}

// ── Toast Notifications ───────────────────────────────────────────────────────

/**
 * Show a toast notification.
 * @param {'success'|'error'|'info'|'warning'} type
 * @param {string} title
 * @param {string} message
 * @param {number} [duration=4000]
 */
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

// ── Init ──────────────────────────────────────────────────────────────────────

/**
 * Show a banner warning the user that they are broadcasting locally only.
 * Any device not on the same WiFi network will not be able to watch.
 */
function showTunnelWarning() {
    let banner = document.getElementById('tunnel-warning-banner');
    if (banner) { banner.style.display = 'flex'; return; }

    banner = document.createElement('div');
    banner.id = 'tunnel-warning-banner';
    banner.style.cssText = [
        'position:fixed', 'bottom:5.5rem', 'left:50%', 'transform:translateX(-50%)',
        'background:linear-gradient(135deg,#f59e0b,#d97706)',
        'color:#1a1a1a', 'padding:0.75rem 1.5rem',
        'border-radius:12px', 'font-size:0.85rem', 'font-weight:600',
        'box-shadow:0 4px 20px rgba(0,0,0,0.4)',
        'display:flex', 'align-items:center', 'gap:0.75rem',
        'z-index:9999', 'max-width:600px', 'text-align:center',
        'animation:fadeInUp 0.4s ease'
    ].join(';');
    banner.innerHTML = `
        <span style="font-size:1.2rem">⚠️</span>
        <span>
            <strong>Local network only!</strong>
            Only devices on the same Wi-Fi can watch. To share globally,
            close this and run <code style="background:rgba(0,0,0,0.15);padding:2px 6px;border-radius:4px;">start-global.bat</code> — then broadcast from that window.
        </span>
        <button onclick="hideTunnelWarning()" style="background:none;border:none;cursor:pointer;font-size:1rem;opacity:0.7;padding:0 4px;">✕</button>
    `;
    document.body.appendChild(banner);
}

function hideTunnelWarning() {
    const banner = document.getElementById('tunnel-warning-banner');
    if (banner) banner.style.display = 'none';
}

// Warn user before leaving page if broadcast is active
window.addEventListener('beforeunload', (e) => {
    if (isLive) {
        e.preventDefault();
        e.returnValue = 'Your broadcast is still live. Are you sure you want to leave?';
    }
});
