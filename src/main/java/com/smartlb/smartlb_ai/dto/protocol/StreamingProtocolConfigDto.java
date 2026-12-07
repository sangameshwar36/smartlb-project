package com.smartlb.smartlb_ai.dto.protocol;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Protocol configuration for a website: WebSockets, SSE, and gRPC/HTTP2 toggles and limits.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StreamingProtocolConfigDto {
    @Builder.Default
    private Boolean allowWebSockets = Boolean.TRUE;
    @Builder.Default
    private Boolean allowSseStreaming = Boolean.TRUE;
    @Builder.Default
    private Boolean allowGrpcHttp2 = Boolean.TRUE;
    @Builder.Default
    private Integer maxConcurrentStreamsPerTenant = 1000;
    @Builder.Default
    private Integer streamIdleTimeoutSeconds = 300;

    public boolean isAllowWebSockets() {
        return allowWebSockets == null || allowWebSockets;
    }

    public boolean isAllowSseStreaming() {
        return allowSseStreaming == null || allowSseStreaming;
    }

    public boolean isAllowGrpcHttp2() {
        return allowGrpcHttp2 == null || allowGrpcHttp2;
    }
}
