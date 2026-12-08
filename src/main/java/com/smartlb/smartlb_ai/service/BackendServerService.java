package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class BackendServerService {

    private final BackendServerRepository backendServerRepository;
    private final TenantAccessValidator accessValidator;
    private final BackendStateTracker backendStateTracker;
    private final com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService quotaEnforcementService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlb.smartlb_ai.service.cache.DistributedCacheService cacheService;

    public BackendServerService(
        BackendServerRepository backendServerRepository,
        TenantAccessValidator accessValidator,
        BackendStateTracker backendStateTracker
    ) {
        this(backendServerRepository, accessValidator, backendStateTracker, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BackendServerService(
        BackendServerRepository backendServerRepository,
        TenantAccessValidator accessValidator,
        BackendStateTracker backendStateTracker,
        com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService quotaEnforcementService
    ) {
        this.backendServerRepository = backendServerRepository;
        this.accessValidator = accessValidator;
        this.backendStateTracker = backendStateTracker;
        this.quotaEnforcementService = quotaEnforcementService;
    }

    /**
     * Register a backend server.
     *
     * Registration does not initiate an outbound health-check connection.
     * Runtime state is initialized after the server has been persisted.
     */
    @Transactional
    public BackendServerResponse registerServer(
        Long tenantId,
        Long websiteId,
        CreateBackendServerRequest request
    ) {

        Website website =
            accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        String normalizedHost =
            request.host().trim().toLowerCase();

        int port = request.port();

        // Report a duplicate (409) before a plan limit (402): the duplicate is
        // the real problem, and upgrading the plan would not fix it.
        if (backendServerRepository.existsByWebsiteAndHostAndPort(
            website,
            normalizedHost,
            port
        )) {
            throw new ConflictException(
                "Backend server " + normalizedHost + ":" + port
                    + " is already registered for this website."
            );
        }

        // Validate plan backend server quota
        if (quotaEnforcementService != null) {
            quotaEnforcementService.validateBackendServerCreationQuota(tenantId, websiteId);
        }

        BackendServer server = BackendServer.builder()
            .website(website)
            .name(request.name().trim())
            .host(normalizedHost)
            .port(port)
            .weight(request.weight() != null ? request.weight() : 1)
            .enabled(request.enabled() != null ? request.enabled() : true)
            .build();

        server = backendServerRepository.save(server);

        if (cacheService != null) {
            cacheService.evictBackendPool(websiteId);
        }

        /*
         * Initialize the in-memory runtime state.
         * The initial health status comes from the persisted entity.
         */
        backendStateTracker.getOrCreate(server);

        log.info(
            "Backend server registered: id={}, host={}:{}, websiteId={}",
            server.getId(),
            normalizedHost,
            port,
            websiteId
        );

        return toBackendServerResponse(server);
    }

    /**
     * Return paginated backend servers for a website.
     */
    @Transactional(readOnly = true)
    public PageResponse<BackendServerResponse> getServers(
        Long tenantId,
        Long websiteId,
        Pageable pageable
    ) {

        Website website =
            accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        Page<BackendServerResponse> page =
            backendServerRepository.findByWebsite(website, pageable)
                .map(this::toBackendServerResponse);

        return PageResponse.of(page);
    }

    /**
     * Retrieve a specific backend server after verifying ownership.
     */
    @Transactional(readOnly = true)
    public BackendServerResponse getServerById(
        Long tenantId,
        Long websiteId,
        Long serverId
    ) {

        BackendServer server =
            accessValidator.verifyAndGetServer(
                tenantId,
                websiteId,
                serverId
            );

        return toBackendServerResponse(server);
    }

    /**
     * Update backend configuration.
     */
    @Transactional
    public BackendServerResponse updateServer(
        Long tenantId,
        Long websiteId,
        Long serverId,
        UpdateBackendServerRequest request
    ) {

        BackendServer server =
            accessValidator.verifyAndGetServer(
                tenantId,
                websiteId,
                serverId
            );

        String normalizedHost =
            request.host().trim().toLowerCase();

        int port = request.port();

        if (backendServerRepository
            .existsByWebsiteAndHostAndPortAndIdNot(
                server.getWebsite(),
                normalizedHost,
                port,
                serverId
            )) {

            throw new ConflictException(
                "Another server with address "
                    + normalizedHost + ":" + port
                    + " already exists for this website."
            );
        }

        server.setName(request.name().trim());
        server.setHost(normalizedHost);
        server.setPort(port);

        if (request.weight() != null) {
            server.setWeight(request.weight());
        }

        if (request.enabled() != null) {
            server.setEnabled(request.enabled());
        }

        server = backendServerRepository.save(server);

        if (cacheService != null) {
            cacheService.evictBackendPool(websiteId);
        }

        /*
         * Ensure runtime state exists.
         *
         * getOrCreate(server) initializes missing state. If state already
         * exists, the tracker implementation determines whether its
         * current health is retained or refreshed.
         */
        backendStateTracker.getOrCreate(server);

        log.info(
            "Backend server updated: id={}, host={}:{}, websiteId={}",
            serverId,
            normalizedHost,
            port,
            websiteId
        );

        return toBackendServerResponse(server);
    }

    /**
     * Enable or disable a backend server.
     */
    @Transactional
    public BackendServerResponse updateServerStatus(
        Long tenantId,
        Long websiteId,
        Long serverId,
        UpdateBackendServerStatusRequest request
    ) {

        BackendServer server =
            accessValidator.verifyAndGetServer(
                tenantId,
                websiteId,
                serverId
            );

        server.setEnabled(request.enabled());

        server = backendServerRepository.save(server);

        if (cacheService != null) {
            cacheService.evictBackendPool(websiteId);
        }

        /*
         * Keep runtime state initialized.
         *
         * Disabling a backend prevents future routing through the enabled
         * server query. Do not delete its state here: in-flight requests
         * may still need to decrement their active-request counters.
         */
        backendStateTracker.getOrCreate(server);

        log.info(
            "Backend server status toggled: id={}, enabled={}, websiteId={}",
            serverId,
            request.enabled(),
            websiteId
        );

        return toBackendServerResponse(server);
    }

    /**
     * Delete a backend server.
     *
     * This method intentionally does not clear all tracker state.
     * Safe per-backend cleanup should be implemented in BackendStateTracker
     * so it can account for in-flight requests.
     */
    @Transactional
    public void deleteServer(
        Long tenantId,
        Long websiteId,
        Long serverId
    ) {

        BackendServer server =
            accessValidator.verifyAndGetServer(
                tenantId,
                websiteId,
                serverId
            );

        backendServerRepository.delete(server);
        backendStateTracker.remove(serverId);

        if (cacheService != null) {
            cacheService.evictBackendPool(websiteId);
        }

        log.info(
            "Backend server deleted: id={}, websiteId={}",
            serverId,
            websiteId
        );
    }

    /**
     * Convert entity to API response DTO.
     */
    public BackendServerResponse toBackendServerResponse(
        BackendServer server
    ) {

        return new BackendServerResponse(
            server.getId(),
            server.getWebsite().getId(),
            server.getName(),
            server.getHost(),
            server.getPort(),
            server.getWeight(),
            server.isEnabled(),
            server.getHealthStatus(),
            server.getLastHealthCheckAt(),
            server.getCreatedAt(),
            server.getUpdatedAt()
        );
    }
}