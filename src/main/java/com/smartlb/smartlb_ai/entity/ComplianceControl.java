package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Standard compliance control catalog (e.g. NIST, SOC2, ISO27001).
 */
@Entity
@Table(name = "compliance_controls", indexes = {
        @Index(name = "idx_compliance_controls_code", columnList = "control_code", unique = true),
        @Index(name = "idx_compliance_controls_category", columnList = "category")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplianceControl {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "control_code", nullable = false, unique = true, length = 30)
    private String controlCode;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "category", nullable = false, length = 60)
    private String category;

    @Column(name = "description", nullable = false, length = 1000)
    private String description;

    @Column(name = "requirement_summary", length = 1000)
    private String requirementSummary;
}
