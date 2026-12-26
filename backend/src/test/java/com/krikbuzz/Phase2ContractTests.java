package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.service.MatchSimulatorService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("h2")
class Phase2ContractTests {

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
    private UserRepository userRepository;

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void phase2M4PredictionsLockingScoringAndDuplicatePrevention() throws Exception {
        // Verify exact bucket scoring rules: 10 exact, 3 adjacent, 0 non-adjacent
        assertEquals(10, MatchSimulatorService.scoreBucket("0-5", "0-5"));
        assertEquals(10, MatchSimulatorService.scoreBucket("6-10", "6-10"));
        assertEquals(10, MatchSimulatorService.scoreBucket("11+", "11+"));
        assertEquals(3, MatchSimulatorService.scoreBucket("0-5", "6-10"));
        assertEquals(3, MatchSimulatorService.scoreBucket("6-10", "0-5"));
        assertEquals(3, MatchSimulatorService.scoreBucket("6-10", "11+"));
        assertEquals(3, MatchSimulatorService.scoreBucket("11+", "6-10"));
        assertEquals(0, MatchSimulatorService.scoreBucket("0-5", "11+"));
        assertEquals(0, MatchSimulatorService.scoreBucket("11+", "0-5"));

        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        // Verify markets endpoint includes exact 0-5, 6-10, 11+ buckets
        ResponseEntity<String> marketsRes = restTemplate.getForEntity(baseUrl("/api/predictions/markets"), String.class);
        assertEquals(HttpStatus.OK, marketsRes.getStatusCode());
        JsonNode buckets = objectMapper.readTree(marketsRes.getBody()).path("Next over runs");
        assertEquals("0-5", buckets.get(0).asText());
        assertEquals("6-10", buckets.get(1).asText());
        assertEquals("11+", buckets.get(2).asText());

        // Sign up two fans
        String email1 = "p2_fan1_" + System.currentTimeMillis() + "@krikbuzz.live";
        String user1 = "p2f1_" + (System.currentTimeMillis() % 100000);
        ResponseEntity<String> reg1 = restTemplate.postForEntity(
            baseUrl("/api/auth/signup"),
            new HttpEntity<>(Map.of("username", user1, "displayName", "Fan One", "email", email1, "password", "Pass1234!"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.CREATED, reg1.getStatusCode());
        String token1 = objectMapper.readTree(reg1.getBody()).path("token").asText();

        HttpHeaders auth1 = new HttpHeaders();
        auth1.setContentType(MediaType.APPLICATION_JSON);
        auth1.setBearerAuth(token1);

        // Ensure current over has not started (ballsBowled % 6 == 0)
        MatchStateEntity state = matchStateRepository.findByMatchId("demo").orElseThrow();
        int testOver = (state.getBallsBowled() / 6) + 2;

        // Submit prediction for testOver
        ResponseEntity<String> pred1 = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/predictions"),
            new HttpEntity<>(Map.of("market", "Next over runs", "bucket", "6-10", "overNumber", testOver, "innings", 1), auth1),
            String.class
        );
        assertEquals(HttpStatus.CREATED, pred1.getStatusCode());

        // Duplicate submission for same over must be rejected (409)
        ResponseEntity<String> dupPred = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/predictions"),
            new HttpEntity<>(Map.of("market", "Next over runs", "bucket", "0-5", "overNumber", testOver, "innings", 1), auth1),
            String.class
        );
        assertEquals(HttpStatus.CONFLICT, dupPred.getStatusCode());

        // Trigger 1 ball so current over has started, then verify locking for already-started over
        simulatorService.simulateNextBallForMatch("demo");
        MatchStateEntity afterBall = matchStateRepository.findByMatchId("demo").orElseThrow();
        int startedOver = (afterBall.getBallsBowled() / 6) + 1;
        if (afterBall.getBallsBowled() % 6 > 0) {
            ResponseEntity<String> lockedPred = restTemplate.postForEntity(
                baseUrl("/api/matches/demo/predictions"),
                new HttpEntity<>(Map.of("market", "Next over runs", "bucket", "0-5", "overNumber", startedOver, "innings", 1), auth1),
                String.class
            );
            assertEquals(HttpStatus.CONFLICT, lockedPred.getStatusCode());
            assertTrue(objectMapper.readTree(lockedPred.getBody()).path("locked").asBoolean());
        }

        // Resolve testOver with 8 runs (bucket 6-10) -> Fan One gets +10 points
        int pointsBefore = userRepository.findByUsername(user1).orElseThrow().getPoints();
        simulatorService.resolveOverPredictions(afterBall, testOver, 8);
        UserEntity updatedUser = userRepository.findByUsername(user1).orElseThrow();
        assertEquals(pointsBefore + 10, updatedUser.getPoints());
        assertEquals(1, updatedUser.getCorrectCalls());
    }

