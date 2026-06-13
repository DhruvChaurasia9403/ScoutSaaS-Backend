package com.veloraa.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The global rate-limit filter returns 429 once the per-minute cap is exceeded. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = "veloraa.ratelimit.requests-per-minute=3")
class RateLimitTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void returns429AfterLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        }
        mvc.perform(get("/actuator/health")).andExpect(status().isTooManyRequests());
    }
}
