package org.example.employeemanagement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "rate.limit.capacity=3")
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsRequestsExceedingBucketCapacity() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/actuator/health"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().string("Too many requests"));
    }
}
