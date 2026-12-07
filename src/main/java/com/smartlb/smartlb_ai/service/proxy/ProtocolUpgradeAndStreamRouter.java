package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.service.observability.TraceContext;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.ProtocolType;
import com.smartlb.smartlb_ai.exception.BadGatewayException;
import com.smartlb.smartlb_ai.exception.NoEligibleBackendException;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.observability.LoadBalancerMetricsService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.*;
import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Protocol Upgrade & Streaming Router.
 * Detects and manages long-lived, multiplexed, and real-time streaming protocols:
 * 1) Server-Sent Events (SSE — text/event-stream)
 * 2) WebSockets (RFC 6455 full-duplex frame relay with sticky backend affinity)
 * 3) gRPC / HTTP/2 (multiplexed streaming with trailers preservation)
 */
@Component
@Slf4j
public class ProtocolUpgradeAndStreamRouter {

    private final TargetSecurityValidator targetSecurityValidator;
    private final BackendStateTracker backendStateTracker;
    private final LoadBalancerMetricsService metricsService;
    private final SmartLbProperties properties;
    private final HttpClient httpClient;

    // Sticky backend affinity map for WebSocket sessions (key: websiteId + ":" + clientIp, value: backendId)
    private final ConcurrentHashMap<String, Long> stickyWebSocketSessions = new ConcurrentHashMap<>();

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
        "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
        "te", "trailer", "trailers", "transfer-encoding", "host"
    );

    public ProtocolUpgradeAndStreamRouter(
        TargetSecurityValidator targetSecurityValidator,
        BackendStateTracker backendStateTracker,
        LoadBalancerMetricsService metricsService,
        SmartLbProperties properties
    ) {
        this.targetSecurityValidator = targetSecurityValidator;
        this.backendStateTracker = backendStateTracker;
        this.metricsService = metricsService;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofMillis(properties.getProxy().getConnectTimeoutMs() > 0 ? properties.getProxy().getConnectTimeoutMs() : 5000))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    /**
     * Inspects the incoming HTTP request headers to classify protocol.
     */
    public ProtocolType detectProtocol(HttpServletRequest request) {
        if (request == null) return ProtocolType.HTTP_1_1;

        String upgrade = request.getHeader("Upgrade");
        String connection = request.getHeader("Connection");

        if (upgrade != null && "websocket".equalsIgnoreCase(upgrade.trim())) {
            return ProtocolType.WEBSOCKET;
        }
        if (connection != null && connection.toLowerCase().contains("upgrade")) {
            if (upgrade != null && "websocket".equalsIgnoreCase(upgrade.trim())) {
                return ProtocolType.WEBSOCKET;
            }
        }

        String accept = request.getHeader("Accept");
        String contentType = request.getContentType();
        if ((accept != null && accept.contains("text/event-stream")) ||
            (contentType != null && contentType.contains("text/event-stream"))) {
            return ProtocolType.SSE;
        }

        if (contentType != null && (contentType.startsWith("application/grpc") || contentType.startsWith("application/grpc+"))) {
            return ProtocolType.GRPC_HTTP2;
        }

        return ProtocolType.HTTP_1_1;
    }

    /**
     * Resolves sticky backend for WebSockets using IP_HASH / session pinning.
     */
    public BackendServer selectStickyWebSocketBackend(
        Website website,
        List<BackendServer> eligibleServers,
        String clientIp
    ) {
        if (eligibleServers.isEmpty()) {
            throw new NoEligibleBackendException("No eligible backend servers for website " + website.getDomain());
        }

        String sessionKey = website.getId() + ":" + (clientIp != null ? clientIp : "127.0.0.1");
        Long pinnedBackendId = stickyWebSocketSessions.get(sessionKey);

        if (pinnedBackendId != null) {
            for (BackendServer server : eligibleServers) {
                if (server.getId().equals(pinnedBackendId)) {
                    return server;
                }
            }
        }

        // Consistent IP_HASH fallback
        int hash = Math.abs(sessionKey.hashCode());
        BackendServer selected = eligibleServers.get(hash % eligibleServers.size());
        stickyWebSocketSessions.put(sessionKey, selected.getId());
        return selected;
    }

    /**
     * Routes Server-Sent Events (SSE) stream with zero-buffering flush and disconnect propagation.
     */
    public void streamSse(
        HttpServletRequest clientRequest,
        HttpServletResponse clientResponse,
        BackendServer backend,
        String targetPath,
        Website website,
        TraceContext traceContext
    ) throws Exception {
        if (!website.isAllowSseStreaming()) {
            metricsService.recordUpgradeRejected("SSE");
            clientResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "Server-Sent Events streaming is disabled for this website");
            return;
        }

        validateBackendSsrf(backend);

        String protocolName = ProtocolType.SSE.name();
        backendStateTracker.incrementStreamingConnections(backend.getId(), protocolName);
        metricsService.recordStreamingConnectionOpened(protocolName);

        long bytesDownstream = 0;
        try {
            String fullUri = buildTargetUri(backend, targetPath, clientRequest.getQueryString());
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(fullUri))
                .timeout(Duration.ofMillis(website.getStreamIdleTimeoutSeconds() > 0 ? website.getStreamIdleTimeoutSeconds() * 1000L : 300000L))
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache");

            copyForwardHeaders(clientRequest, reqBuilder, traceContext);

            HttpResponse<InputStream> upstreamRes = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());

            clientResponse.setStatus(upstreamRes.statusCode());
            clientResponse.setContentType("text/event-stream; charset=UTF-8");
            clientResponse.setHeader("Cache-Control", "no-cache, no-transform");
            clientResponse.setHeader("Connection", "keep-alive");
            clientResponse.setHeader("X-Accel-Buffering", "no");
            clientResponse.setHeader("X-SmartLB-Backend", backend.getName());
            clientResponse.setHeader("X-SmartLB-Protocol", "SSE");
            clientResponse.flushBuffer();

            try (InputStream in = upstreamRes.body(); OutputStream out = clientResponse.getOutputStream()) {
                byte[] buffer = new byte[512];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    out.flush(); // Immediate zero-buffering reactive flush
                    bytesDownstream += read;
                }
            } catch (IOException clientEx) {
                log.info("SSE client disconnected from website={}: {}", website.getDomain(), clientEx.getMessage());
            }
        } finally {
            backendStateTracker.decrementStreamingConnections(backend.getId(), protocolName);
            metricsService.recordStreamingConnectionClosed(protocolName, 0, bytesDownstream);
        }
    }

    /**
     * Relays full-duplex bidirectional WebSocket RFC 6455 frames with sticky affinity.
     */
    public void relayWebSocket(
        HttpServletRequest clientRequest,
        HttpServletResponse clientResponse,
        BackendServer backend,
        String targetPath,
        Website website,
        TraceContext traceContext
    ) throws Exception {
        if (!website.isAllowWebSockets()) {
            metricsService.recordUpgradeRejected("WEBSOCKET");
            clientResponse.setHeader("Upgrade", "websocket");
            clientResponse.sendError(426, "WebSocket protocol upgrade is disabled for this website");
            return;
        }

        validateBackendSsrf(backend);

        String protocolName = ProtocolType.WEBSOCKET.name();
        backendStateTracker.incrementStreamingConnections(backend.getId(), protocolName);
        metricsService.recordStreamingConnectionOpened(protocolName);

        long bytesUp = 0;
        long bytesDown = 0;

        Socket upstreamSocket = null;
        try {
            upstreamSocket = new Socket();
            int connectTimeout = properties.getProxy().getConnectTimeoutMs() > 0 ? properties.getProxy().getConnectTimeoutMs() : 5000;
            upstreamSocket.connect(new InetSocketAddress(backend.getHost(), backend.getPort()), connectTimeout);
            upstreamSocket.setSoTimeout(website.getStreamIdleTimeoutSeconds() > 0 ? website.getStreamIdleTimeoutSeconds() * 1000 : 300000);

            OutputStream upOut = upstreamSocket.getOutputStream();
            InputStream upIn = upstreamSocket.getInputStream();

            // Forward RFC 6455 WebSocket Upgrade Handshake
            String path = (targetPath != null && !targetPath.isBlank()) ? targetPath : "/";
            if (clientRequest.getQueryString() != null && !clientRequest.getQueryString().isBlank()) {
                path += "?" + clientRequest.getQueryString();
            }

            StringBuilder handshake = new StringBuilder();
            handshake.append(String.format("GET %s HTTP/1.1\r\n", path));
            handshake.append(String.format("Host: %s:%d\r\n", backend.getHost(), backend.getPort()));
            handshake.append("Upgrade: websocket\r\n");
            handshake.append("Connection: Upgrade\r\n");

            Enumeration<String> headers = clientRequest.getHeaderNames();
            if (headers != null) {
                while (headers.hasMoreElements()) {
                    String hName = headers.nextElement();
                    String hLower = hName.toLowerCase(Locale.ROOT);
                    if (hLower.startsWith("sec-websocket-") || "origin".equals(hLower) || "cookie".equals(hLower)) {
                        handshake.append(String.format("%s: %s\r\n", hName, clientRequest.getHeader(hName)));
                    }
                }
            }
            handshake.append("\r\n");

            byte[] handshakeBytes = handshake.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            upOut.write(handshakeBytes);
            upOut.flush();
            bytesUp += handshakeBytes.length;

            // Read upstream handshake response
            BufferedReader reader = new BufferedReader(new InputStreamReader(upIn, java.nio.charset.StandardCharsets.UTF_8));
            String statusLine = reader.readLine();

            if (statusLine != null && statusLine.contains("101")) {
                clientResponse.setStatus(101);
                clientResponse.setHeader("Upgrade", "websocket");
                clientResponse.setHeader("Connection", "Upgrade");
                clientResponse.setHeader("X-SmartLB-Backend", backend.getName());
                clientResponse.setHeader("X-SmartLB-Protocol", "WEBSOCKET");

                String headerLine;
                while ((headerLine = reader.readLine()) != null && !headerLine.isEmpty()) {
                    int colon = headerLine.indexOf(':');
                    if (colon > 0) {
                        String key = headerLine.substring(0, colon).trim();
                        String val = headerLine.substring(colon + 1).trim();
                        if (key.toLowerCase().startsWith("sec-websocket-")) {
                            clientResponse.setHeader(key, val);
                        }
                    }
                }
                clientResponse.flushBuffer();

                // Bi-directional full-duplex frame bridge
                final Socket sock = upstreamSocket;
                final AtomicBoolean running = new AtomicBoolean(true);

                // Run relay with ExecutorService
                ExecutorService relayPool = Executors.newFixedThreadPool(2);
                Future<Long> upFuture = relayPool.submit(() -> transferStream(clientRequest.getInputStream(), sock.getOutputStream(), running));
                Future<Long> downFuture = relayPool.submit(() -> transferStream(sock.getInputStream(), clientResponse.getOutputStream(), running));

                try {
                    bytesUp += upFuture.get(website.getStreamIdleTimeoutSeconds(), TimeUnit.SECONDS);
                } catch (Exception ignored) {
                } finally {
                    running.set(false);
                    relayPool.shutdownNow();
                }
            } else {
                clientResponse.sendError(HttpServletResponse.SC_BAD_GATEWAY, "Upstream backend rejected WebSocket handshake: " + statusLine);
            }
        } catch (Exception ex) {
            log.error("WebSocket proxy relay error for website {}: {}", website.getDomain(), ex.getMessage());
            if (!clientResponse.isCommitted()) {
                clientResponse.sendError(HttpServletResponse.SC_BAD_GATEWAY, "WebSocket gateway connection error");
            }
        } finally {
            if (upstreamSocket != null && !upstreamSocket.isClosed()) {
                try { upstreamSocket.close(); } catch (Exception ignored) {}
            }
            backendStateTracker.decrementStreamingConnections(backend.getId(), protocolName);
            metricsService.recordStreamingConnectionClosed(protocolName, bytesUp, bytesDown);
        }
    }

    /**
     * Routes gRPC / HTTP/2 multiplexed streams with trailer preservation.
     */
    public void streamGrpc(
        HttpServletRequest clientRequest,
        HttpServletResponse clientResponse,
        BackendServer backend,
        String targetPath,
        Website website,
        TraceContext traceContext
    ) throws Exception {
        if (!website.isAllowGrpcHttp2()) {
            metricsService.recordUpgradeRejected("GRPC");
            clientResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "gRPC / HTTP2 is disabled for this website");
            return;
        }

        validateBackendSsrf(backend);

        String protocolName = ProtocolType.GRPC_HTTP2.name();
        backendStateTracker.incrementStreamingConnections(backend.getId(), protocolName);
        metricsService.recordStreamingConnectionOpened(protocolName);

        long bytesDown = 0;
        try {
            String fullUri = buildTargetUri(backend, targetPath, clientRequest.getQueryString());
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .uri(URI.create(fullUri))
                .header("Content-Type", clientRequest.getContentType() != null ? clientRequest.getContentType() : "application/grpc")
                .header("TE", "trailers");

            String grpcTimeout = clientRequest.getHeader("grpc-timeout");
            if (grpcTimeout != null) {
                reqBuilder.header("grpc-timeout", grpcTimeout);
            }

            copyForwardHeaders(clientRequest, reqBuilder, traceContext);

            byte[] bodyBytes = clientRequest.getInputStream().readAllBytes();
            reqBuilder.POST(HttpRequest.BodyPublishers.ofByteArray(bodyBytes));

            HttpResponse<InputStream> upstreamRes = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());

            clientResponse.setStatus(upstreamRes.statusCode());
            clientResponse.setContentType(upstreamRes.headers().firstValue("content-type").orElse("application/grpc"));
            clientResponse.setHeader("X-SmartLB-Backend", backend.getName());
            clientResponse.setHeader("X-SmartLB-Protocol", "GRPC_HTTP2");

            // Copy gRPC trailers
            upstreamRes.headers().firstValue("grpc-status").ifPresent(v -> clientResponse.setHeader("grpc-status", v));
            upstreamRes.headers().firstValue("grpc-message").ifPresent(v -> clientResponse.setHeader("grpc-message", v));

            clientResponse.flushBuffer();

            try (InputStream in = upstreamRes.body(); OutputStream out = clientResponse.getOutputStream()) {
                byte[] buffer = new byte[1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    out.flush();
                    bytesDown += read;
                }
            }
        } finally {
            backendStateTracker.decrementStreamingConnections(backend.getId(), protocolName);
            metricsService.recordStreamingConnectionClosed(protocolName, 0, bytesDown);
        }
    }

    private long transferStream(InputStream in, OutputStream out, AtomicBoolean running) {
        long count = 0;
        byte[] buffer = new byte[1024];
        try {
            int read;
            while (running.get() && (read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                out.flush();
                count += read;
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private void validateBackendSsrf(BackendServer backend) {
        if (!targetSecurityValidator.isTargetAllowed(backend.getHost(), backend.getPort())) {
            throw new BadGatewayException("Upstream target violates security policy / SSRF protection: " + backend.getHost());
        }
    }

    private String buildTargetUri(BackendServer backend, String targetPath, String queryString) {
        String scheme = backend.getPort() == 443 ? "https" : "http";
        String path = (targetPath != null && !targetPath.isBlank()) ? targetPath : "/";
        if (!path.startsWith("/")) path = "/" + path;
        return String.format("%s://%s:%d%s%s",
            scheme,
            backend.getHost(),
            backend.getPort(),
            path,
            (queryString != null && !queryString.isBlank()) ? "?" + queryString : ""
        );
    }

    private void copyForwardHeaders(HttpServletRequest req, HttpRequest.Builder builder, TraceContext traceContext) {
        Enumeration<String> names = req.getHeaderNames();
        if (names != null) {
            while (names.hasMoreElements()) {
                String name = names.nextElement();
                String lower = name.toLowerCase(Locale.ROOT);
                if (HOP_BY_HOP_HEADERS.contains(lower) || "content-length".equals(lower)) continue;
                String val = req.getHeader(name);
                if (val != null) {
                    try { builder.header(name, val); } catch (Exception ignored) {}
                }
            }
        }
        if (traceContext != null) {
            builder.setHeader(TraceContext.TRACEPARENT_HEADER, traceContext.toTraceparent());
            builder.setHeader(TraceContext.X_TRACE_ID_HEADER, traceContext.traceId());
        }
    }
}
