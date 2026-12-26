package com.krikbuzz.controller;

import com.krikbuzz.model.DeliveryEntity;
import com.krikbuzz.model.MatchStateEntity;
import com.krikbuzz.repository.MatchStateRepository;
import com.krikbuzz.service.MatchSimulatorService;
import com.krikbuzz.websocket.MatchWebSocketHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AdminController {

    private final MatchStateRepository matchStateRepository;
    private final MatchSimulatorService simulatorService;

    public AdminController(MatchStateRepository matchStateRepository, MatchSimulatorService simulatorService) {
        this.matchStateRepository = matchStateRepository;
        this.simulatorService = simulatorService;
    }

    @PostMapping({"/matches/{id}/simulate", "/admin/matches/{id}/simulate"})
    public ResponseEntity<?> simulateBall(@PathVariable String id) {
        if (matchStateRepository.findByMatchId(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        DeliveryEntity delivery = simulatorService.simulateNextBallForMatch(id);
        MatchStateEntity state = matchStateRepository.findByMatchId(id).orElseThrow();
        if (delivery == null) {
            return ResponseEntity.ok(simulatorService.buildLivePayload(state));
        }
        return ResponseEntity.ok(MatchWebSocketHandler.toBallFrame(delivery, state));
    }
}
