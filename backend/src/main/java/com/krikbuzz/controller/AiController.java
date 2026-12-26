package com.krikbuzz.controller;

import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.service.AiService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AiController {

    private final MatchStateRepository matchStateRepository;
    private final AiService aiService;

    public AiController(MatchStateRepository matchStateRepository, AiService aiService) {
        this.matchStateRepository = matchStateRepository;
        this.aiService = aiService;
    }

    public record AskRequest(@NotBlank String question) {}

    @PostMapping({"/ai/ask", "/matches/{matchId}/ask"})
    public ResponseEntity<?> ask(
        @PathVariable(required = false) String matchId,
        @Valid @RequestBody AskRequest req
    ) {
        String resolvedMatchId = (matchId == null || matchId.isBlank()) ? "demo" : matchId;
        MatchStateEntity state = matchStateRepository.findByMatchId(resolvedMatchId).orElse(null);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }
        String answer = aiService.askTheMatch(state, req.question().trim());
        return ResponseEntity.ok(Map.of(
            "matchId", resolvedMatchId,
            "question", req.question().trim(),
            "answer", answer,
            "provider", aiService.activeProviderName()
        ));
    }
}
