package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.DomainStatus;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.BadGatewayException;
import com.smartlb.smartlb_ai.exception.GatewayTimeoutException;
import com.smartlb.smartlb_ai.exception.NoEligibleBackendException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.CustomDomainRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.dto.edgerule.EdgeRuleEvaluationResult;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.enums.ProtocolType;
import com.smartlb.smartlb_ai.service.cache.DistributedCacheService;
import com.smartlb.smartlb_ai.service.security.EdgeRuleService;
import com.smartlb.smartlb_ai.service.security.RateLimitResult;
import com.smartlb.smartlb_ai.service.observability.LoadBalancerMetricsService;
import com.smartlb.smartlb_ai.service.observability.StructuredLogService;
import com.smartlb.smartlb_ai.service.observability.TraceContext;
import com.smartlb.smartlb_ai.service.observability.TraceRecord;
import com.smartlb.smartlb_ai.service.observability.TraceRepositoryService;
import com.smartlb.smartlb_ai.service.observability.TraceSpan;
import com.smartlb.smartlb_ai.service.routing.BackendEligibilityEvaluator;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@Slf4j
public class HttpReverseProxyService {

    private final SmartLbProperties properties;
    private final WebsiteRepository websiteRepository;
    private final RoutingPolicyRepository routingPolicyRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendEligibilityEvaluator backendEligibilityEvaluator;
    private final RoutingStrategyFactory routingStrategyFactory;
    private final BackendStateTracker backendStateTracker;
    private final TelemetryCollectorService telemetryCollectorService;
    private final TraceRepositoryService traceRepositoryService;
    private final StructuredLogService structuredLogService;
    private final LoadBalancerMetricsService loadBalancerMetricsService;

    @Autowired(required = false)
    private CustomDomainRepository customDomainRepository;

    @Autowired(required = false)
    private DistributedCacheService cacheService;

    @Autowired(required = false)
    private EdgeRuleService edgeRuleService;

    @Autowired(required = false)
    private ProtocolUpgradeAndStreamRouter protocolRouter;

    public void setCustomDomainRepository(CustomDomainRepository customDomainRepository) {
        this.customDomainRepository = customDomainRepository;
    }

    public void setCacheService(DistributedCacheService cacheService) {
        this.cacheService = cacheService;
    }

    public void setEdgeRuleService(EdgeRuleService edgeRuleService) {
        this.edgeRuleService = edgeRuleService;
    }

    public void setProtocolRouter(ProtocolUpgradeAndStreamRouter protocolRouter) {
        this.protocolRouter = protocolRouter;
    }

    public HttpReverseProxyService(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        RoutingPolicyRepository routingPolicyRepository,
        BackendServerRepository backendServerRepository,
        BackendEligibilityEvaluator backendEligibilityEvaluator,
        RoutingStrategyFactory routingStrategyFactory,
        BackendStateTracker backendStateTracker,
        TelemetryCollectorService telemetryCollectorService
    ) {
        this(properties, websiteRepository, routingPolicyRepository, backendServerRepository,
             backendEligibilityEvaluator, routingStrategyFactory, backendStateTracker,
             telemetryCollectorService, null, null, null);
    }

    @Autowired
    public HttpReverseProxyService(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        RoutingPolicyRepository routingPolicyRepository,
        BackendServerRepository backendServerRepository,
        BackendEligibilityEvaluator backendEligibilityEvaluator,
        RoutingStrategyFactory routingStrategyFactory,
        BackendStateTracker backendStateTracker,
        TelemetryCollectorService telemetryCollectorService,
        @Autowired(required = false) TraceRepositoryService traceRepositoryService,
        @Autowired(required = false) StructuredLogService structuredLogService,
        @Autowired(required = false) LoadBalancerMetricsService loadBalancerMetricsService
    ) {
        this.properties = properties;
        this.websiteRepository = websiteRepository;
        this.routingPolicyRepository = routingPolicyRepository;
        this.backendServerRepository = backendServerRepository;
        this.backendEligibilityEvaluator = backendEligibilityEvaluator;
        this.routingStrategyFactory = routingStrategyFactory;
        this.backendStateTracker = backendStateTracker;
        this.telemetryCollectorService = telemetryCollectorService;
        this.traceRepositoryService = traceRepositoryService;
        this.structuredLogService = structuredLogService;
        this.loadBalancerMetricsService = loadBalancerMetricsService;
    }

