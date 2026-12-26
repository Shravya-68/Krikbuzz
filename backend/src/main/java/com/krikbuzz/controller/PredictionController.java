package com.krikbuzz.controller;

import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.model.PredictionEntity;
import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.repository.PredictionRepository;
import com.krikbuzz.repository.UserRepository;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PredictionController {

    public static final List<String> OVER_BUCKETS = List.of("0-5", "6-10", "11+");
    private static final Map<String, List<String>> MARKETS = new LinkedHashMap<>();

    static {
        MARKETS.put("Next over runs", OVER_BUCKETS);
        MARKETS.put("Match winner", List.of("Mumbai Comets", "Harbour Hawks"));
        MARKETS.put("Next wicket", List.of("Before 20 overs", "No wicket"));
        MARKETS.put("Final total", List.of("Under 190", "190 or more"));
    }

    private final PredictionRepository predictionRepository;
    private final MatchStateRepository matchStateRepository;
    private final UserRepository userRepository;

    public PredictionController(
        PredictionRepository predictionRepository,
        MatchStateRepository matchStateRepository,
        UserRepository userRepository
    ) {
        this.predictionRepository = predictionRepository;
        this.matchStateRepository = matchStateRepository;
        this.userRepository = userRepository;
    }

    public record PredictionRequest(String market, String option, String bucket, Integer over, Integer overNumber, Integer innings) {}

    @GetMapping("/predictions/markets")
    public Map<String, List<String>> markets() {
        return MARKETS;
    }

    @GetMapping("/predictions/my")
    public ResponseEntity<?> myPredictions(@AuthenticationPrincipal UserEntity user) {
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Sign in required."));
        }
        MatchStateEntity state = matchStateRepository.findByMatchId("demo").orElseGet(MatchStateEntity::new);
        List<PredictionEntity> list = predictionRepository.findByUserIdAndCycleNumber(user.getId(), state.getCycleNumber());
        Map<String, String> picks = new HashMap<>();
        int resolvedCount = 0;
        int wonCount = 0;
        for (PredictionEntity p : list) {
            picks.put(p.getMarket(), p.getPickedOption());
            if (p.isResolved()) {
                resolvedCount++;
                if (p.isWon()) wonCount++;
            }
        }
        return ResponseEntity.ok(Map.of(
            "cycleNumber", state.getCycleNumber(),
            "currentOver", (state.getBallsBowled() / 6) + 1,
            "overStarted", (state.getBallsBowled() % 6) > 0,
            "picks", picks,
            "resolvedCount", resolvedCount,
            "wonCount", wonCount,
            "points", user.getPoints()
        ));
    }

    @PostMapping({"/predictions", "/matches/{matchId}/predictions"})
    public ResponseEntity<?> submitPrediction(
        @PathVariable(required = false) String matchId,
        @AuthenticationPrincipal UserEntity user,
        @RequestBody PredictionRequest req
    ) {
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Sign in to lock in predictions."));
        }
        String resolvedMatchId = (matchId == null || matchId.isBlank()) ? "demo" : matchId;
        MatchStateEntity state = matchStateRepository.findByMatchId(resolvedMatchId).orElse(null);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }

        String market = (req.market() == null || req.market().isBlank()) ? "Next over runs" : req.market().trim();
        String option = (req.option() != null && !req.option().isBlank()) ? req.option().trim()
            : (req.bucket() != null ? req.bucket().trim() : "");

        List<String> validOptions = MARKETS.get(market);
        if (validOptions == null || !validOptions.contains(option)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid market or bucket option."));
        }

        int innings = req.innings() != null ? req.innings() : 1;
        int currentOver = (state.getBallsBowled() / 6) + 1;
        boolean currentOverStarted = (state.getBallsBowled() % 6) > 0;
        Integer requestedOver = req.over() != null ? req.over() : req.overNumber();
        int targetOver = requestedOver != null ? requestedOver : (currentOverStarted ? currentOver + 1 : currentOver);

        if ("Next over runs".equals(market)) {
            if (targetOver < currentOver || (targetOver == currentOver && currentOverStarted)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Predictions are locked once the over starts.", "locked", true));
            }
        }

        Optional<PredictionEntity> existing = predictionRepository
            .findByUserIdAndMatchIdAndCycleNumberAndInningsAndOverNumberAndMarket(
                user.getId(), resolvedMatchId, state.getCycleNumber(), innings, targetOver, market
            );
        if (existing.isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Duplicate prediction: only one prediction per fan per over is allowed.", "duplicate", true));
        }

        try {
            PredictionEntity entity = new PredictionEntity();
            entity.setUser(user);
            entity.setMatchId(resolvedMatchId);
            entity.setCycleNumber(state.getCycleNumber());
            entity.setInnings(innings);
            entity.setOverNumber(targetOver);
            entity.setMarket(market);
            entity.setPickedOption(option);
            predictionRepository.save(entity);

            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", entity.getId(),
                "matchId", entity.getMatchId(),
                "market", entity.getMarket(),
                "option", entity.getPickedOption(),
                "overNumber", entity.getOverNumber(),
                "innings", entity.getInnings(),
                "cycleNumber", entity.getCycleNumber()
            ));
        } catch (DataIntegrityViolationException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Duplicate prediction for this over.", "duplicate", true));
        }
    }

    @GetMapping({"/leaderboard", "/matches/{matchId}/leaderboard"})
    public List<Map<String, Object>> leaderboard(
        @PathVariable(required = false) String matchId,
        @AuthenticationPrincipal UserEntity currentUser
    ) {
        List<UserEntity> top = userRepository.findTop20ByOrderByPointsDescCorrectCallsDescIdAsc();
        List<Map<String, Object>> result = new ArrayList<>();
        int rank = 1;
        for (UserEntity u : top) {
            String initials = buildInitials(u.getDisplayName());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", rank++);
            row.put("username", u.getUsername());
            row.put("name", u.getDisplayName());
            row.put("points", u.getPoints());
            row.put("right", u.getCorrectCalls());
            row.put("initials", initials);
            row.put("self", currentUser != null && Objects.equals(currentUser.getId(), u.getId()));
            result.add(row);
        }
        return result;
    }

    private String buildInitials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
        }
        return name.length() >= 2 ? name.substring(0, 2).toUpperCase() : name.toUpperCase();
    }
}
