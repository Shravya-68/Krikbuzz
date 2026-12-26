package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import com.krikbuzz.service.AiService;
import com.krikbuzz.service.MatchSimulatorService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("h2")
class KrikbuzzBackendApplicationTests {

    @Autowired
    private MatchSimulatorService simulatorService;

    @Autowired
    private AiService aiService;

    @Test
    void contextLoadsAndSimulatorAdvances() {
        simulatorService.simulateNextBall();
        AiService.ModerationResult blocked = aiService.moderateChatMessage("you are an idiot");
        assertFalse(blocked.allowed());
        AiService.ModerationResult allowed = aiService.moderateChatMessage("What a clean cover drive!");
        assertTrue(allowed.allowed());
    }
}
