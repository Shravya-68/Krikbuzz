package com.krikbuzz.service;

import com.krikbuzz.model.DeliveryEntity;
import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.model.PredictionEntity;
import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.DeliveryRepository;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.repository.PredictionRepository;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.websocket.MatchWebSocketHandler;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchSimulatorService {

    private static final String[] BOWLERS = {"V. Kulkarni", "M. Deshmukh", "T. Verma", "K. Iyer"};
    private static final String[] NEXT_BATTERS = {"S. Yadav", "D. Patel", "H. Gill", "P. Rao", "N. Verma"};

    private final MatchStateRepository matchStateRepository;
    private final DeliveryRepository deliveryRepository;
    private final PredictionRepository predictionRepository;
    private final UserRepository userRepository;
    private final AiService aiService;
    private final MatchWebSocketHandler webSocketHandler;
    private final Random random = new Random();

    @Value("${app.simulator.enabled:true}")
    private boolean simulatorEnabled = true;

    public MatchSimulatorService(
        MatchStateRepository matchStateRepository,
        DeliveryRepository deliveryRepository,
        PredictionRepository predictionRepository,
        UserRepository userRepository,
        AiService aiService,
        MatchWebSocketHandler webSocketHandler
    ) {
        this.matchStateRepository = matchStateRepository;
        this.deliveryRepository = deliveryRepository;
        this.predictionRepository = predictionRepository;
        this.userRepository = userRepository;
        this.aiService = aiService;
        this.webSocketHandler = webSocketHandler;
    }

    @PostConstruct
    @Transactional
    public synchronized void ensureInitialState() {
        if (matchStateRepository.findByMatchId("demo").isEmpty()) {
            MatchStateEntity initial = matchStateRepository.findById(1L).orElseGet(MatchStateEntity::new);
            initial.setMatchId("demo");
            matchStateRepository.save(initial);
            if (deliveryRepository.findTop30ByMatchIdOrderBySeqDesc("demo").isEmpty()) {
                seedOpeningDeliveries(initial);
                matchStateRepository.save(initial);
            }
        }
    }

    @Scheduled(fixedRateString = "${app.simulator.interval-ms:3000}", initialDelay = 3000)
    @Transactional
    public synchronized void simulateNextBall() {
        if (!simulatorEnabled) {
            return;
        }
        simulateNextBallForMatch("demo");
    }

    @Transactional
    public synchronized DeliveryEntity simulateNextBallForMatch(String matchId) {
        MatchStateEntity state = matchStateRepository.findByMatchId(matchId)
            .orElseGet(() -> {
                MatchStateEntity created = new MatchStateEntity();
                created.setMatchId(matchId);
                return matchStateRepository.save(created);
            });

        // If the previous cycle ended, start a fresh chase loop so the simulator runs forever
        if (!"LIVE".equals(state.getStatus())) {
            startNextCycle(state);
            matchStateRepository.save(state);
            DeliveryEntity latest = deliveryRepository.findTop30ByMatchIdOrderBySeqDesc(matchId)
                .stream().findFirst().orElse(null);
            broadcastSnapshot(state, latest);
            return latest;
        }

        int nextBallNumber = state.getBallsBowled() + 1;
        String ballLabel = ((nextBallNumber - 1) / 6) + "." + (((nextBallNumber - 1) % 6) + 1);

        int roll = random.nextInt(100);
        boolean isWicket = roll < 7;
        int runsScored = 0;
        if (!isWicket) {
            if (roll < 28) runsScored = 0;
            else if (roll < 64) runsScored = 1;
            else if (roll < 78) runsScored = 2;
            else if (roll < 92) runsScored = 4;
            else runsScored = 6;
        }

        String actingStriker = state.getStrikerName();
        String actingBowler = state.getBowlerName();

        state.setBallsBowled(nextBallNumber);
        state.setRuns(state.getRuns() + runsScored);
        state.setPartnershipBalls(state.getPartnershipBalls() + 1);
        int updatedOverRuns = state.getCurrentOverRuns() + runsScored;
        state.setCurrentOverRuns(updatedOverRuns);

        if (isWicket) {
            state.setWickets(state.getWickets() + 1);
            state.setPartnershipRuns(0);
            state.setPartnershipBalls(0);
            String incoming = NEXT_BATTERS[Math.min(state.getWickets(), NEXT_BATTERS.length - 1)];
            state.setStrikerName(incoming);
            state.setStrikerRuns(0);
            state.setStrikerBalls(0);
        } else {
            state.setPartnershipRuns(state.getPartnershipRuns() + runsScored);
            state.setStrikerRuns(state.getStrikerRuns() + runsScored);
            state.setStrikerBalls(state.getStrikerBalls() + 1);
            if (runsScored % 2 == 1) {
                swapStrike(state);
            }
        }

        // End of over: swap strike, settle per-over predictions, and rotate bowler
        if (nextBallNumber % 6 == 0) {
            int completedOver = nextBallNumber / 6;
            resolveOverPredictions(state, completedOver, updatedOverRuns);
            state.setCurrentOverRuns(0);
            swapStrike(state);
            int overIndex = completedOver % BOWLERS.length;
            state.setBowlerName(BOWLERS[overIndex]);
        }

        state.setWinProbability(computeWinProbability(state));

        if (state.getRuns() >= state.getTarget()) {
            state.setStatus("COMPLETED");
            state.setWinProbability(100);
            resolveMatchPredictions(state);
        } else if (state.getWickets() >= 10 || state.getBallsBowled() >= 120) {
            state.setStatus("COMPLETED");
            state.setWinProbability(state.getRuns() == state.getTarget() - 1 ? 50 : 0);
            resolveMatchPredictions(state);
        }

        state.setUpdatedAt(Instant.now());

        String mark = isWicket ? "W" : String.valueOf(runsScored);
        String kind = isWicket ? "wicket" : (runsScored >= 4 ? "boundary" : "run");
        String immediateCommentary = aiService.immediateBallCommentary(runsScored, isWicket, actingStriker, actingBowler);

        int seq = state.getNextSeq();
        state.setNextSeq(seq + 1);
        matchStateRepository.save(state);

        DeliveryEntity delivery = new DeliveryEntity();
        delivery.setMatchId(state.getMatchId());
        delivery.setSeq(seq);
        delivery.setCycleNumber(state.getCycleNumber());
        delivery.setBallLabel(ballLabel);
        delivery.setRuns(runsScored);
        delivery.setWicket(isWicket);
        delivery.setBoundary(runsScored >= 4);
        delivery.setMark(mark);
        delivery.setKind(kind);
        delivery.setCommentary(immediateCommentary);
        delivery.setAiGenerated(aiService.isLiveAiConfigured());
        deliveryRepository.save(delivery);

        broadcastSnapshot(state, delivery);

        if (aiService.isLiveAiConfigured()) {
            Long deliveryId = delivery.getId();
            aiService.generateBallCommentaryAsync(ballLabel, runsScored, isWicket, actingStriker, actingBowler)
                .thenAccept(aiText -> {
                    if (aiText != null && !aiText.isBlank()) {
                        deliveryRepository.findById(deliveryId).ifPresent(saved -> {
                            saved.setCommentary(aiText);
                            saved.setAiGenerated(true);
                            deliveryRepository.save(saved);
                        });
                    }
                });
        }
        return delivery;
    }

    public Map<String, Object> buildLivePayload(MatchStateEntity state) {
        int ballsRemaining = Math.max(0, 120 - state.getBallsBowled());
        int runsNeeded = Math.max(0, state.getTarget() - state.getRuns());
        double currentRr = state.getBallsBowled() == 0 ? 0.0 : (state.getRuns() * 6.0) / state.getBallsBowled();
        double requiredRr = ballsRemaining == 0 ? 0.0 : (runsNeeded * 6.0) / ballsRemaining;

        List<DeliveryEntity> recent = deliveryRepository.findTop30ByMatchIdOrderBySeqDesc(state.getMatchId());
        String resultText = computeResultText(state);

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", state.getMatchId());
        payload.put("matchId", state.getMatchId());
        payload.put("lastSeq", Math.max(0, state.getNextSeq() - 1));
        payload.put("matchTitle", state.getMatchTitle());
        payload.put("venue", state.getVenue());
        payload.put("battingTeam", state.getBattingTeam());
        payload.put("battingShort", state.getBattingShort());
        payload.put("bowlingTeam", state.getBowlingTeam());
        payload.put("bowlingShort", state.getBowlingShort());
        payload.put("runs", state.getRuns());
        payload.put("wickets", state.getWickets());
        payload.put("overs", AiService.formatOvers(state.getBallsBowled()));
        payload.put("ballsBowled", state.getBallsBowled());
        payload.put("target", state.getTarget());
        payload.put("runsNeeded", runsNeeded);
        payload.put("ballsRemaining", ballsRemaining);
        payload.put("currentRunRate", Math.round(currentRr * 100.0) / 100.0);
        payload.put("requiredRunRate", Math.round(requiredRr * 100.0) / 100.0);
        payload.put("partnershipRuns", state.getPartnershipRuns());
        payload.put("partnershipBalls", state.getPartnershipBalls());
        payload.put("strikerName", state.getStrikerName());
        payload.put("strikerRuns", state.getStrikerRuns());
        payload.put("strikerBalls", state.getStrikerBalls());
        payload.put("nonStrikerName", state.getNonStrikerName());
        payload.put("nonStrikerRuns", state.getNonStrikerRuns());
        payload.put("nonStrikerBalls", state.getNonStrikerBalls());
        payload.put("bowlerName", state.getBowlerName());
        payload.put("winProbability", state.getWinProbability());
        payload.put("status", state.getStatus());
        payload.put("resultText", resultText);
        payload.put("cycleNumber", state.getCycleNumber());
        payload.put("aiProvider", aiService.activeProviderName());
        payload.put("deliveries", recent.stream().map(this::toDeliveryMap).toList());
        return payload;
    }

    public static String computeResultText(MatchStateEntity state) {
        if ("LIVE".equals(state.getStatus())
            && state.getRuns() < state.getTarget()
            && state.getWickets() < 10
            && state.getBallsBowled() < 120) {
            return "";
        }
        if (state.getRuns() >= state.getTarget()) {
            int wicketsRemaining = Math.max(1, 10 - state.getWickets());
            return String.format(
                "%s won by %d %s",
                state.getBattingTeam(),
                wicketsRemaining,
                wicketsRemaining == 1 ? "wicket" : "wickets"
            );
        }
        int firstInningsScore = state.getTarget() - 1;
        if (state.getRuns() == firstInningsScore) {
            return "Match tied";
        }
        int runMargin = Math.max(1, firstInningsScore - state.getRuns());
        return String.format(
            "%s won by %d %s",
            state.getBowlingTeam(),
            runMargin,
            runMargin == 1 ? "run" : "runs"
        );
    }

    private void broadcastSnapshot(MatchStateEntity state, DeliveryEntity latestDelivery) {
        Map<String, Object> snapshot = buildLivePayload(state);
        webSocketHandler.broadcast("SCOREBOARD_UPDATE", snapshot);
        if (latestDelivery != null) {
            webSocketHandler.broadcast("COMMENTARY_EVENT", toDeliveryMap(latestDelivery));
            webSocketHandler.broadcastBall(
                state.getMatchId(),
                latestDelivery.getSeq(),
                MatchWebSocketHandler.toBallFrame(latestDelivery, state)
            );
        }
    }

    private Map<String, Object> toDeliveryMap(DeliveryEntity d) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", String.valueOf(d.getId()));
        map.put("seq", d.getSeq());
        map.put("matchId", d.getMatchId());
        map.put("ball", d.getBallLabel());
        map.put("mark", d.getMark());
        map.put("kind", d.getKind());
        map.put("text", d.getCommentary());
        map.put("aiGenerated", d.isAiGenerated());
        return map;
    }

    private void startNextCycle(MatchStateEntity state) {
        int nextCycle = state.getCycleNumber() + 1;
        state.setCycleNumber(nextCycle);
        state.setRuns(148 + random.nextInt(14));
        state.setWickets(3 + random.nextInt(2));
        state.setBallsBowled(96); // 16.0 overs — thrilling 4-over death-overs chase
        state.setTarget(193);
        state.setPartnershipRuns(32);
        state.setPartnershipBalls(18);
        state.setStrikerName("A. Nair");
        state.setStrikerRuns(31);
        state.setStrikerBalls(20);
        state.setNonStrikerName("R. Mehra");
        state.setNonStrikerRuns(24);
        state.setNonStrikerBalls(16);
        state.setBowlerName(BOWLERS[0]);
        state.setWinProbability(computeWinProbability(state));
        state.setStatus("LIVE");
        state.setCurrentOverRuns(0);
        state.setUpdatedAt(Instant.now());
        seedOpeningDeliveries(state);
    }

    private void seedOpeningDeliveries(MatchStateEntity state) {
        int seq = state.getNextSeq();
        state.setNextSeq(seq + 1);
        DeliveryEntity d = new DeliveryEntity();
        d.setMatchId(state.getMatchId());
        d.setSeq(seq);
        d.setCycleNumber(state.getCycleNumber());
        d.setBallLabel("16.0");
        d.setRuns(4);
        d.setWicket(false);
        d.setBoundary(true);
        d.setMark("4");
        d.setKind("boundary");
        d.setCommentary("Crack through extra cover! The death-overs chase is officially underway.");
        d.setAiGenerated(true);
        deliveryRepository.save(d);
    }

    private void swapStrike(MatchStateEntity state) {
        String name = state.getStrikerName();
        int r = state.getStrikerRuns();
        int b = state.getStrikerBalls();
        state.setStrikerName(state.getNonStrikerName());
        state.setStrikerRuns(state.getNonStrikerRuns());
        state.setStrikerBalls(state.getNonStrikerBalls());
        state.setNonStrikerName(name);
        state.setNonStrikerRuns(r);
        state.setNonStrikerBalls(b);
    }

    private int computeWinProbability(MatchStateEntity state) {
        int runsNeeded = Math.max(0, state.getTarget() - state.getRuns());
        int ballsLeft = Math.max(1, 120 - state.getBallsBowled());
        double rrr = (runsNeeded * 6.0) / ballsLeft;
        int wicketsInHand = Math.max(0, 10 - state.getWickets());
        int raw = (int) Math.round(72 - (rrr - 8.5) * 7.5 + (wicketsInHand - 5) * 4.0);
        return Math.max(8, Math.min(94, raw));
    }

    @Transactional
    public void resolveOverPredictions(MatchStateEntity state, int overNumber, int overRuns) {
        String actualBucket = bucketForRuns(overRuns);
        List<PredictionEntity> open = predictionRepository
            .findByMatchIdAndCycleNumberAndInningsAndOverNumberAndResolvedFalse(
                state.getMatchId(), state.getCycleNumber(), 1, overNumber
            );
        boolean changed = false;
        for (PredictionEntity p : open) {
            if ("Next over runs".equals(p.getMarket())) {
                int points = scoreBucket(p.getPickedOption(), actualBucket);
                awardPrediction(p, points == 10, points);
                changed = true;
            }
        }
        if (changed) {
            broadcastLeaderboard();
        }
    }

    public static String bucketForRuns(int runs) {
        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";
        return "11+";
    }

    public static int scoreBucket(String picked, String actual) {
        int pIdx = bucketIndex(picked);
        int aIdx = bucketIndex(actual);
        if (pIdx < 0 || aIdx < 0) return 0;
        int diff = Math.abs(pIdx - aIdx);
        if (diff == 0) return 10;
        if (diff == 1) return 3;
        return 0;
    }

    private static int bucketIndex(String bucket) {
        return switch (bucket) {
            case "0-5" -> 0;
            case "6-10" -> 1;
            case "11+" -> 2;
            default -> -1;
        };
    }

    private void resolveMatchPredictions(MatchStateEntity state) {
        String winner = state.getRuns() >= state.getTarget() ? "Mumbai Comets" : "Harbour Hawks";
        String totalBand = state.getRuns() >= 190 ? "190 or more" : "Under 190";
        String wicketCall = state.getWickets() > 4 ? "Before 20 overs" : "No wicket";

        List<PredictionEntity> open = predictionRepository.findByCycleNumberAndResolvedFalse(state.getCycleNumber());
        boolean changed = false;
        for (PredictionEntity p : open) {
            boolean won = switch (p.getMarket()) {
                case "Match winner" -> winner.equals(p.getPickedOption());
                case "Final total" -> totalBand.equals(p.getPickedOption());
                case "Next wicket" -> wicketCall.equals(p.getPickedOption());
                default -> false;
            };
            awardPrediction(p, won, won ? 60 : 0);
            changed = true;
        }
        if (changed) {
            broadcastLeaderboard();
        }
    }

    private void awardPrediction(PredictionEntity p, boolean won, int points) {
        p.setResolved(true);
        p.setWon(won);
        p.setPointsAwarded(points);
        predictionRepository.save(p);
        if (points > 0) {
            UserEntity user = userRepository.findById(p.getUser().getId()).orElse(null);
            if (user != null) {
                user.setPoints(user.getPoints() + points);
                if (won) {
                    user.setCorrectCalls(user.getCorrectCalls() + 1);
                }
                userRepository.save(user);
            }
        }
    }

    private void broadcastLeaderboard() {
        List<Map<String, Object>> board = userRepository.findTop20ByOrderByPointsDescCorrectCallsDescIdAsc()
            .stream()
            .map(u -> {
                Map<String, Object> row = new HashMap<>();
                row.put("username", u.getUsername());
                row.put("displayName", u.getDisplayName());
                row.put("points", u.getPoints());
                row.put("correctCalls", u.getCorrectCalls());
                return row;
            })
            .toList();
        webSocketHandler.broadcast("LEADERBOARD_UPDATE", board);
    }
}