    @Test
    void phase2M5ChatRateLimitAnd422Moderation() throws Exception {
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        String email = "p2_chat_" + System.currentTimeMillis() + "@krikbuzz.live";
        String username = "p2c_" + (System.currentTimeMillis() % 100000);
        ResponseEntity<String> reg = restTemplate.postForEntity(
            baseUrl("/api/auth/signup"),
            new HttpEntity<>(Map.of("username", username, "displayName", "Chat Fan", "email", email, "password", "Pass1234!"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.CREATED, reg.getStatusCode());
        String token = objectMapper.readTree(reg.getBody()).path("token").asText();

        HttpHeaders auth = new HttpHeaders();
        auth.setContentType(MediaType.APPLICATION_JSON);
        auth.setBearerAuth(token);

        // Abusive message returns HTTP 422
        ResponseEntity<String> abusive = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/chat"),
            new HttpEntity<>(Map.of("message", "You are such a stupid idiot"), auth),
            String.class
        );
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, abusive.getStatusCode());

        // 5 valid messages in 10 seconds succeed, and reactions persist
        String firstMsgId = null;
        for (int i = 1; i <= 5; i++) {
            ResponseEntity<String> ok = restTemplate.postForEntity(
                baseUrl("/api/matches/demo/chat"),
                new HttpEntity<>(Map.of("message", "Great shot number " + i), auth),
                String.class
            );
            assertEquals(HttpStatus.OK, ok.getStatusCode());
            if (i == 1) {
                firstMsgId = objectMapper.readTree(ok.getBody()).path("id").asText();
            }
        }

        ResponseEntity<String> reactRes = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/chat/" + firstMsgId + "/react"),
            new HttpEntity<>(Map.of("reaction", "fire"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, reactRes.getStatusCode());
        assertEquals(1, objectMapper.readTree(reactRes.getBody()).path("reactions").path("fire").asInt());

        // 6th message within 10 seconds hits rate limit (429)
        ResponseEntity<String> rateLimited = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/chat"),
            new HttpEntity<>(Map.of("message", "Message 6 spam"), auth),
            String.class
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rateLimited.getStatusCode());
    }

    @Test
    void phase2M6NonBlockingCommentaryAndAskMatchGrounding() throws Exception {
        long startMs = System.currentTimeMillis();
        simulatorService.simulateNextBallForMatch("demo");
        long elapsedMs = System.currentTimeMillis() - startMs;
        assertTrue(elapsedMs < 1000, "Ball simulation must never block live delivery; took " + elapsedMs + "ms");

        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        // Answerable question from stored match data via /api/matches/demo/ask
        ResponseEntity<String> answerable = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/ask"),
            new HttpEntity<>(Map.of("question", "Who is favoured to win and what is the score?"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, answerable.getStatusCode());
        String ansText = objectMapper.readTree(answerable.getBody()).path("answer").asText();
        assertTrue(ansText.contains("Mumbai Comets") || ansText.contains("%"));

        // Verify /api/matches/demo/leaderboard
        ResponseEntity<String> matchBoard = restTemplate.getForEntity(baseUrl("/api/matches/demo/leaderboard"), String.class);
        assertEquals(HttpStatus.OK, matchBoard.getStatusCode());
        assertTrue(objectMapper.readTree(matchBoard.getBody()).isArray());

        // Unanswerable / out-of-scope question must be refused without inventing stats
        ResponseEntity<String> unsupported = restTemplate.postForEntity(
            baseUrl("/api/ai/ask"),
            new HttpEntity<>(Map.of("question", "What was the weather in Melbourne during the 1992 final?"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, unsupported.getStatusCode());
        String refuseText = objectMapper.readTree(unsupported.getBody()).path("answer").asText().toLowerCase();
        assertTrue(refuseText.contains("only answer") || refuseText.contains("cannot"));

        // Verify match completion resultText calculations (chase win, 20-over defence win, tie, live)
        MatchStateEntity chaseWin = new MatchStateEntity();
        chaseWin.setStatus("COMPLETED");
        chaseWin.setRuns(194);
        chaseWin.setTarget(193);
        chaseWin.setWickets(5);
        chaseWin.setBallsBowled(118);
        assertEquals("Mumbai Comets won by 5 wickets", MatchSimulatorService.computeResultText(chaseWin));

        MatchStateEntity defendWin = new MatchStateEntity();
        defendWin.setStatus("COMPLETED");
        defendWin.setRuns(185);
        defendWin.setTarget(193);
        defendWin.setWickets(7);
        defendWin.setBallsBowled(120);
        assertEquals("Harbour Hawks won by 7 runs", MatchSimulatorService.computeResultText(defendWin));

        MatchStateEntity tied = new MatchStateEntity();
        tied.setStatus("COMPLETED");
        tied.setRuns(192);
        tied.setTarget(193);
        tied.setBallsBowled(120);
        assertEquals("Match tied", MatchSimulatorService.computeResultText(tied));

        MatchStateEntity live = new MatchStateEntity();
        live.setStatus("LIVE");
        live.setRuns(160);
        live.setTarget(193);
        live.setBallsBowled(100);
        assertEquals("", MatchSimulatorService.computeResultText(live));
    }
}
