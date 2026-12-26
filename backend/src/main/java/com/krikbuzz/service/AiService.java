package com.krikbuzz.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.model.MatchStateEntity;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AiService {

    private static final Set<String> BLOCKED_TERMS = Set.of(
        "idiot", "stupid", "moron", "trash", "loser", "scam", "cheat", "fixer",
        "hate", "kill", "die", "fuck", "shit", "bitch", "asshole", "bastard"
    );

    private static final List<String> SUPPORTED_ASK_KEYWORDS = List.of(
        "win", "chance", "favour", "favor", "score", "target", "need", "run",
        "over", "rate", "striker", "batter", "bowler", "partnership", "wicket",
        "status", "venue", "team", "chase", "ball", "who", "how many", "what is the score"
    );

    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build();
    private final ObjectMapper objectMapper;
    private final String provider;
    private final String geminiApiKey;
    private final String geminiModel;
    private final String groqApiKey;
    private final String groqModel;

    public AiService(
        ObjectMapper objectMapper,
        @Value("${app.ai.provider:auto}") String provider,
        @Value("${app.ai.gemini.api-key:}") String geminiApiKey,
        @Value("${app.ai.gemini.model:gemini-2.0-flash}") String geminiModel,
        @Value("${app.ai.groq.api-key:}") String groqApiKey,
        @Value("${app.ai.groq.model:llama-3.1-8b-instant}") String groqModel
    ) {
        this.objectMapper = objectMapper;
        this.provider = provider;
        this.geminiApiKey = geminiApiKey == null ? "" : geminiApiKey.trim();
        this.geminiModel = geminiModel;
        this.groqApiKey = groqApiKey == null ? "" : groqApiKey.trim();
        this.groqModel = groqModel;
    }

    public record ModerationResult(boolean allowed, String reason) {}

    public boolean isLiveAiConfigured() {
        return !geminiApiKey.isEmpty() || !groqApiKey.isEmpty();
    }

    public String activeProviderName() {
        if ("groq".equalsIgnoreCase(provider) && !groqApiKey.isEmpty()) return "groq";
        if ("gemini".equalsIgnoreCase(provider) && !geminiApiKey.isEmpty()) return "gemini";
        if (!geminiApiKey.isEmpty()) return "gemini";
        if (!groqApiKey.isEmpty()) return "groq";
        return "local-fallback";
    }

    /**
     * Immediate deterministic commentary using ONLY the ball data (never blocks live delivery).
     */
    public String immediateBallCommentary(int runs, boolean wicket, String striker, String bowler) {
        return fallbackCommentary(runs, wicket, striker, bowler);
    }

    /**
     * Asynchronous AI commentary generated ONLY from ball data.
     */
    public CompletableFuture<String> generateBallCommentaryAsync(
        String ballLabel,
        int runs,
        boolean wicket,
        String striker,
        String bowler
    ) {
        String deterministic = fallbackCommentary(runs, wicket, striker, bowler);
        if (!isLiveAiConfigured()) {
            return CompletableFuture.completedFuture(deterministic);
        }
        String prompt = String.format(
            "You are a crisp T20 cricket broadcaster. Write ONE vivid commentary sentence (max 20 words) using ONLY this ball data: " +
            "Ball %s, Bowler: %s, Batter: %s, Outcome: %s.",
            ballLabel, bowler, striker, wicket ? "WICKET" : (runs + " run(s)")
        );
        return CompletableFuture.supplyAsync(() -> {
            String aiText = callLlm(prompt, 55);
            if (aiText != null && !aiText.isBlank()) {
                return aiText.replaceAll("^\"|\"$", "").trim();
            }
            return deterministic;
        });
    }

    public String askTheMatch(MatchStateEntity state, String question) {
        int ballsRemaining = Math.max(0, 120 - state.getBallsBowled());
        int runsNeeded = Math.max(0, state.getTarget() - state.getRuns());
        double currentRr = state.getBallsBowled() == 0 ? 0.0 : (state.getRuns() * 6.0) / state.getBallsBowled();
        double requiredRr = ballsRemaining == 0 ? 0.0 : (runsNeeded * 6.0) / ballsRemaining;

        if (!isLiveAiConfigured()) {
            return fallbackMatchAnswer(state, question, runsNeeded, ballsRemaining, requiredRr);
        }

        String prompt = String.format(
            "You are Krikbuzz AI Analyst. Answer the fan's question in 2-3 concise sentences using ONLY these stored live match facts. " +
            "STRICT RULE: Never invent statistics, career averages, weather, pitch reports, or external facts. " +
            "If the question cannot be answered from the stored match facts below, refuse clearly by saying: " +
            "\"I can only answer using the current live match data and cannot verify that question.\"\n" +
            "Match: %s vs %s (%s). Score: %d/%d in %s overs. Target: %d. Need %d off %d balls.\n" +
            "Current RR: %.2f, Required RR: %.2f. Win Probability (%s): %d%%.\n" +
            "Batters: %s %d*(%d), %s %d*(%d). Bowler: %s. Partnership: %d (%d).\n" +
            "Question: %s",
            state.getBattingTeam(), state.getBowlingTeam(), state.getVenue(),
            state.getRuns(), state.getWickets(), formatOvers(state.getBallsBowled()),
            state.getTarget(), runsNeeded, ballsRemaining,
            currentRr, requiredRr, state.getBattingTeam(), state.getWinProbability(),
            state.getStrikerName(), state.getStrikerRuns(), state.getStrikerBalls(),
            state.getNonStrikerName(), state.getNonStrikerRuns(), state.getNonStrikerBalls(),
            state.getBowlerName(), state.getPartnershipRuns(), state.getPartnershipBalls(),
            question
        );

        String aiText = callLlm(prompt, 140);
        if (aiText != null && !aiText.isBlank()) {
            return aiText.trim();
        }
        return fallbackMatchAnswer(state, question, runsNeeded, ballsRemaining, requiredRr);
    }

    /**
     * Fail-closed moderation: if local filter flags OR external AI moderation fails/flags, reject with reason.
     */
    public ModerationResult moderateChatMessage(String message) {
        String lower = message.toLowerCase();
        for (String term : BLOCKED_TERMS) {
            if (lower.matches(".*\\b" + term + "\\b.*")) {
                return new ModerationResult(false, "Message blocked by AI moderation: please keep Fan Zone respectful.");
            }
        }
        if (lower.contains("http://") || lower.contains("https://")) {
            return new ModerationResult(false, "Message blocked by AI moderation: external links are not allowed.");
        }

        if (isLiveAiConfigured()) {
            String prompt = "Classify if this cricket fan chat message is safe to post (no hate speech, harassment, slurs, or spam). " +
                "Reply ONLY with 'ALLOW' or 'BLOCK: <short reason>'. Message: \"" + message.replace("\"", "'") + "\"";
            String verdict = callLlm(prompt, 25);
            if (verdict == null || verdict.isBlank()) {
                return new ModerationResult(false, "Message could not be verified by AI moderation right now.");
            }
            String upper = verdict.trim().toUpperCase();
            if (!upper.startsWith("ALLOW")) {
                String reason = verdict.contains(":") ? verdict.substring(verdict.indexOf(':') + 1).trim() : "Flagged by AI moderation.";
                return new ModerationResult(false, "Message blocked by AI moderation: " + reason);
            }
        }
        return new ModerationResult(true, "APPROVED");
    }

    private String callLlm(String prompt, int maxTokens) {
        try {
            String active = activeProviderName();
            if ("gemini".equals(active)) {
                return callGemini(prompt, maxTokens);
            }
            if ("groq".equals(active)) {
                return callGroq(prompt, maxTokens);
            }
        } catch (Exception ignored) {
            // Handled by caller (fallback for commentary/ask, fail-closed for moderation)
        }
        return null;
    }

    private String callGemini(String prompt, int maxTokens) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel + ":generateContent?key=" + geminiApiKey;
        Map<String, Object> body = Map.of(
            "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
            "generationConfig", Map.of("maxOutputTokens", maxTokens, "temperature", 0.5)
        );
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(4))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
            .build();
        HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() >= 200 && res.statusCode() < 300) {
            JsonNode root = objectMapper.readTree(res.body());
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (!textNode.isMissingNode()) return textNode.asText();
        }
        return null;
    }

    private String callGroq(String prompt, int maxTokens) throws Exception {
        String url = "https://api.groq.com/openai/v1/chat/completions";
        Map<String, Object> body = Map.of(
            "model", groqModel,
            "messages", List.of(Map.of("role", "user", "content", prompt)),
            "max_tokens", maxTokens,
            "temperature", 0.5
        );
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(4))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + groqApiKey)
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
            .build();
        HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() >= 200 && res.statusCode() < 300) {
            JsonNode root = objectMapper.readTree(res.body());
            JsonNode textNode = root.path("choices").path(0).path("message").path("content");
            if (!textNode.isMissingNode()) return textNode.asText();
        }
        return null;
    }

    private String fallbackCommentary(int runs, boolean wicket, String striker, String bowler) {
        if (wicket) {
            return String.format("OUT! %s beats %s in the air and the fielder makes no mistake in the deep!", bowler, striker);
        }
        return switch (runs) {
            case 6 -> String.format("SIX! %s launches %s high over long-on — massive hit into the stands!", striker, bowler);
            case 4 -> String.format("FOUR! %s threads the cover gap off %s with crisp timing.", striker, bowler);
            case 2 -> String.format("%s tucks %s into the leg-side pocket and sprints back for two.", striker, bowler);
            case 1 -> String.format("%s opens the face against %s and rotates strike with an easy single.", striker, bowler);
            default -> String.format("Dot ball! %s hits the hard length and keeps %s quiet.", bowler, striker);
        };
    }

    private String fallbackMatchAnswer(
        MatchStateEntity state,
        String question,
        int runsNeeded,
        int ballsRemaining,
        double requiredRr
    ) {
        String q = question.toLowerCase();
        boolean supported = SUPPORTED_ASK_KEYWORDS.stream().anyMatch(q::contains);
        if (!supported) {
            return "I can only answer using the stored live match data (score, run rate, batters, bowler, and win probability). I cannot answer external or unsupported questions.";
        }
        if (q.contains("win") || q.contains("chance") || q.contains("favour") || q.contains("favor")) {
            return String.format(
                "%s currently hold a %d%% win probability at %d/%d. With %d needed off %d balls, one big over shifts the pressure.",
                state.getBattingTeam(), state.getWinProbability(), state.getRuns(), state.getWickets(), runsNeeded, ballsRemaining
            );
        }
        if (q.contains("run") || q.contains("over") || q.contains("rate")) {
            return String.format(
                "The required rate is %.2f runs per over (%d needed from %d balls). %s is bowling and %s are %d/%d.",
                requiredRr, runsNeeded, ballsRemaining, state.getBowlerName(), state.getBattingTeam(), state.getRuns(), state.getWickets()
            );
        }
        if (q.contains("wicket") || q.contains("batter") || q.contains("striker") || q.contains("key")) {
            return String.format(
                "%s (%d* off %d) and %s (%d* off %d) have built a %d-run stand. Bowler: %s.",
                state.getStrikerName(), state.getStrikerRuns(), state.getStrikerBalls(),
                state.getNonStrikerName(), state.getNonStrikerRuns(), state.getNonStrikerBalls(),
                state.getPartnershipRuns(), state.getBowlerName()
            );
        }
        return String.format(
            "%s are %d/%d (%s overs), needing %d runs from %d balls at %.2f RPO. Win probability stands at %d%%.",
            state.getBattingTeam(), state.getRuns(), state.getWickets(), formatOvers(state.getBallsBowled()),
            runsNeeded, ballsRemaining, requiredRr, state.getWinProbability()
        );
    }

    public static String formatOvers(int ballsBowled) {
        return (ballsBowled / 6) + "." + (ballsBowled % 6);
    }
}
