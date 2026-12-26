package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "app.simulator.enabled=false"
)
@ActiveProfiles("h2")
class Phase1ContractTests {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void phase1M1M2M3ContractsAndReconnectReplay() throws Exception {
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

        // 1. GET /api/health returns {"status":"ok"}
        ResponseEntity<String> healthRes = restTemplate.getForEntity(baseUrl("/api/health"), String.class);
        assertEquals(HttpStatus.OK, healthRes.getStatusCode());
        assertEquals("ok", objectMapper.readTree(healthRes.getBody()).path("status").asText());

        // 2. M1: POST /api/auth/signup with exact contract {email, password, name} creates FAN role
        String email = "phase1_" + System.currentTimeMillis() + "@krikbuzz.live";
        ResponseEntity<String> signupRes = restTemplate.postForEntity(
            baseUrl("/api/auth/signup"),
            new HttpEntity<>(Map.of(
                "name", "Phase1 Fan",
                "email", email,
                "password", "FanPass123!"
            ), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.CREATED, signupRes.getStatusCode());
        JsonNode signupJson = objectMapper.readTree(signupRes.getBody());
        String fanToken = signupJson.path("token").asText();
        assertEquals("FAN", signupJson.path("user").path("role").asText());
        assertFalse(fanToken.isBlank());

        // 3. M1: POST /api/auth/login with seeded ADMIN
        ResponseEntity<String> adminLogin = restTemplate.postForEntity(
            baseUrl("/api/auth/login"),
            new HttpEntity<>(Map.of("email", "admin@krikbuzz.live", "password", "admin123"), jsonHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, adminLogin.getStatusCode());
        JsonNode adminJson = objectMapper.readTree(adminLogin.getBody());
        String adminToken = adminJson.path("token").asText();
        assertEquals("ADMIN", adminJson.path("user").path("role").asText());

        // 4. M1: Server-enforced ADMIN role on POST /api/matches/demo/simulate
        ResponseEntity<String> unauthSim = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/simulate"),
            new HttpEntity<>(jsonHeaders),
            String.class
        );
        assertTrue(unauthSim.getStatusCode().is4xxClientError());

        HttpHeaders fanHeaders = new HttpHeaders();
        fanHeaders.setContentType(MediaType.APPLICATION_JSON);
        fanHeaders.setBearerAuth(fanToken);
        ResponseEntity<String> fanSim = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/simulate"),
            new HttpEntity<>(fanHeaders),
            String.class
        );
        assertEquals(HttpStatus.FORBIDDEN, fanSim.getStatusCode());

        HttpHeaders adminHeaders = new HttpHeaders();
        adminHeaders.setContentType(MediaType.APPLICATION_JSON);
        adminHeaders.setBearerAuth(adminToken);

        // 5. M2: GET /api/matches includes "demo"
        ResponseEntity<String> matchesRes = restTemplate.getForEntity(baseUrl("/api/matches"), String.class);
        assertEquals(HttpStatus.OK, matchesRes.getStatusCode());
        JsonNode matchesArr = objectMapper.readTree(matchesRes.getBody());
        assertTrue(matchesArr.isArray() && matchesArr.size() >= 1);
        assertEquals("demo", matchesArr.get(0).path("id").asText());
        assertTrue(matchesArr.get(0).has("runs"));
        assertTrue(matchesArr.get(0).has("wickets"));
        assertTrue(matchesArr.get(0).has("overs"));
        assertTrue(matchesArr.get(0).has("currentRunRate"));

        // 6. Trigger 3 simulated balls via ADMIN endpoint and verify strictly increasing seq
        int s1 = triggerAdminBall(adminHeaders);
        int s2 = triggerAdminBall(adminHeaders);
        int s3 = triggerAdminBall(adminHeaders);
        assertEquals(s1 + 1, s2);
        assertEquals(s2 + 1, s3);

        // 7. M2: GET /api/matches/demo/balls?since=(s1 - 1) -> {"balls": [...]}
        ResponseEntity<String> ballsRes = restTemplate.getForEntity(
            baseUrl("/api/matches/demo/balls?since=" + (s1 - 1)),
            String.class
        );
        assertEquals(HttpStatus.OK, ballsRes.getStatusCode());
        JsonNode ballsArr = objectMapper.readTree(ballsRes.getBody()).path("balls");
        assertTrue(ballsArr.isArray() && ballsArr.size() >= 3);
        assertEquals(s1, ballsArr.get(0).path("seq").asInt());
        assertEquals(s2, ballsArr.get(1).path("seq").asInt());
        assertEquals(s3, ballsArr.get(2).path("seq").asInt());

