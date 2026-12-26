package com.krikbuzz.controller;

import com.krikbuzz.model.DeliveryEntity;
import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.repository.DeliveryRepository;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.service.MatchSimulatorService;
import com.krikbuzz.websocket.MatchWebSocketHandler;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class MatchController {

    private final MatchStateRepository matchStateRepository;
    private final DeliveryRepository deliveryRepository;
    private final MatchSimulatorService simulatorService;

    public MatchController(
        MatchStateRepository matchStateRepository,
        DeliveryRepository deliveryRepository,
        MatchSimulatorService simulatorService
    ) {
        this.matchStateRepository = matchStateRepository;
        this.deliveryRepository = deliveryRepository;
        this.simulatorService = simulatorService;
    }

    @GetMapping("/match/live")
    public Map<String, Object> getLiveMatch() {
        MatchStateEntity state = matchStateRepository.findByMatchId("demo")
            .orElseGet(() -> matchStateRepository.save(new MatchStateEntity()));
        return simulatorService.buildLivePayload(state);
    }

    @GetMapping("/matches")
    public List<Map<String, Object>> listMatches() {
        MatchStateEntity state = matchStateRepository.findByMatchId("demo")
            .orElseGet(() -> matchStateRepository.save(new MatchStateEntity()));
        return List.of(simulatorService.buildLivePayload(state));
    }

    @GetMapping("/matches/{id}")
    public ResponseEntity<?> getMatch(@PathVariable String id) {
        MatchStateEntity state = matchStateRepository.findByMatchId(id).orElse(null);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(simulatorService.buildLivePayload(state));
    }

    @GetMapping("/matches/{id}/balls")
    public ResponseEntity<?> getMatchBalls(
        @PathVariable String id,
        @RequestParam(defaultValue = "0") int since
    ) {
        MatchStateEntity state = matchStateRepository.findByMatchId(id).orElse(null);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }
        List<DeliveryEntity> balls = deliveryRepository.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(id, since);
        List<Map<String, Object>> result = balls.stream()
            .map(d -> MatchWebSocketHandler.toBallFrame(d, state))
            .toList();
        return ResponseEntity.ok(Map.of("balls", result));
    }
}
