package com.smartlb.smartlb_ai.dto.edgerule;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DryRunSimulationRequest {
    private String method; // GET, POST, etc.
    private String path; // /api/data
    private String clientIp; // 192.168.1.100
    private String userAgent; // Mozilla/5.0...
    private String geoCountry; // US
    private Map<String, String> headers;
    private Map<String, String> queryParams;
}
