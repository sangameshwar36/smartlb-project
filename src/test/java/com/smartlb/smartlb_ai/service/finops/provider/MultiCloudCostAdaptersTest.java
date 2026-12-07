package com.smartlb.smartlb_ai.service.finops.provider;

import com.smartlb.smartlb_ai.dto.finops.CloudServiceCost;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Multi-Cloud Cost Adapters & Provider Registry Tests")
class MultiCloudCostAdaptersTest {

    private final GcpCloudCostAdapter gcpAdapter = new GcpCloudCostAdapter();
    private final AzureCloudCostAdapter azureAdapter = new AzureCloudCostAdapter();
    private final AwsCostExplorerAdapter awsAdapter = new AwsCostExplorerAdapter();

    @Test
    @DisplayName("GcpCloudCostAdapter computes GKE and Cloud SQL cost breakdown")
    void testGcpCostAdapter() {
        assertThat(gcpAdapter.getProviderName()).isEqualTo("GCP_CLOUD_BILLING");
        List<CloudServiceCost> costs = gcpAdapter.getCostBreakdown("2026-11");
        assertThat(costs).isNotEmpty();
        assertThat(costs).anyMatch(c -> c.serviceName().contains("GKE"));
        assertThat(costs).anyMatch(c -> c.serviceName().contains("Cloud SQL"));

        BigDecimal total = gcpAdapter.getTotalCost("2026-11");
        assertThat(total).isGreaterThan(BigDecimal.ZERO);
        BigDecimal forecast = gcpAdapter.getForecastedCost("2026-11");
        assertThat(forecast).isGreaterThan(total);
    }

    @Test
    @DisplayName("AzureCloudCostAdapter computes AKS and Azure PostgreSQL cost breakdown")
    void testAzureCostAdapter() {
        assertThat(azureAdapter.getProviderName()).isEqualTo("AZURE_COST_MANAGEMENT");
        List<CloudServiceCost> costs = azureAdapter.getCostBreakdown("2026-11");
        assertThat(costs).isNotEmpty();
        assertThat(costs).anyMatch(c -> c.serviceName().contains("AKS"));
        assertThat(costs).anyMatch(c -> c.serviceName().contains("PostgreSQL"));

        BigDecimal total = azureAdapter.getTotalCost("2026-11");
        assertThat(total).isGreaterThan(BigDecimal.ZERO);
        BigDecimal forecast = azureAdapter.getForecastedCost("2026-11");
        assertThat(forecast).isGreaterThan(total);
    }

    @Test
    @DisplayName("MultiCloudProviderRegistry resolves adapters dynamically by string and enum")
    void testMultiCloudProviderRegistry() {
        MultiCloudProviderRegistry registry = new MultiCloudProviderRegistry(List.of(
            awsAdapter, gcpAdapter, azureAdapter
        ));

        Set<String> names = registry.getRegisteredProviderNames();
        assertThat(names).contains("AWS_COST_EXPLORER", "GCP_CLOUD_BILLING", "AZURE_COST_MANAGEMENT");

        assertThat(registry.getProvider(CloudProvider.AWS).getProviderName()).isEqualTo("AWS_COST_EXPLORER");
        assertThat(registry.getProvider(CloudProvider.GCP).getProviderName()).isEqualTo("GCP_CLOUD_BILLING");
        assertThat(registry.getProvider(CloudProvider.AZURE).getProviderName()).isEqualTo("AZURE_COST_MANAGEMENT");

        assertThat(registry.getProvider("gcp_cloud_billing").getProviderName()).isEqualTo("GCP_CLOUD_BILLING");
        assertThat(registry.getProvider("unknown_provider")).isNotNull();
    }
}