        ResponseEntity<String> unknownBalls = restTemplate.getForEntity(
            baseUrl("/api/matches/nonexistent/balls?since=0"),
            String.class
        );
        assertEquals(HttpStatus.NOT_FOUND, unknownBalls.getStatusCode());

        // 8. M3: WebSocket /ws?matchId=demo&since=(s1 - 1) replays missed balls in order before new live ball
        BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
        WebSocket ws = HttpClient.newHttpClient()
            .newWebSocketBuilder()
            .buildAsync(URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=" + (s1 - 1)), new WebSocket.Listener() {
                private final StringBuilder buf = new StringBuilder();

                @Override
                public java.util.concurrent.CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                    buf.append(data);
                    if (last) {
                        try {
                            received.add(objectMapper.readTree(buf.toString()));
                        } catch (Exception ignored) {
                        }
                        buf.setLength(0);
                    }
                    return WebSocket.Listener.super.onText(webSocket, data, last);
                }
            })
            .get(5, TimeUnit.SECONDS);

        // Verify replayed balls s1, s2, s3 arrive in exact order
        JsonNode r1 = received.poll(2, TimeUnit.SECONDS);
        JsonNode r2 = received.poll(2, TimeUnit.SECONDS);
        JsonNode r3 = received.poll(2, TimeUnit.SECONDS);
        assertNotNull(r1);
        assertNotNull(r2);
        assertNotNull(r3);
        assertEquals("ball", r1.path("type").asText());
        assertEquals(s1, r1.path("seq").asInt());
        assertEquals(s2, r2.path("seq").asInt());
        assertEquals(s3, r3.path("seq").asInt());

        // Trigger a new live ball s4 and verify delivery within 1 second
        long beforeLive = System.currentTimeMillis();
        int s4 = triggerAdminBall(adminHeaders);
        assertEquals(s3 + 1, s4);

        JsonNode r4 = null;
        while (System.currentTimeMillis() - beforeLive < 1000) {
            JsonNode next = received.poll(1000, TimeUnit.MILLISECONDS);
            if (next != null && next.path("seq").asInt() == s4) {
                r4 = next;
                break;
            }
        }
        assertNotNull(r4, "Live ball s4 should arrive via WebSocket within 1 second");
        assertEquals("ball", r4.path("type").asText());
        assertEquals(s4, r4.path("seq").asInt());

        ws.sendClose(WebSocket.NORMAL_CLOSURE, "phase1 verified").get(2, TimeUnit.SECONDS);

        // 9. M3 Load Check: 50 simultaneous WebSocket clients all receive live ball within 1 second
        int clientCount = 50;
        HttpClient sharedClient = HttpClient.newHttpClient();
        List<WebSocket> swarm = new java.util.ArrayList<>(clientCount);
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(clientCount);
        int targetSeq = s4 + 1;

        for (int i = 0; i < clientCount; i++) {
            WebSocket client = sharedClient.newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=" + s4), new WebSocket.Listener() {
                    private final StringBuilder buf = new StringBuilder();

                    @Override
                    public java.util.concurrent.CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                        buf.append(data);
                        if (last) {
                            try {
                                JsonNode frame = objectMapper.readTree(buf.toString());
                                if ("ball".equals(frame.path("type").asText()) && frame.path("seq").asInt() == targetSeq) {
                                    latch.countDown();
                                }
                            } catch (Exception ignored) {
                            }
                            buf.setLength(0);
                        }
                        return WebSocket.Listener.super.onText(webSocket, data, last);
                    }
                })
                .get(5, TimeUnit.SECONDS);
            swarm.add(client);
        }

        long t0 = System.currentTimeMillis();
        int s5 = triggerAdminBall(adminHeaders);
        assertEquals(targetSeq, s5);
        boolean allDelivered = latch.await(1000, TimeUnit.MILLISECONDS);
        long elapsed = System.currentTimeMillis() - t0;
        for (WebSocket c : swarm) {
            c.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
        assertTrue(allDelivered, "All 50 WS clients must receive ball within 1000ms; remaining=" + latch.getCount() + ", elapsed=" + elapsed + "ms");
    }

    private int triggerAdminBall(HttpHeaders adminHeaders) throws Exception {
        ResponseEntity<String> res = restTemplate.postForEntity(
            baseUrl("/api/matches/demo/simulate"),
            new HttpEntity<>(adminHeaders),
            String.class
        );
        assertEquals(HttpStatus.OK, res.getStatusCode());
        JsonNode body = objectMapper.readTree(res.getBody());
        assertEquals("ball", body.path("type").asText());
        return body.path("seq").asInt();
    }
}
