# Krikbuzz Live — System Architecture

## 1. High-Level Architecture

```mermaid
flowchart LR
    U["User Browser / Mobile\n(Expo Web on Vercel)"] -->|HTTPS REST + JWT| API["Spring Boot 3.4.3\n(Railway / Render)"]
    U <-->|WSS /ws/match| WS["MatchWebSocketHandler"]
    SIM["MatchSimulatorService\n(@Scheduled 3000ms loop)"] -->|Updates State & Predictions| DB[("MySQL 8")]
    SIM -->|Requests Commentary| AI["AiService\n(Gemini / Groq + Fallback)"]
    SIM -->|Broadcasts Events| WS
    API -->|JPA / Hibernate| DB
    API -->|Ask the Match & Moderation| AI
```

## 2. Backend Components (`backend/`)
- **Entry Point**: [`KrikbuzzBackendApplication.java`](backend/src/main/java/com/krikbuzz/KrikbuzzBackendApplication.java) (`@EnableScheduling`)
- **Simulator**: [`MatchSimulatorService.java`](backend/src/main/java/com/krikbuzz/service/MatchSimulatorService.java)
  - Runs automatically on startup via `@Scheduled(fixedRateString = "${app.simulator.interval-ms:3000}", initialDelay = 3000)`.
  - Advances one ball every 3 seconds, computes win probability, rotates strike/bowlers, settles over & match predictions, and restarts a fresh death-overs chase cycle when a match concludes.
- **WebSockets**: [`WebSocketConfig.java`](backend/src/main/java/com/krikbuzz/websocket/WebSocketConfig.java) and [`MatchWebSocketHandler.java`](backend/src/main/java/com/krikbuzz/websocket/MatchWebSocketHandler.java)
  - Primary contract endpoint: `/ws?matchId=demo&since=0` — replays all missed deliveries (`seq > since`) in increasing `seq` order, drains any buffered live frames without duplicates, and emits `{"type":"ball","seq":...}` frames.
  - Legacy Expo endpoint: `/ws/match` — emits `SCOREBOARD_UPDATE`, `COMMENTARY_EVENT`, `CHAT_MESSAGE`, `LEADERBOARD_UPDATE`.
- **AI Engine**: [`AiService.java`](backend/src/main/java/com/krikbuzz/service/AiService.java)
  - Supports **Google Gemini** (`gemini-2.0-flash`) and **Groq** (`llama-3.1-8b-instant`) via server-side `HttpClient`.
  - **Non-blocking Ball Commentary**: Immediate deterministic commentary is saved & broadcast over WebSocket without blocking the 3s simulator; optional Gemini/Groq commentary runs asynchronously (`CompletableFuture.supplyAsync`) using ONLY ball data.
  - **Ask the Match**: Strictly grounded in stored live match state and refuses unsupported external questions without inventing statistics.
  - **Fail-Closed Moderation**: Rejects abusive content or moderation failures with **HTTP 422**; never silently approves unverified messages.
- **Security**: [`SecurityConfig.java`](backend/src/main/java/com/krikbuzz/security/SecurityConfig.java), [`JwtService.java`](backend/src/main/java/com/krikbuzz/security/JwtService.java), [`JwtAuthFilter.java`](backend/src/main/java/com/krikbuzz/security/JwtAuthFilter.java)
  - Stateless JWT Bearer auth (`HMAC-SHA`), `BCryptPasswordEncoder` for passwords, and environment-configured CORS (`CORS_ALLOWED_ORIGINS`).

## 3. Database Schema (MySQL 8)
Defined in JPA entities (`backend/src/main/java/com/krikbuzz/model/`) and mirrored in [`schema-mysql.sql`](backend/src/main/resources/schema-mysql.sql):

| Table | Purpose | Key Columns |
|---|---|---|
| `users` | Registered fans & leaderboard score | `id`, `username` (unique), `display_name`, `email` (unique), `password_hash`, `points`, `correct_calls` |
| `match_states` | Current live match snapshot (row `id = 1`) | `runs`, `wickets`, `balls_bowled`, `target`, `striker_*`, `non_striker_*`, `bowler_name`, `win_probability`, `status`, `cycle_number` |
| `deliveries` | Ball-by-ball history & AI commentary | `id`, `cycle_number`, `ball_label`, `runs`, `wicket`, `boundary`, `mark`, `kind`, `commentary`, `ai_generated` |
| `predictions` | User picks per cycle & market | `id`, `user_id` (FK -> `users.id`), `cycle_number`, `market`, `picked_option`, `resolved`, `won`, `points_awarded` |
| `chat_messages` | Persistent Fan Zone messages | `id`, `user_id`, `sender_name`, `sender_initials`, `flair`, `message`, `moderation_status`, `created_at` |

## 4. Frontend Architecture (`expo/`)
- **Router**: Expo Router (`expo/app/_layout.tsx` -> `(tabs)/matches`, `intel`, `picks`, `fan-zone`, and `/profile`).
- **Live State Provider**: [`expo/lib/krikbuzz-live.tsx`](expo/lib/krikbuzz-live.tsx) manages REST hydration, JWT persistence via `AsyncStorage`, and WebSocket `/ws/match` with automatic 3-second reconnect.
- **UI**: [`expo/components/match-screens.tsx`](expo/components/match-screens.tsx) preserves the Lovable dark stadium design system (`#07111c` background, `#101d2a` cards, `#caf560` lime primary).

## 5. AI Usage Log
- **Ball-by-Ball Commentary**: Generated per delivery in `AiService.generateBallCommentary()` using live score, bowler, batter, and outcome context.
- **Ask the Match**: Answered in `AiService.askTheMatch()` via `POST /api/ai/ask` with live scoreboard telemetry injected into the prompt.
- **Fan Zone Moderation**: Enforced in `AiService.moderateChatMessage()` before persisting or broadcasting any chat message.
