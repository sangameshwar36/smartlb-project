package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RoutingPolicyRepository extends JpaRepository<RoutingPolicy, Long> {

    Optional<RoutingPolicy> findByWebsite(Website website);

    long countByWebsite_Tenant(Tenant tenant);
}
