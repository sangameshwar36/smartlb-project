package com.smartlb.smartlb_ai.service.finops.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified multi-cloud provider registry for dynamic resolution of telemetry and cost adapters
 * across AWS, GCP, Azure, and simulated/on-premises environments.
 */
@Component
@Slf4j
public class MultiCloudProviderRegistry {

    private final Map<String, CloudCostProvider> providersByName = new ConcurrentHashMap<>();
    private final Map<CloudProvider, CloudCostProvider> providersByEnum = new ConcurrentHashMap<>();

    public MultiCloudProviderRegistry(List<CloudCostProvider> providers) {
        for (CloudCostProvider provider : providers) {
            String name = provider.getProviderName().toUpperCase(Locale.ROOT);
            providersByName.put(name, provider);

            if (name.contains("AWS")) {
                providersByEnum.put(CloudProvider.AWS, provider);
            } else if (name.contains("GCP")) {
                providersByEnum.put(CloudProvider.GCP, provider);
            } else if (name.contains("AZURE")) {
                providersByEnum.put(CloudProvider.AZURE, provider);
            } else if (name.contains("SIMULATED")) {
                providersByEnum.put(CloudProvider.SELF_HOSTED, provider);
            }
        }
        log.info("Initialized MultiCloudProviderRegistry with {} cost adapters: {}",
            providersByName.size(), providersByName.keySet());
    }

    public CloudCostProvider getProvider(String name) {
        if (name == null) {
            return getDefaultProvider();
        }
        CloudCostProvider p = providersByName.get(name.toUpperCase(Locale.ROOT));
        return p != null ? p : getDefaultProvider();
    }

    public CloudCostProvider getProvider(CloudProvider provider) {
        if (provider == null) {
            return getDefaultProvider();
        }
        CloudCostProvider p = providersByEnum.get(provider);
        return p != null ? p : getDefaultProvider();
    }

    public List<CloudCostProvider> getAllProviders() {
        return new ArrayList<>(providersByName.values());
    }

    public Set<String> getRegisteredProviderNames() {
        return Collections.unmodifiableSet(providersByName.keySet());
    }

    private CloudCostProvider getDefaultProvider() {
        // Fall back to SELF_HOSTED / SIMULATED or first available
        if (providersByEnum.containsKey(CloudProvider.SELF_HOSTED)) {
            return providersByEnum.get(CloudProvider.SELF_HOSTED);
        }
        return providersByName.values().iterator().next();
    }
}
