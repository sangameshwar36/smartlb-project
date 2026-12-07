package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.service.proxy.HttpReverseProxyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public Load Balancer HTTP Reverse Proxy Controller.
 *
 * <p>Receives incoming traffic under /proxy/**, resolves the target website
 * (via X-SmartLB-Domain or Host header), and transparently proxies traffic
 * to the healthy backend server selected by the website's routing policy.
 *
 * <p>Prefix stripping: The /proxy prefix is stripped when forwarding to the
 * upstream backend so that requests to /proxy/api/users reach /api/users on the backend.
 */
@RestController
@RequestMapping("/proxy")
@Slf4j
public class ProxyController {

    private final HttpReverseProxyService httpReverseProxyService;

    public ProxyController(HttpReverseProxyService httpReverseProxyService) {
        this.httpReverseProxyService = httpReverseProxyService;
    }

    @RequestMapping(
        value = "/**",
        method = {
            RequestMethod.GET,
            RequestMethod.POST,
            RequestMethod.PUT,
            RequestMethod.PATCH,
            RequestMethod.DELETE,
            RequestMethod.HEAD,
            RequestMethod.OPTIONS
        }
    )
    public void proxyTraffic(HttpServletRequest request, HttpServletResponse response) {
        String requestUri = request.getRequestURI();
        // Remove "/proxy" prefix
        String targetPath = requestUri.substring("/proxy".length());
        if (targetPath.isBlank()) {
            targetPath = "/";
        }

        httpReverseProxyService.forwardRequest(request, response, targetPath);
    }
}
