package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.CloudPricingRate;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CloudPricingRateRepository extends JpaRepository<CloudPricingRate, Long> {
    List<CloudPricingRate> findByProvider(CloudProvider provider);
    List<CloudPricingRate> findByProviderAndRegion(CloudProvider provider, String region);

    @Query("SELECT c FROM CloudPricingRate c WHERE c.provider = :provider AND c.region = :region AND c.resourceType = :resourceType AND c.tierOrSize = :tierOrSize")
    Optional<CloudPricingRate> findByProviderAndRegionAndResourceTypeAndTierOrSize(
        @Param("provider") CloudProvider provider,
        @Param("region") String region,
        @Param("resourceType") InfrastructureResourceType resourceType,
        @Param("tierOrSize") String tierOrSize
    );
}
