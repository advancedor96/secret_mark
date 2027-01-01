package dev.ding.secretmark;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.marks.enabled=false")
@AutoConfigureMockMvc
class DeploymentWithoutSheetTest {
    @Autowired
    MockMvc mvc;

    @Test
    void healthWorksWithoutSheetAndMarkingIsUnavailable() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.marksEnabled").value(false));
        mvc.perform(get("/api/marks?month=2027-01"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(put("/api/marks/2027-01-01")
                        .contentType("application/json")
                        .content("{\"marked\":true}"))
                .andExpect(status().isServiceUnavailable());
    }
}
