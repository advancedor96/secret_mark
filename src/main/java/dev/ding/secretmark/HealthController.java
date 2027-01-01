package dev.ding.secretmark;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {
    private final boolean marksEnabled;

    public HealthController(@Value("${app.marks.enabled:true}") boolean marksEnabled) {
        this.marksEnabled = marksEnabled;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of("status", "ok", "marksEnabled", marksEnabled);
    }
}
