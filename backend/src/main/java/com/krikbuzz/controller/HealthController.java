package com.krikbuzz.controller;

import com.krikbuzz.service.AiService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final AiService aiService;

    public HealthController(AiService aiService) {
        this.aiService = aiService;
    }

    @GetMapping
    public Map<String, Object> health() {
        return Map.of(
            "status", "ok",
            "service", "krikbuzz-backend",
            "aiProvider", aiService.activeProviderName()
        );
    }
}
