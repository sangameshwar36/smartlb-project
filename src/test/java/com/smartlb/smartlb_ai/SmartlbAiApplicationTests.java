package com.smartlb.smartlb_ai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Verifies that the Spring application context loads successfully
 * against the H2 in-memory test database.
 */
@SpringBootTest
@ActiveProfiles("test")
class SmartlbAiApplicationTests {

    @Test
    void contextLoads() {
        // If the context fails to start, this test will fail with a meaningful error
    }
}
