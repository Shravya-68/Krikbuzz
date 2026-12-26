package com.krikbuzz.controller;

import com.krikbuzz.model.UserEntity;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public record RegisterRequest(
        String username,
        String displayName,
        String name,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 6, max = 100) String password
    ) {}

    public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
    ) {}

    @PostMapping({"/signup", "/register"})
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        String resolvedDisplayName = (req.displayName() != null && !req.displayName().isBlank())
            ? req.displayName().trim()
            : (req.name() != null && !req.name().isBlank() ? req.name().trim() : email.substring(0, email.indexOf('@')));

        String rawUsername = (req.username() != null && !req.username().isBlank())
            ? req.username().trim().toLowerCase().replaceAll("[^a-z0-9_]", "_")
            : resolvedDisplayName.toLowerCase().replaceAll("[^a-z0-9_]", "_");
        if (rawUsername.length() < 3) {
            rawUsername = (rawUsername + "_fan").substring(0, Math.min(24, rawUsername.length() + 4));
        }
        if (rawUsername.length() > 24) {
            rawUsername = rawUsername.substring(0, 24);
        }

        if (userRepository.existsByEmail(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Email is already registered."));
        }

        String username = rawUsername;
        if (userRepository.existsByUsername(username)) {
            if (req.username() != null && !req.username().isBlank()) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Username is already taken."));
            }
            username = (rawUsername.substring(0, Math.min(18, rawUsername.length())) + "_" + (System.currentTimeMillis() % 10000));
        }

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setUsername(username);
        user.setDisplayName(resolvedDisplayName);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole("FAN");
        user.setPoints(100);
        user.setCorrectCalls(0);
        userRepository.save(user);

        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getUsername(), user.getRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("token", token, "user", toUserMap(user)));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        UserEntity user = userRepository.findByEmail(email).orElse(null);
        if (user == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid email or password."));
        }
        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getUsername(), user.getRole());
        return ResponseEntity.ok(Map.of("token", token, "user", toUserMap(user)));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal UserEntity user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated."));
        }
        return ResponseEntity.ok(toUserMap(user));
    }

    private Map<String, Object> toUserMap(UserEntity user) {
        return Map.of(
            "id", user.getId(),
            "username", user.getUsername(),
            "displayName", user.getDisplayName(),
            "email", user.getEmail(),
            "role", user.getRole(),
            "points", user.getPoints(),
            "correctCalls", user.getCorrectCalls()
        );
    }
}
