package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.AuthResponse;
import com.smartlb.smartlb_ai.dto.iam.SamlAcsRequest;
import com.smartlb.smartlb_ai.dto.iam.SsoDiscoveryResponse;
import com.smartlb.smartlb_ai.service.iam.EnterpriseSsoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/sso")
@RequiredArgsConstructor
@Slf4j
public class SsoAuthenticationController {

    private final EnterpriseSsoService enterpriseSsoService;

    @GetMapping("/discover")
    public ResponseEntity<SsoDiscoveryResponse> discover(@RequestParam("email") String email) {
        log.info("SSO IdP discovery requested for: {}", email);
        return ResponseEntity.ok(enterpriseSsoService.discoverIdp(email));
    }

    @PostMapping(value = "/saml/acs", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponse> processSamlAcsJson(@RequestBody SamlAcsRequest req) {
        return ResponseEntity.ok(enterpriseSsoService.processSamlAcs(req.getSamlResponse(), req.getRelayState()));
    }

    @PostMapping(value = "/saml/acs", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<AuthResponse> processSamlAcsForm(
        @RequestParam("SAMLResponse") String samlResponse,
        @RequestParam(value = "RelayState", required = false) String relayState
    ) {
        return ResponseEntity.ok(enterpriseSsoService.processSamlAcs(samlResponse, relayState));
    }

    @GetMapping(value = "/saml/metadata/{tenantId}", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> getSpMetadata(@PathVariable("tenantId") Long tenantId) {
        String metadataXml = enterpriseSsoService.generateSpMetadata(tenantId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_XML_VALUE)
            .body(metadataXml);
    }

    @PostMapping("/oidc/callback")
    public ResponseEntity<AuthResponse> processOidcCallback(
        @RequestParam("code") String code,
        @RequestParam("state") String state,
        @RequestParam(value = "email", required = false) String mockEmail
    ) {
        return ResponseEntity.ok(enterpriseSsoService.processOidcCallback(code, state, mockEmail));
    }
}
