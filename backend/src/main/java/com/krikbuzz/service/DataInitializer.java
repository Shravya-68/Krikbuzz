package com.krikbuzz.service;

import com.krikbuzz.model.ChatMessageEntity;
import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.ChatMessageRepository;
import com.krikbuzz.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(
        UserRepository userRepository,
        ChatMessageRepository chatMessageRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUser("BoundaryTheory", "BoundaryTheory", "boundary@krikbuzz.live", "FAN", 940, 18);
        seedUser("MinaShah", "Mina Shah", "mina@krikbuzz.live", "FAN", 875, 16);
        seedUser("CoverDriveJay", "Jay Park", "jay@krikbuzz.live", "FAN", 820, 15);
        seedUser("demo_fan", "Demo Fan", "fan@krikbuzz.live", "FAN", 760, 14);
        seedUser("krikbuzz_admin", "Match Admin", "admin@krikbuzz.live", "ADMIN", 0, 0);

        if (chatMessageRepository.count() == 0) {
            seedChat("Mina Shah", "MS", "LIVE TALK", "That cover drive changed the whole mood in here.");
            seedChat("Jay Park", "JP", "FAN PICK", "Twenty-five from sixteen. This is getting good.");
            seedChat("Sam Okafor", "SO", "LIVE TALK", "Keep the strike moving and back the big over.");
        }
    }

    private void seedUser(String username, String displayName, String email, String role, int points, int correctCalls) {
        if (userRepository.existsByEmail(email)) return;
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("ADMIN".equals(role) ? "admin123" : "krikbuzz123"));
        user.setRole(role);
        user.setPoints(points);
        user.setCorrectCalls(correctCalls);
        userRepository.save(user);
    }

    private void seedChat(String name, String initials, String flair, String message) {
        ChatMessageEntity entity = new ChatMessageEntity();
        entity.setSenderName(name);
        entity.setSenderInitials(initials);
        entity.setFlair(flair);
        entity.setMessage(message);
        entity.setModerationStatus("APPROVED");
        chatMessageRepository.save(entity);
    }
}
