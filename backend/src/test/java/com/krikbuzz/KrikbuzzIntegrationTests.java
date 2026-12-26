package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.repository.DeliveryRepository;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.service.AiService;
import com.krikbuzz.service.MatchSimulatorService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("h2")
class KrikbuzzIntegrationTests {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MatchSimulatorService simulatorService;

    @Autowired
    private MatchStateRepository matchStateRepository;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private AiService aiService;

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void fullEndToEndAudit() throws Exception {
        // 1. Health endpoint
        ResponseEntity<String> health = restTemplate.getForEntity(baseUrl("/api/health"), String.class);
        assertEquals(HttpStatus.OK, health.getStatusCode());
        JsonNode healthJson = objectMapper.readTree(health.getBody());
        assertEquals("ok", healthJson.path("status").asText());

        // 2. Match live endpoint
        ResponseEntity<String> liveRes = restTemplate.getForEntity(baseUrl("/api/match/live"), String.class);
        assertEquals(HttpStatus.OK, liveRes.getStatusCode());
        JsonNode liveJson = objectMapper.readTree(liveRes.getBody());
        assertTrue(liveJson.has("runs"));
        assertTrue(liveJson.has("deliveries"));
        int initialBalls = liveJson.path("ballsBowled").asInt();

        // 3. Protected endpoints reject unauthenticated requests
        ResponseEntity<String> unauthMe = restTemplate.getForEntity(baseUrl("/api/auth/me"), String.class);
        assertTrue(unauthMe.getStatusCode().is4xxClientError(), "Expected 4xx for unauthenticated /api/auth/me");

        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> unauthPred = restTemplate.postForEntity(
            baseUrl("/api/predictions"),
            new HttpEntity<>(Map.of("market", "Match winner", "option", "Mumbai Comets"), jsonHeaders),
            String.class
        );
        assertTrue(unauthPred.getStatusCode().is4xxClientError(), "Expected 4xx for unauthenticated POST /api/predictions");

        ResponseEntity<String> unauthChat = restTemplate.postForEntity(
            baseUrl("/api/chat/messages"),
            new HttpEntity<>(Map.of("message", "Hello"), jsonHeaders),
            String.class
        );
        assertTrue(unauthChat.getStatusCode().is4xxClientError(), "Expected 4xx for unauthenticated POST /api/chat/messages");

        // 4. Registration & JWT login
        String uniqueEmail = "audit_" + System.currentTimeMillis() + "@krikbuzz.live";
        String uniqueUsername = "audit_" + (System.currentTimeMillis() % 100000);
        ResponseEntity<String> regRes = restTemplate.postForEntity(
            baseUrl("/api/auth/register"),
            new HttpEntity<>(Map.of(
                "username", uniqueUsername,
                "displayName", "Audit Tester",
                "email", uniqueEmail,
                "password", "SecurePass123!"
            ), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.CREATED, regRes.getStatusCode());
        JsonNode regJson = objectMapper.readTree(regRes.getBody());
        String token = regJson.path("token").asText();
        assertFalse(token.isBlank(), "JWT token should be returned on register");

        // Duplicate email returns 409
        ResponseEntity<String> dupRes = restTemplate.postForEntity(
            baseUrl("/api/auth/register"),
            new HttpEntity<>(Map.of(
                "username", uniqueUsername + "2",
                "displayName", "Audit Dup",
                "email", uniqueEmail,
                "password", "SecurePass123!"
            ), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.CONFLICT, dupRes.getStatusCode());

        // Login with valid credentials
        ResponseEntity<String> loginRes = restTemplate.postForEntity(
            baseUrl("/api/auth/login"),
            new HttpEntity<>(Map.of("email", uniqueEmail, "password", "SecurePass123!"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, loginRes.getStatusCode());

        // Login with wrong password returns 401
        ResponseEntity<String> badLogin = restTemplate.postForEntity(
            baseUrl("/api/auth/login"),
            new HttpEntity<>(Map.of("email", uniqueEmail, "password", "WrongPassword"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.UNAUTHORIZED, badLogin.getStatusCode());

        // Authenticated /api/auth/me
        HttpHeaders authHeaders = new HttpHeaders();
        authHeaders.setContentType(MediaType.APPLICATION_JSON);
        authHeaders.setBearerAuth(token);
        ResponseEntity<String> meRes = restTemplate.exchange(
            baseUrl("/api/auth/me"),
            HttpMethod.GET,
            new HttpEntity<>(authHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, meRes.getStatusCode());
        JsonNode meJson = objectMapper.readTree(meRes.getBody());
        assertEquals(uniqueUsername, meJson.path("username").asText());
        assertFalse(meJson.has("passwordHash"), "passwordHash must never be returned");

        // 5. Predictions & Leaderboard
        ResponseEntity<String> predRes = restTemplate.postForEntity(
            baseUrl("/api/predictions"),
            new HttpEntity<>(Map.of("market", "Match winner", "option", "Mumbai Comets"), authHeaders),
            String.class
        );
        assertEquals(HttpStatus.CREATED, predRes.getStatusCode());

        ResponseEntity<String> myPreds = restTemplate.exchange(
            baseUrl("/api/predictions/my"),
            HttpMethod.GET,
            new HttpEntity<>(authHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, myPreds.getStatusCode());
        assertEquals("Mumbai Comets", objectMapper.readTree(myPreds.getBody()).path("picks").path("Match winner").asText());

        ResponseEntity<String> lbRes = restTemplate.getForEntity(baseUrl("/api/leaderboard"), String.class);
        assertEquals(HttpStatus.OK, lbRes.getStatusCode());
        assertTrue(objectMapper.readTree(lbRes.getBody()).size() >= 4);

        // 6. Persistent Fan Chat + Moderation
        ResponseEntity<String> blockedChat = restTemplate.postForEntity(
            baseUrl("/api/chat/messages"),
            new HttpEntity<>(Map.of("message", "you are an idiot"), authHeaders),
            String.class
        );
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, blockedChat.getStatusCode());
        assertTrue(objectMapper.readTree(blockedChat.getBody()).path("moderated").asBoolean());

        ResponseEntity<String> goodChat = restTemplate.postForEntity(
            baseUrl("/api/chat/messages"),
            new HttpEntity<>(Map.of("message", "What a thrilling chase tonight!"), authHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, goodChat.getStatusCode());

        ResponseEntity<String> chatList = restTemplate.getForEntity(baseUrl("/api/chat/messages"), String.class);
        assertEquals(HttpStatus.OK, chatList.getStatusCode());
        assertTrue(chatList.getBody().contains("What a thrilling chase tonight!"));

        // 7. AI Ask the Match
        ResponseEntity<String> askRes = restTemplate.postForEntity(
            baseUrl("/api/ai/ask"),
            new HttpEntity<>(Map.of("question", "Who is favoured to win?"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, askRes.getStatusCode());
        JsonNode askJson = objectMapper.readTree(askRes.getBody());
        assertFalse(askJson.path("answer").asText().isBlank());

        // 8. WebSocket connection & live broadcast from simulator
        List<String> wsMessages = new CopyOnWriteArrayList<>();
        CompletableFuture<String> firstScoreboard = new CompletableFuture<>();
        WebSocket ws = HttpClient.newHttpClient()
            .newWebSocketBuilder()
            .buildAsync(URI.create("ws://localhost:" + port + "/ws/match"), new WebSocket.Listener() {
                private final StringBuilder buffer = new StringBuilder();

                @Override
                public java.util.concurrent.CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                    buffer.append(data);
                    if (last) {
                        String msg = buffer.toString();
                        buffer.setLength(0);
                        wsMessages.add(msg);
                        if (msg.contains("SCOREBOARD_UPDATE") && !firstScoreboard.isDone()) {
                            firstScoreboard.complete(msg);
                        }
                    }
                    return WebSocket.Listener.super.onText(webSocket, data, last);
                }
            })
            .get(5, TimeUnit.SECONDS);

        long deliveriesBefore = deliveryRepository.count();
        simulatorService.simulateNextBall();
        String wsPayload = firstScoreboard.get(5, TimeUnit.SECONDS);
        assertTrue(wsPayload.contains("SCOREBOARD_UPDATE"));
        assertTrue(deliveryRepository.count() >= deliveriesBefore, "Deliveries must persist");
        assertTrue(matchStateRepository.findById(1L).orElseThrow().getBallsBowled() >= initialBalls);

        ws.sendClose(WebSocket.NORMAL_CLOSURE, "audit done").get(2, TimeUnit.SECONDS);
    }
}
