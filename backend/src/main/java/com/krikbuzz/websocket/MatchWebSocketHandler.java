package com.krikbuzz.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.model.DeliveryEntity;
import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.repository.DeliveryRepository;
import com.krikbuzz.repository.MatchStateRepository;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class MatchWebSocketHandler extends TextWebSocketHandler {

    private record PendingFrame(int seq, String json) {}

    private static class ClientSession {
        final WebSocketSession session;
        final String matchId;
        final boolean legacyPath;
        volatile boolean replaying = true;
        volatile int lastSentSeq = 0;
        final Queue<PendingFrame> buffer = new ConcurrentLinkedQueue<>();

        ClientSession(WebSocketSession session, String matchId, boolean legacyPath, int initialSince) {
            this.session = session;
            this.matchId = matchId;
            this.legacyPath = legacyPath;
            this.lastSentSeq = initialSince;
        }
    }

    private final Map<String, ClientSession> clients = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final DeliveryRepository deliveryRepository;
    private final MatchStateRepository matchStateRepository;

    public MatchWebSocketHandler(
        ObjectMapper objectMapper,
        DeliveryRepository deliveryRepository,
        MatchStateRepository matchStateRepository
    ) {
        this.objectMapper = objectMapper;
        this.deliveryRepository = deliveryRepository;
        this.matchStateRepository = matchStateRepository;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        URI uri = session.getUri();
        String path = uri != null && uri.getPath() != null ? uri.getPath() : "/ws";
        boolean legacyPath = path.endsWith("/ws/match");
        String matchId = parseQueryParam(uri, "matchId", "demo");
        int since = parseIntParam(uri, "since", 0);

        ClientSession client = new ClientSession(session, matchId, legacyPath, since);
        clients.put(session.getId(), client);

        if (legacyPath) {
            client.replaying = false;
            broadcastOnlineCount(matchId);
            return;
        }

        try {
            List<DeliveryEntity> missed = deliveryRepository.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(matchId, since);
            MatchStateEntity state = matchStateRepository.findByMatchId(matchId).orElse(null);
            for (DeliveryEntity d : missed) {
                if (!session.isOpen()) break;
                String json = objectMapper.writeValueAsString(toBallFrame(d, state));
                sendRaw(session, json);
                client.lastSentSeq = Math.max(client.lastSentSeq, d.getSeq());
            }

            // Drain any live frames that arrived while replaying from DB, preserving strict seq order
            synchronized (client) {
                PendingFrame frame;
                while ((frame = client.buffer.poll()) != null) {
                    if (frame.seq() > client.lastSentSeq && session.isOpen()) {
                        sendRaw(session, frame.json());
                        client.lastSentSeq = frame.seq();
                    }
                }
                client.replaying = false;
            }
            broadcastOnlineCount(matchId);
        } catch (IOException ignored) {
            clients.remove(session.getId());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        ClientSession removed = clients.remove(session.getId());
        if (removed != null) {
            broadcastOnlineCount(removed.matchId);
        }
    }

    public int getOnlineCount(String matchId) {
        int count = 0;
        for (ClientSession c : clients.values()) {
            if (c.matchId.equals(matchId) && c.session.isOpen()) {
                count++;
            }
        }
        return count;
    }

    public void broadcastOnlineCount(String matchId) {
        broadcast("FAN_COUNT", Map.of("matchId", matchId, "count", getOnlineCount(matchId)));
    }

    public void broadcastBall(String matchId, int seq, Map<String, Object> ballFrame) {
        if (clients.isEmpty()) return;
        try {
            String json = objectMapper.writeValueAsString(ballFrame);
            for (ClientSession client : clients.values()) {
                if (client.legacyPath || !client.matchId.equals(matchId)) continue;
                if (!client.session.isOpen()) {
                    clients.remove(client.session.getId());
                    continue;
                }
                synchronized (client) {
                    if (client.replaying) {
                        client.buffer.add(new PendingFrame(seq, json));
                    } else if (seq > client.lastSentSeq) {
                        sendRaw(client.session, json);
                        client.lastSentSeq = seq;
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    public void broadcast(String type, Object payload) {
        if (clients.isEmpty()) return;
        boolean forwardToAll = "CHAT_MESSAGE".equals(type)
            || "CHAT_REACTION".equals(type)
            || "FAN_COUNT".equals(type)
            || "LEADERBOARD_UPDATE".equals(type);
        try {
            String json = objectMapper.writeValueAsString(Map.of("type", type, "payload", payload));
            for (ClientSession client : clients.values()) {
                if (!forwardToAll && !client.legacyPath) continue;
                if (client.replaying) continue;
                if (client.session.isOpen()) {
                    sendRaw(client.session, json);
                } else {
                    clients.remove(client.session.getId());
                }
            }
        } catch (IOException ignored) {
        }
    }

    public static Map<String, Object> toBallFrame(DeliveryEntity d, MatchStateEntity state) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", "ball");
        map.put("matchId", d.getMatchId());
        map.put("seq", d.getSeq());
        map.put("id", String.valueOf(d.getId()));
        map.put("ball", d.getBallLabel());
        map.put("runs", d.getRuns());
        map.put("wicket", d.isWicket());
        map.put("boundary", d.isBoundary());
        map.put("mark", d.getMark());
        map.put("kind", d.getKind());
        map.put("commentary", d.getCommentary());
        map.put("text", d.getCommentary());
        map.put("aiGenerated", d.isAiGenerated());
        if (state != null) {
            int ballsRemaining = Math.max(0, 120 - state.getBallsBowled());
            int runsNeeded = Math.max(0, state.getTarget() - state.getRuns());
            double currentRr = state.getBallsBowled() == 0 ? 0.0 : (state.getRuns() * 6.0) / state.getBallsBowled();
            double requiredRr = ballsRemaining == 0 ? 0.0 : (runsNeeded * 6.0) / ballsRemaining;
            map.put("totalRuns", state.getRuns());
            map.put("totalWickets", state.getWickets());
            map.put("ballsBowled", state.getBallsBowled());
            map.put("overs", (state.getBallsBowled() / 6) + "." + (state.getBallsBowled() % 6));
            map.put("runsNeeded", runsNeeded);
            map.put("ballsRemaining", ballsRemaining);
            map.put("currentRunRate", Math.round(currentRr * 100.0) / 100.0);
            map.put("requiredRunRate", Math.round(requiredRr * 100.0) / 100.0);
            map.put("winProbability", state.getWinProbability());
            map.put("status", state.getStatus());
            map.put("resultText", com.krikbuzz.service.MatchSimulatorService.computeResultText(state));
            map.put("strikerName", state.getStrikerName());
            map.put("strikerRuns", state.getStrikerRuns());
            map.put("strikerBalls", state.getStrikerBalls());
            map.put("nonStrikerName", state.getNonStrikerName());
            map.put("nonStrikerRuns", state.getNonStrikerRuns());
            map.put("nonStrikerBalls", state.getNonStrikerBalls());
            map.put("bowlerName", state.getBowlerName());
            map.put("partnershipRuns", state.getPartnershipRuns());
            map.put("partnershipBalls", state.getPartnershipBalls());
        }
        return map;
    }

    private void sendRaw(WebSocketSession session, String json) throws IOException {
        synchronized (session) {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(json));
            }
        }
    }

    private String parseQueryParam(URI uri, String key, String defaultValue) {
        if (uri == null || uri.getQuery() == null) return defaultValue;
        for (String pair : uri.getQuery().split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0 && pair.substring(0, idx).equals(key)) {
                String val = pair.substring(idx + 1).trim();
                return val.isEmpty() ? defaultValue : val;
            }
        }
        return defaultValue;
    }

    private int parseIntParam(URI uri, String key, int defaultValue) {
        try {
            return Math.max(0, Integer.parseInt(parseQueryParam(uri, key, String.valueOf(defaultValue))));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
