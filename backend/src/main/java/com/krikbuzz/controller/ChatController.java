package com.krikbuzz.controller;

import com.krikbuzz.model.ChatMessageEntity;
import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.ChatMessageRepository;
import com.krikbuzz.service.AiService;
import com.krikbuzz.websocket.MatchWebSocketHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ChatController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final int MAX_MESSAGES_PER_WINDOW = 5;
    private static final Duration RATE_WINDOW = Duration.ofSeconds(10);

    private final ChatMessageRepository chatMessageRepository;
    private final AiService aiService;
    private final MatchWebSocketHandler webSocketHandler;
    private final Map<Long, Deque<Instant>> rateLimits = new ConcurrentHashMap<>();

    public ChatController(
        ChatMessageRepository chatMessageRepository,
        AiService aiService,
        MatchWebSocketHandler webSocketHandler
    ) {
        this.chatMessageRepository = chatMessageRepository;
        this.aiService = aiService;
        this.webSocketHandler = webSocketHandler;
    }

    public record ChatPostRequest(@Size(max = 300) String text, @Size(max = 300) String message) {}
    public record ChatReactionRequest(@NotBlank String reaction) {}

    @GetMapping({"/chat/messages", "/matches/{matchId}/chat"})
    public List<Map<String, Object>> listMessages(@PathVariable(required = false) String matchId) {
        String resolvedMatchId = (matchId == null || matchId.isBlank()) ? "demo" : matchId;
        return chatMessageRepository
            .findTop50ByMatchIdAndModerationStatusOrderByIdDesc(resolvedMatchId, "APPROVED")
            .stream()
            .map(this::toChatMap)
            .toList();
    }

    @PostMapping({"/chat/{messageId}/react", "/matches/{matchId}/chat/{messageId}/react"})
    public ResponseEntity<?> reactToMessage(
        @PathVariable(required = false) String matchId,
        @PathVariable Long messageId,
        @Valid @RequestBody ChatReactionRequest req
    ) {
        ChatMessageEntity entity = chatMessageRepository.findById(messageId).orElse(null);
        if (entity == null) {
            return ResponseEntity.notFound().build();
        }
        switch (req.reaction().trim().toLowerCase()) {
            case "fire" -> entity.setFireCount(entity.getFireCount() + 1);
            case "clap" -> entity.setClapCount(entity.getClapCount() + 1);
            case "hundred" -> entity.setHundredCount(entity.getHundredCount() + 1);
            default -> {
                return ResponseEntity.badRequest().body(Map.of("error", "Unsupported reaction."));
            }
        }
        chatMessageRepository.save(entity);
        Map<String, Object> payload = toChatMap(entity);
        webSocketHandler.broadcast("CHAT_REACTION", payload);
        return ResponseEntity.ok(payload);
    }

    @PostMapping({"/chat/messages", "/matches/{matchId}/chat"})
    public ResponseEntity<?> postMessage(
        @PathVariable(required = false) String matchId,
        @AuthenticationPrincipal UserEntity user,
        @Valid @RequestBody ChatPostRequest req
    ) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Sign in to join the Fan Zone chat."));
        }

        if (isRateLimited(user.getId())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("error", "Rate limit exceeded: max 5 messages per 10 seconds.", "rateLimited", true));
        }

        String raw = (req.text() != null && !req.text().isBlank()) ? req.text() : req.message();
        if (raw == null || raw.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Message text is required."));
        }
        String text = raw.trim();
        AiService.ModerationResult mod = aiService.moderateChatMessage(text);
        if (!mod.allowed()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", mod.reason(), "moderated", true));
        }

        recordRateLimitHit(user.getId());

        String resolvedMatchId = (matchId == null || matchId.isBlank()) ? "demo" : matchId;
        ChatMessageEntity entity = new ChatMessageEntity();
        entity.setMatchId(resolvedMatchId);
        entity.setUserId(user.getId());
        entity.setSenderName(user.getDisplayName());
        entity.setSenderInitials(buildInitials(user.getDisplayName()));
        entity.setFlair("FAN LIVE");
        entity.setMessage(text);
        entity.setModerationStatus("APPROVED");
        chatMessageRepository.save(entity);

        Map<String, Object> payload = toChatMap(entity);
        webSocketHandler.broadcast("CHAT_MESSAGE", payload);
        return ResponseEntity.ok(payload);
    }

    private boolean isRateLimited(Long userId) {
        Deque<Instant> timestamps = rateLimits.computeIfAbsent(userId, k -> new ArrayDeque<>());
        Instant cutoff = Instant.now().minus(RATE_WINDOW);
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            return timestamps.size() >= MAX_MESSAGES_PER_WINDOW;
        }
    }

    private void recordRateLimitHit(Long userId) {
        Deque<Instant> timestamps = rateLimits.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            timestamps.addLast(Instant.now());
        }
    }

    private Map<String, Object> toChatMap(ChatMessageEntity m) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", String.valueOf(m.getId()));
        map.put("matchId", m.getMatchId());
        if (m.getUserId() != null) {
            map.put("userId", m.getUserId());
        }
        map.put("name", m.getSenderName());
        map.put("initials", m.getSenderInitials());
        map.put("time", TIME_FMT.format(m.getCreatedAt()));
        map.put("message", m.getMessage());
        map.put("flair", m.getFlair());
        map.put("reactions", Map.of(
            "fire", m.getFireCount(),
            "clap", m.getClapCount(),
            "hundred", m.getHundredCount()
        ));
        return map;
    }

    private String buildInitials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
        }
        return name.length() >= 2 ? name.substring(0, 2).toUpperCase() : name.toUpperCase();
    }
}
