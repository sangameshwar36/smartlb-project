package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Factory providing the registered CloudProviderAdapter corresponding to a requested cloud provider.
 */
@Component
public class CloudProviderFactory {

    private final Map<CloudProvider, CloudProviderAdapter> adapters = new EnumMap<>(CloudProvider.class);
    private final SelfHostedProviderAdapter defaultAdapter;

    @Autowired
    public CloudProviderFactory(List<CloudProviderAdapter> adapterList, SelfHostedProviderAdapter defaultAdapter) {
        this.defaultAdapter = defaultAdapter;
        for (CloudProviderAdapter adapter : adapterList) {
            adapters.put(adapter.getProvider(), adapter);
        }
    }

    public CloudProviderAdapter getAdapter(CloudProvider provider) {
        if (provider == null) {
            return defaultAdapter;
        }
        return adapters.getOrDefault(provider, defaultAdapter);
    }
}