    private HttpClient httpClient;

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
        "connection",
        "keep-alive",
        "proxy-authenticate",
        "proxy-authorization",
        "te",
        "trailer",
        "trailers",
        "transfer-encoding",
        "upgrade",
        "host"
    );

    /*
     * These headers should not be forwarded as ordinary end-to-end headers.
     * Connection-specific headers named by the Connection header are also
     * excluded when copying headers.
     */
    private static final Set<String> SENSITIVE_HEADERS = Set.of(
        "authorization",
        "cookie",
        "proxy-connection"
    );

    @PostConstruct
    public void init() {
        int configuredConnectTimeout =
            properties.getProxy().getConnectTimeoutMs();

        int connectTimeout =
            configuredConnectTimeout > 0 ? configuredConnectTimeout : 5000;

        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(connectTimeout))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    /**
     * Resolve a website using X-SmartLB-Domain or Host.
     */
    public Website resolveWebsite(HttpServletRequest request) {

        String domain = request.getHeader("X-SmartLB-Domain");

        if (domain == null || domain.isBlank()) {
            domain = request.getHeader("Host");
        }

        if (domain == null || domain.isBlank()) {
            throw new ResourceNotFoundException(
                "No Host or X-SmartLB-Domain header provided in request"
            );
        }

        domain = domain.trim();

        /*
         * Remove a port from a normal hostname or IPv4 address.
         * Preserve bracketed IPv6 addresses rather than splitting at
         * their internal colons.
         */
        if (domain.startsWith("[")) {
            int closingBracket = domain.indexOf(']');

            if (closingBracket > 0) {
                domain = domain.substring(1, closingBracket);
            }
        } else {
            int colonIndex = domain.indexOf(':');

            if (colonIndex > 0) {
                domain = domain.substring(0, colonIndex);
            }
        }

        final String lookupDomain =
            domain.trim().toLowerCase(Locale.ROOT);

        if (lookupDomain.contains("\r") || lookupDomain.contains("\n") || lookupDomain.contains("/") || lookupDomain.contains("\\")) {
            throw new ResourceNotFoundException("Invalid domain characters in request host: " + lookupDomain);
        }

        java.util.function.Supplier<Website> dbSupplier = () ->
            websiteRepository.findByDomain(lookupDomain)
                .orElseGet(() -> {
                    if (customDomainRepository != null) {
                        return customDomainRepository.findByDomainAndStatus(lookupDomain, DomainStatus.ACTIVE)
                            .map(CustomDomain::getWebsite)
                            .orElse(null);
                    }
                    return null;
                });

        Website website = (cacheService != null)
            ? cacheService.getOrComputeWebsite(lookupDomain, dbSupplier)
            : dbSupplier.get();

        if (website == null) {
            throw new ResourceNotFoundException(
                "No registered website found for domain: " + lookupDomain
            );
        }

        if (website.getStatus() != WebsiteStatus.ACTIVE) {
            throw new NoEligibleBackendException(
                "Website " + lookupDomain
                    + " is not ACTIVE (status=" + website.getStatus() + ")"
            );
        }

        /*
         * Never route traffic for a primary domain whose ownership has not been proven.
         * (A verified custom domain resolves to its website independently, since the
         * custom domain itself passed its own DNS challenge.)
         */
        if (lookupDomain.equals(website.getDomain()) && !website.isDomainVerified()) {
            throw new ResourceNotFoundException(
                "No verified website found for domain: " + lookupDomain
            );
        }

        return website;
    }

    /**
     * Forward a client request to the selected backend.
     */
    public void forwardRequest(
        HttpServletRequest request,
        HttpServletResponse response,
        String targetPath
    ) {

        if (!properties.getProxy().isEnabled()) {
            throw new NoEligibleBackendException(
                "SmartLB-AI Reverse Proxy is currently disabled by configuration"
            );
        }

        TraceContext traceContext = TraceContext.fromTraceparentOrNew(request.getHeader(TraceContext.TRACEPARENT_HEADER));
        MDC.put("traceId", traceContext.traceId());
        MDC.put("spanId", traceContext.spanId());
        response.setHeader(TraceContext.X_TRACE_ID_HEADER, traceContext.traceId());
        response.setHeader(TraceContext.TRACEPARENT_HEADER, traceContext.toTraceparent());

        long reqStartNanos = System.nanoTime();
        List<TraceSpan> spans = new ArrayList<>();

        long stepStart = System.nanoTime();
        Website website = resolveWebsite(request);
        spans.add(TraceSpan.builder()
            .spanId(TraceContext.generateSpanId())
            .parentSpanId(traceContext.spanId())
            .operationName("website.resolve")
            .startTimeNanos(stepStart)
            .durationMs(elapsedMillis(stepStart))
            .status("OK")
            .tags(Map.of("domain", website.getDomain(), "websiteId", String.valueOf(website.getId())))
            .build());

        /*
         * STEP 1.5: Evaluate Tenant-Scoped Programmable L7 Edge Rules (Firewall, Rate Limit, Transform)
         */
        Map<String, String> edgeHeadersToAdd = null;
        Set<String> edgeHeadersToRemove = null;

        if (edgeRuleService != null) {
            EdgeRuleEvaluationResult edgeResult = edgeRuleService.evaluateRules(website, request, null, targetPath);
            if (edgeResult != null && edgeResult.isMatched()) {
                if (edgeResult.getAction() == EdgeRuleAction.BLOCK) {
                    sendDirectResponse(response, edgeResult.getBlockStatus(), edgeResult.getResponseBody());
                    return;
                }
                if (edgeResult.getAction() == EdgeRuleAction.CHALLENGE) {
                    response.setHeader("X-SmartLB-Challenge", "required");
                    sendDirectResponse(response, 403, edgeResult.getResponseBody());
                    return;
                }
                if (edgeResult.getAction() == EdgeRuleAction.RATE_LIMIT && edgeResult.getRateLimitResult() != null) {
                    RateLimitResult rl = edgeResult.getRateLimitResult();
                    response.setHeader("X-RateLimit-Limit", String.valueOf(rl.limit()));
                    response.setHeader("X-RateLimit-Remaining", String.valueOf((long) rl.remainingTokens()));
                    response.setHeader("X-RateLimit-Reset", String.valueOf(rl.resetSeconds()));
                    if (!rl.allowed()) {
                        response.setHeader("Retry-After", String.valueOf(Math.max(1, rl.retryAfterMs() / 1000)));
                        sendDirectResponse(response, 429, edgeResult.getResponseBody());
                        return;
                    }
                }
                if (edgeResult.getAction() == EdgeRuleAction.TRANSFORM) {
                    if (edgeResult.getRewrittenPath() != null && !edgeResult.getRewrittenPath().isBlank()) {
                        targetPath = edgeResult.getRewrittenPath();
                    }
                    edgeHeadersToAdd = edgeResult.getHeadersToAdd();
                    edgeHeadersToRemove = edgeResult.getHeadersToRemove();
                }
            }
        }

        /*
         * STEP 1: Resolve routing strategy.
         */
        stepStart = System.nanoTime();
        RoutingStrategy strategy = resolveRoutingStrategy(website);
        spans.add(TraceSpan.builder()
            .spanId(TraceContext.generateSpanId())
            .parentSpanId(traceContext.spanId())
            .operationName("routing.resolve_strategy")
            .startTimeNanos(stepStart)
            .durationMs(elapsedMillis(stepStart))
            .status("OK")
            .tags(Map.of("strategy", strategy.name()))
            .build());

        /*
         * STEP 2: Load enabled backends.
         */
        List<BackendServer> servers = (cacheService != null)
            ? cacheService.getOrComputeBackends(website.getId(), () -> backendServerRepository.findByWebsiteAndEnabledTrue(website))
            : backendServerRepository.findByWebsiteAndEnabledTrue(website);

        if (servers.isEmpty()) {
            throw new NoEligibleBackendException(
                "No enabled backend servers configured for website: "
                    + website.getDomain()
            );
        }

        /*
         * STEP 3: Initialize runtime state BEFORE health evaluation.
         *
         * This ensures that strategies such as LEAST_CONNECTIONS can
         * retrieve initialized active-request counters.
         */
        for (BackendServer server : servers) {
            backendStateTracker.getOrCreate(server);
        }

        long startNanos = System.nanoTime();

        /*
         * STEP 4: Evaluate backend eligibility.
         *
         * The evaluator should use the runtime health state where
         * applicable and exclude unhealthy or security-blocked servers.
         */
        List<BackendServer> eligibleServers =
            backendEligibilityEvaluator.filterEligibleServers(servers);

        if (eligibleServers.isEmpty()) {
            log.warn(
                "No eligible backend servers for website {}",
                website.getDomain()
            );

            if (!servers.isEmpty()) {
                recordTelemetry(
                    website,
                    servers.get(0),
                    request.getMethod(),
                    503,
                    elapsedMillis(startNanos),
                    false,
                    false,
                    false
                );
            }

            throw new NoEligibleBackendException(
                "All backend servers for website "
                    + website.getDomain()
                    + " are currently unhealthy or unavailable"
            );
        }

        /*
         * STEP 5: Select a backend (with sticky affinity for WebSockets).
         */
        stepStart = System.nanoTime();
        ProtocolType detectedProtocol = (protocolRouter != null) ? protocolRouter.detectProtocol(request) : ProtocolType.HTTP_1_1;

        BackendServer selectedBackend;
        if (detectedProtocol == ProtocolType.WEBSOCKET && protocolRouter != null) {
            selectedBackend = protocolRouter.selectStickyWebSocketBackend(website, eligibleServers, request.getRemoteAddr());
        } else {
            RoutingStrategyHandler strategyHandler = routingStrategyFactory.getHandler(strategy);
            selectedBackend = strategyHandler.selectBackend(website.getId(), eligibleServers);
        }

        if (selectedBackend == null) {
            throw new NoEligibleBackendException(
                "Routing strategy " + strategy
                    + " failed to select an eligible backend"
            );
        }

        spans.add(TraceSpan.builder()
            .spanId(TraceContext.generateSpanId())
            .parentSpanId(traceContext.spanId())
            .operationName("backend.select")
            .startTimeNanos(stepStart)
            .durationMs(elapsedMillis(stepStart))
            .status("OK")
            .tags(Map.of("backendId", String.valueOf(selectedBackend.getId()), "backendName", selectedBackend.getName()))
            .build());

        /*
         * Ensure state exists even if a strategy or evaluator was changed
         * independently of this service.
         */
        backendStateTracker.getOrCreate(selectedBackend);

        /*
         * STEP 6: Track the in-flight request.
         */
        backendStateTracker.incrementActiveRequests(
            selectedBackend.getId()
        );

        startNanos = System.nanoTime();

        try {

            stepStart = System.nanoTime();

            if (protocolRouter != null && detectedProtocol == ProtocolType.WEBSOCKET) {
                protocolRouter.relayWebSocket(request, response, selectedBackend, targetPath, website, traceContext);
                return;
            }
            if (protocolRouter != null && detectedProtocol == ProtocolType.SSE) {
                protocolRouter.streamSse(request, response, selectedBackend, targetPath, website, traceContext);
                return;
            }
            if (protocolRouter != null && detectedProtocol == ProtocolType.GRPC_HTTP2) {
                protocolRouter.streamGrpc(request, response, selectedBackend, targetPath, website, traceContext);
                return;
            }

            /*
             * Buffer the body once so the request can be replayed against
             * another backend if the selected one is unreachable.
             */
            byte[] requestBody = bufferRequestBody(request);

            Set<Long> attemptedBackendIds = new HashSet<>();
            int maxAttempts =
                1 + Math.max(0, properties.getProxy().getMaxFailoverAttempts());

            while (true) {
                attemptedBackendIds.add(selectedBackend.getId());

                try {
                    executeForwarding(
                        request,
                        response,
                        selectedBackend,
                        targetPath,
                        traceContext,
                        edgeHeadersToAdd,
                        edgeHeadersToRemove,
                        requestBody
                    );
                    break;
                } catch (Exception attemptFailure) {

                    BackendServer failoverBackend =
                        attemptedBackendIds.size() < maxAttempts
                            && isSafeToRetry(attemptFailure, request.getMethod())
                            && !response.isCommitted()
                            ? selectFailoverBackend(website, strategy, eligibleServers, attemptedBackendIds)
                            : null;

                    if (failoverBackend == null) {
                        throw attemptFailure;
                    }

                    log.warn(
                        "Backend {} unreachable for website {} ({}); failing over to {}",
                        selectedBackend.getName(),
                        website.getDomain(),
                        describeFailure(attemptFailure),
                        failoverBackend.getName()
                    );

                    // Count the failure against the backend's circuit breaker only:
                    // the client request has not failed, so it is not recorded
                    // as a failed request in telemetry.
                    backendStateTracker.recordProxyFailure(
                        selectedBackend.getId(),
                        properties.getCircuitBreaker().getConsecutiveFailuresThreshold(),
                        properties.getCircuitBreaker().getOpenDurationSeconds()
                    );

                    // Move the in-flight counter to the failover backend.
                    backendStateTracker.decrementActiveRequests(selectedBackend.getId());
                    selectedBackend = failoverBackend;
                    backendStateTracker.getOrCreate(selectedBackend);
                    backendStateTracker.incrementActiveRequests(selectedBackend.getId());

                    startNanos = System.nanoTime();
                    stepStart = startNanos;
                }
            }

            long latencyMs = elapsedMillis(startNanos);
            spans.add(TraceSpan.builder()
                .spanId(TraceContext.generateSpanId())
                .parentSpanId(traceContext.spanId())
                .operationName("proxy.upstream_call")
                .startTimeNanos(stepStart)
                .durationMs(latencyMs)
                .status(response.getStatus() < 400 ? "OK" : "ERROR")
                .tags(Map.of("http.status_code", String.valueOf(response.getStatus())))
                .build());

            log.info(
                "Proxy routed: website={}, backend={}, strategy={}, "
                    + "method={}, path={}, status={}, latency={}ms",
                website.getDomain(),
                selectedBackend.getName(),
                strategy,
                request.getMethod(),
                targetPath,
                response.getStatus(),
                latencyMs
            );

            recordTelemetry(
                website,
                selectedBackend,
                request.getMethod(),
                response.getStatus(),
                latencyMs,
                response.getStatus() < 400,
                false,
                false
            );

            if (response.getStatus() < 500) {
                backendStateTracker.recordProxySuccess(selectedBackend.getId());
            } else {
                backendStateTracker.recordProxyFailure(
                    selectedBackend.getId(),
                    properties.getCircuitBreaker().getConsecutiveFailuresThreshold(),
                    properties.getCircuitBreaker().getOpenDurationSeconds()
                );
            }

        } catch (Exception ex) {

            long latencyMs = elapsedMillis(startNanos);

            boolean timeout = isTimeoutException(ex);
            boolean connectionFailure = isConnectionFailure(ex);

            int statusCode = timeout ? 504 : 502;

            log.error(
                "Proxy forwarding failed: website={}, backend={}, "
                    + "error={}, latency={}ms",
                website.getDomain(),
                selectedBackend.getName(),
                ex.getMessage(),
                latencyMs
            );

            recordTelemetry(
                website,
                selectedBackend,
                request.getMethod(),
                statusCode,
                latencyMs,
                false,
                timeout,
                connectionFailure
            );

            backendStateTracker.recordProxyFailure(
                selectedBackend.getId(),
                properties.getCircuitBreaker().getConsecutiveFailuresThreshold(),
                properties.getCircuitBreaker().getOpenDurationSeconds()
            );

            translateAndThrowException(ex);

        } finally {

            /*
             * Always release the active-request counter, including
             * timeout and upstream connection failure paths.
             */
            backendStateTracker.decrementActiveRequests(
                selectedBackend.getId()
            );

            long totalDurationMs = elapsedMillis(reqStartNanos);
            int finalStatus = response.getStatus() != 0 ? response.getStatus() : 200;

            if (traceRepositoryService != null) {
                Long tid = (website != null && website.getTenant() != null) ? website.getTenant().getId() : null;
                traceRepositoryService.recordTrace(TraceRecord.builder()
                    .traceId(traceContext.traceId())
                    .tenantId(tid)
                    .websiteId(website != null ? website.getId() : null)
                    .domain(website != null ? website.getDomain() : null)
                    .rootOperation(request.getMethod() + " " + (targetPath != null ? targetPath : "/"))
                    .timestamp(Instant.now())
                    .totalDurationMs(totalDurationMs)
                    .statusCode(finalStatus)
                    .success(finalStatus < 400)
                    .spans(spans)
                    .build());
            }

            if (loadBalancerMetricsService != null) {
                loadBalancerMetricsService.recordRequest(
                    request.getMethod(),
                    website != null ? website.getDomain() : "default",
                    finalStatus,
                    totalDurationMs
                );
                if (strategy != null) {
                    loadBalancerMetricsService.recordRoutingDecision(strategy.name());
                }
            }

            if (structuredLogService != null) {
                Long tid = (website != null && website.getTenant() != null) ? website.getTenant().getId() : null;
                structuredLogService.log(
                    finalStatus >= 500 ? "ERROR" : (finalStatus >= 400 ? "WARN" : "INFO"),
                    "smartlb-proxy",
                    tid,
                    website != null ? website.getId() : null,
                    traceContext.traceId(),
                    traceContext.spanId(),
                    "proxy.request",
                    "REQUEST_ROUTED",
                    String.format("Routed %s %s to %s (status=%d, latency=%dms)",
                        request.getMethod(), targetPath, selectedBackend != null ? selectedBackend.getName() : "none",
                        finalStatus, totalDurationMs),
                    finalStatus >= 500 ? "UPSTREAM_ERROR" : null,
                    Map.of("method", request.getMethod(), "status", String.valueOf(finalStatus))
                );
            }

            MDC.clear();
        }
    }

    /**
     * Resolve the routing policy with a safe default.
     */
    RoutingStrategy resolveRoutingStrategy(Website website) {

        return routingPolicyRepository.findByWebsite(website)
            .filter(RoutingPolicy::isEnabled)
            .map(RoutingPolicy::getStrategy)
            .filter(java.util.Objects::nonNull)
            .orElse(RoutingStrategy.ROUND_ROBIN);
    }

    /**
     * Pick another eligible backend, skipping the ones already tried.
     * Chooses the remaining backend with the fewest in-flight requests
     * rather than calling the strategy handler, so failover does not
     * advance the website's shared round-robin counters.
     */
    private BackendServer selectFailoverBackend(
        Website website,
        RoutingStrategy strategy,
        List<BackendServer> eligibleServers,
        Set<Long> attemptedBackendIds
    ) {
        List<BackendServer> remaining = new ArrayList<>();
        for (BackendServer server : eligibleServers) {
            if (!attemptedBackendIds.contains(server.getId())) {
                remaining.add(server);
            }
        }

        if (remaining.isEmpty()) {
            return null;
        }

        BackendServer best = remaining.get(0);
        int bestActive = Integer.MAX_VALUE;
        for (BackendServer candidate : remaining) {
            backendStateTracker.getOrCreate(candidate);
            int active = backendStateTracker.getActiveRequests(candidate.getId());
            if (active < bestActive) {
                best = candidate;
                bestActive = active;
            }
        }
        return best;
    }

    /**
     * A request may be replayed on another backend only when the failed
     * backend cannot have processed it:
     *  - the connection was never established (any method), or
     *  - the method is idempotent and the failure was a network error
     *    other than a timeout (timeouts are not retried to avoid
     *    multiplying client latency).
     */
    boolean isSafeToRetry(Throwable failure, String method) {
        if (!(failure instanceof UpstreamUnavailableException)) {
            // Failed after the upstream response started streaming.
            return false;
        }

        Throwable current = failure;
        while (current != null) {
            if (current instanceof ConnectException
                || current instanceof java.net.http.HttpConnectTimeoutException
                || current instanceof java.net.UnknownHostException
                || current instanceof java.net.NoRouteToHostException) {
                return true;
            }
            current = current.getCause();
        }

        String upperMethod = method == null ? "" : method.toUpperCase(Locale.ROOT);
        boolean idempotent = Set.of("GET", "HEAD", "OPTIONS", "PUT", "DELETE").contains(upperMethod);

        return idempotent && !isTimeoutException(failure);
    }

    private byte[] bufferRequestBody(HttpServletRequest request) throws IOException {
        String method = request.getMethod() == null
            ? ""
            : request.getMethod().toUpperCase(Locale.ROOT);

        if (!requiresRequestBody(method)) {
            return null;
        }

        InputStream in = request.getInputStream();
        return in == null ? new byte[0] : in.readAllBytes();
    }

    /**
     * Signals that the upstream request failed before any response was
     * received from the backend (no bytes written to the client yet).
     */
    static final class UpstreamUnavailableException extends IOException {
        UpstreamUnavailableException(Throwable cause) {
            super(describeFailure(cause), cause);
        }
    }

    /**
     * Human-readable reason for an upstream failure (never "null").
     */
    static String describeFailure(Throwable failure) {
        // The JDK client wraps causes (e.g. ConnectException around a
        // ClosedChannelException), so look for a known type anywhere in the chain.
        Throwable root = failure;
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof java.net.http.HttpConnectTimeoutException) {
                return "connect timed out";
            }
            if (current instanceof ConnectException) {
                return "connection refused";
            }
            if (current instanceof HttpTimeoutException || current instanceof java.net.SocketTimeoutException) {
                return "request timed out";
            }
            if (current instanceof java.net.UnknownHostException) {
                return "unknown host " + current.getMessage();
            }
            root = current;
            if (current.getCause() == current) {
                break;
            }
        }

        String message = root.getMessage();
        return (message == null || message.isBlank())
            ? root.getClass().getSimpleName()
            : message;
    }

    /**
     * Forward the request and stream the upstream response, applying optional header transforms.
     */
    private void executeForwarding(
        HttpServletRequest clientRequest,
        HttpServletResponse clientResponse,
        BackendServer backend,
        String targetPath,
        TraceContext traceContext,
        Map<String, String> headersToAdd,
        Set<String> headersToRemove,
        byte[] requestBody
    ) throws Exception {

        String scheme = backend.getPort() == 443
            ? "https"
            : "http";

        String normalizedPath =
            targetPath == null || targetPath.isBlank()
                ? "/"
                : targetPath;

        if (!normalizedPath.startsWith("/")) {
            normalizedPath = "/" + normalizedPath;
        }

        String queryString = clientRequest.getQueryString();

        String fullUriString = String.format(
            "%s://%s:%d%s%s",
            scheme,
            backend.getHost(),
            backend.getPort(),
            normalizedPath,
            queryString != null && !queryString.isBlank()
                ? "?" + queryString
                : ""
        );

        URI targetUri;

        try {
            targetUri = URI.create(fullUriString);
        } catch (IllegalArgumentException ex) {
            throw new BadGatewayException(
                "Invalid upstream URI configured for backend "
                    + backend.getId()
            );
        }

        int configuredTimeout =
            properties.getProxy().getRequestTimeoutMs();

        int requestTimeout =
            configuredTimeout > 0 ? configuredTimeout : 10000;

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(targetUri)
            .timeout(Duration.ofMillis(requestTimeout));

        /*
         * Copy permitted request headers.
         */
        Enumeration<String> headerNames =
            clientRequest.getHeaderNames();

        if (headerNames != null) {
            while (headerNames.hasMoreElements()) {

                String headerName = headerNames.nextElement();
                String lowerHeader =
                    headerName.toLowerCase(Locale.ROOT);

                if (HOP_BY_HOP_HEADERS.contains(lowerHeader)
                    || SENSITIVE_HEADERS.contains(lowerHeader)
                    || (headersToRemove != null && headersToRemove.contains(lowerHeader))) {
                    continue;
                }

                /*
                 * Content-Length is generated from the request body by
                 * the JDK HTTP client. Do not copy a potentially stale
                 * client-provided value.
                 */
                if ("content-length".equals(lowerHeader)) {
                    continue;
                }

                Enumeration<String> headerValues =
                    clientRequest.getHeaders(headerName);

                while (headerValues.hasMoreElements()) {
                    String value = headerValues.nextElement();

                    try {
                        requestBuilder.header(headerName, value);
                    } catch (IllegalArgumentException ex) {
                        log.debug(
                            "Skipped unsupported upstream request header: {}",
                            headerName
                        );
                    }
                }
            }
        }

        /*
         * Apply transformed / injected edge headers.
         */
        if (headersToAdd != null && !headersToAdd.isEmpty()) {
            for (Map.Entry<String, String> entry : headersToAdd.entrySet()) {
                try {
                    requestBuilder.header(entry.getKey(), entry.getValue());
                } catch (IllegalArgumentException ex) {
                    log.debug("Skipped setting transformed header {}: {}", entry.getKey(), ex.getMessage());
                }
            }
        }

        /*
         * Forwarding metadata.
         */
        if (clientRequest.getRemoteAddr() != null) {
            requestBuilder.setHeader(
                "X-Forwarded-For",
                clientRequest.getRemoteAddr()
            );
        }

        if (clientRequest.getScheme() != null) {
            requestBuilder.setHeader(
                "X-Forwarded-Proto",
                clientRequest.getScheme()
            );
        }

        String originalHost = clientRequest.getHeader("Host");

        if (originalHost != null && !originalHost.isBlank()) {
            requestBuilder.setHeader(
                "X-Forwarded-Host",
                originalHost
            );
        }

        /*
         * Distributed Tracing context propagation (W3C TraceContext & B3)
         */
        if (traceContext != null) {
            requestBuilder.setHeader(TraceContext.TRACEPARENT_HEADER, traceContext.toTraceparent());
            requestBuilder.setHeader(TraceContext.X_TRACE_ID_HEADER, traceContext.traceId());
            requestBuilder.setHeader("X-B3-TraceId", traceContext.traceId());
            requestBuilder.setHeader("X-B3-SpanId", traceContext.spanId());
        }

        /*
         * Read the body for methods that normally carry one.
         *
         * Note: readAllBytes() buffers the request body in memory.
         * For large uploads, replace this with a streaming-capable
         * proxy implementation.
         */
        String method =
            clientRequest.getMethod().toUpperCase(Locale.ROOT);

        HttpRequest.BodyPublisher bodyPublisher;

        if (requestBody != null) {
            bodyPublisher =
                HttpRequest.BodyPublishers.ofByteArray(requestBody);
        } else {
            bodyPublisher =
                HttpRequest.BodyPublishers.noBody();
        }

        requestBuilder.method(method, bodyPublisher);

        /*
         * Execute upstream request. Failures here happen before anything
         * has been written to the client, so they are eligible for failover.
         */
        HttpResponse<InputStream> upstreamResponse;
        try {
            upstreamResponse = httpClient.send(
                requestBuilder.build(),
                HttpResponse.BodyHandlers.ofInputStream()
            );
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        } catch (IOException sendFailure) {
            throw new UpstreamUnavailableException(sendFailure);
        }

        /*
         * Close the upstream response stream even if copying headers
         * or writing the client response fails.
         */
        try (InputStream upstreamBody = upstreamResponse.body()) {

            clientResponse.setStatus(
                upstreamResponse.statusCode()
            );

            copyResponseHeaders(
                upstreamResponse.headers(),
                clientResponse
            );

            clientResponse.setHeader("X-SmartLB-Backend", backend.getName());

            try (OutputStream output =
                     clientResponse.getOutputStream()) {

                upstreamBody.transferTo(output);
                output.flush();
            }
        }
    }

    private boolean requiresRequestBody(String method) {
        return "POST".equals(method)
            || "PUT".equals(method)
            || "PATCH".equals(method)
            || "DELETE".equals(method);
    }

    /**
     * Copy end-to-end response headers.
     */
    private void copyResponseHeaders(
        HttpHeaders upstreamHeaders,
        HttpServletResponse clientResponse
    ) {

        upstreamHeaders.map().forEach((headerName, values) -> {

            String lowerHeader =
                headerName.toLowerCase(Locale.ROOT);

            if (HOP_BY_HOP_HEADERS.contains(lowerHeader)
                || "content-length".equals(lowerHeader)) {
                return;
            }

            for (String value : values) {
                clientResponse.addHeader(headerName, value);
            }
        });
    }

    private void recordTelemetry(
        Website website,
        BackendServer backend,
        String method,
        int statusCode,
        long latencyMs,
        boolean success,
        boolean timeout,
        boolean connectionFailure
    ) {

        try {
            telemetryCollectorService.recordRequest(
                RequestTelemetryEvent.builder()
                    .tenantId(website.getTenant().getId())
                    .websiteId(website.getId())
                    .backendId(backend.getId())
                    .httpMethod(method)
                    .statusCode(statusCode)
                    .latencyMs(latencyMs)
                    .success(success)
                    .timeout(timeout)
                    .connectionFailure(connectionFailure)
                    .timestamp(Instant.now())
                    .build()
            );
        } catch (Exception telemetryException) {
            /*
             * A telemetry failure must not turn a successfully forwarded
             * request into a failed client request.
             */
            log.error(
                "Unable to record proxy telemetry for backend {}: {}",
                backend.getId(),
                telemetryException.getMessage()
            );
        }
    }

    private long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private boolean isTimeoutException(Throwable exception) {

        Throwable current = exception;

        while (current != null) {
            if (current instanceof HttpTimeoutException
                || current instanceof java.net.SocketTimeoutException) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }

    private boolean isConnectionFailure(Throwable exception) {

        Throwable current = exception;

        while (current != null) {
            if (current instanceof ConnectException
                || current instanceof java.net.SocketException) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }

    private void translateAndThrowException(Exception exception) {

        if (isTimeoutException(exception)) {
            throw new GatewayTimeoutException(
                "Upstream backend timed out: "
                    + describeFailure(exception)
            );
        }

        if (isConnectionFailure(exception)) {
            throw new BadGatewayException(
                "Unable to connect to upstream backend: "
                    + describeFailure(exception)
            );
        }

        if (exception instanceof IOException) {
            throw new BadGatewayException(
                "Network error contacting upstream backend: "
                    + describeFailure(exception)
            );
        }

        if (exception instanceof RuntimeException runtimeException) {
            throw runtimeException;
        }

        throw new BadGatewayException(
            "Unexpected gateway error: "
                + exception.getMessage()
        );
    }

    private void sendDirectResponse(HttpServletResponse response, int statusCode, String responseBody) {
        response.setStatus(statusCode);
        response.setContentType("application/json");
        try {
            if (responseBody != null) {
                response.getWriter().write(responseBody);
            }
            response.getWriter().flush();
        } catch (Exception e) {
            log.debug("Error writing direct edge response: {}", e.getMessage());
        }
    }
}