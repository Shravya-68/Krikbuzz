# Krikbuzz Live — Official India AI Open Requirement-by-Requirement Audit

**Audit Date:** 2026-12-26  
**Audit Mode:** Read-only strict inspection against the official India AI Open problem statement. No source files were modified.

---

## 1. Requirement-by-Requirement Audit Table

| Req | Requirement Summary | Exact Evidence / File Path | Status | Notes |
|---|---|---|---|---|
| **M1** | Auth signup/login, JWT, and server-enforced `fan`/`admin` roles | `backend/src/main/java/com/krikbuzz/controller/AuthController.java`, `model/UserEntity.java`, `security/JwtService.java`, `security/JwtAuthFilter.java`, `security/SecurityConfig.java` | **PARTIAL** | `/api/auth/register`, `/api/auth/login`, `/api/auth/me`, BCrypt hashing, and JWT work and are tested. **Missing:** `role` column on `UserEntity`, `role` claim in JWT, authorities in `JwtAuthFilter` (`Collections.emptyList()`), and any `ADMIN` role enforcement or admin simulation endpoint. |
| **M2** | `GET /api/matches`, `GET /api/matches/:id/balls?since=seq`, persistent deliveries, increasing `seq`, correct runs/wickets/overs/run rate | `backend/src/main/java/com/krikbuzz/controller/MatchController.java`, `model/MatchStateEntity.java`, `model/DeliveryEntity.java`, `service/MatchSimulatorService.java` | **FAIL** | Only `GET /api/match/live` exists. `GET /api/matches` and `GET /api/matches/:id/balls?since=seq` do **not** exist. Match ID is hardcoded `Long id = 1L` (no `"demo"` string ID). `DeliveryEntity` has no `seq` field. Runs, wickets, overs, and run rates are computed correctly in `buildLivePayload()`. |
| **M3** | Exact WS contract: `/ws?matchId=demo&since=seq`, frames `{"type":"ball","seq":...}`, reconnect replay of missed balls before live balls, <1s delivery | `backend/src/main/java/com/krikbuzz/websocket/WebSocketConfig.java`, `MatchWebSocketHandler.java`, `src/test/java/com/krikbuzz/KrikbuzzIntegrationTests.java` | **FAIL** | Endpoint is `/ws/match` (not `/ws`), ignores `matchId` and `since` query params, sends `{"type":"SCOREBOARD_UPDATE",...}` and `{"type":"COMMENTARY_EVENT",...}` (not `{"type":"ball","seq":...}`), and performs **no reconnect replay** in `afterConnectionEstablished()`. Delivery latency in test was <1s for 1 client. |
| **M4** | Prediction endpoint, exact buckets (`0-5`, `6-10`, `11+`), 1 prediction per fan per over, lock at over start, scoring `10` exact / `3` adjacent, leaderboard | `backend/src/main/java/com/krikbuzz/controller/PredictionController.java`, `model/PredictionEntity.java`, `service/MatchSimulatorService.java` | **FAIL** | Markets are `"Match winner"`, `"Next over runs"` (`"Under 9"`, `"10 or more"`), `"Next wicket"`, `"Final total"` — **not** `0-5`, `6-10`, `11+`. `PredictionEntity` is keyed by `(user_id, cycle_number, market)` instead of per over, has **no lock at over start**, and scores `40`/`60` pts instead of `10` exact / `3` adjacent. `GET /api/leaderboard` works. |
| **M5** | Realtime match chat, rate limit (5 msgs / 10s), AI moderation returning **HTTP 422** for abusive content | `backend/src/main/java/com/krikbuzz/controller/ChatController.java`, `model/ChatMessageEntity.java`, `service/AiService.java` | **PARTIAL** | Persistent chat (`GET/POST /api/chat/messages`) and WS `CHAT_MESSAGE` broadcast work. **Missing:** 5 msgs / 10s rate limiter. **Mismatch:** Moderation returns **HTTP 400** (`ResponseEntity.badRequest()`) instead of **HTTP 422**. |
| **M6** | AI commentary per ball (non-blocking, ball data only); Ask Match (only stored match data, refuses unsupported Qs); Gemini/Groq + fallback | `backend/src/main/java/com/krikbuzz/service/AiService.java`, `service/MatchSimulatorService.java`, `controller/AiController.java` | **PARTIAL** | Gemini & Groq clients + fallback exist. **Bugs:** `simulateNextBall()` calls `aiService.generateBallCommentary()` synchronously inside `@Scheduled` + `@Transactional` (up to 4s HTTP timeout **blocks** the live feed). `askTheMatch()` does not explicitly refuse unsupported questions (e.g., weather/career stats). Live Gemini/Groq keys are **NOT TESTED** locally (no API key configured). |
| **M7** | Mobile responsive UI, loading, empty, error states, keyboard accessibility & screen-reader basics | `expo/components/match-screens.tsx`, `expo/components/match-ui.tsx`, `expo/app/profile.tsx` | **PARTIAL** | Mobile-first responsive Expo UI, `KeyboardAvoidingView`, `min-h-[44px]` targets, `accessibilityRole`, `accessibilityLabel`, and `accessibilityState` are present. **Missing:** initial loading state (renders static fallback silently), empty-state cards for deliveries/chat, visible API error banners, and functional `Report` backend action. |
| **DB** | MySQL 8 schema & persistence across restarts | `backend/src/main/resources/application-prod.properties`, `schema-mysql.sql`, `model/*.java` | **NOT TESTED (MySQL)** | Schema & JPA entities are MySQL 8 compatible and tested under H2 `MODE=MySQL`, but **live MySQL 8** (`localhost:3306`) is not running locally. |
| **SIM** | Admin-only simulation endpoint; `"demo"` match ID; auto 3s forever loop | `MatchSimulatorService.java`, `SecurityConfig.java` | **PARTIAL** | `@Scheduled(fixedRateString = "3000")` + `startNextCycle()` loops forever automatically. **Missing:** Admin-only simulation endpoint and `"demo"` match ID. |
| **SCALE** | 50 simultaneous WS clients; 100,000 fans readiness | `MatchWebSocketHandler.java`, `MatchSimulatorService.java`, `expo/lib/krikbuzz-live.tsx` | **NOT TESTED / FAIL (100k)** | 50-client WS load test was **not run**. Architecture cannot handle 100,000 fans (single-JVM WS, synchronous broadcast loop, synchronous AI in scheduler, no Redis Pub/Sub). |
| **TESTS** | Existing tests & actual coverage | `backend/src/test/java/com/krikbuzz/KrikbuzzBackendApplicationTests.java`, `KrikbuzzIntegrationTests.java` | **PARTIAL** | 2 integration tests pass (under H2), covering auth, `/api/match/live`, predictions submit, chat moderation (400), `/api/ai/ask`, and 1-client WS broadcast. **No tests** for over/match settlement, rate limiting, WS replay, 50 clients, or frontend unit tests (`vitest` in root is unused by `expo/`). |

---

## 2. Exact API Contract Mismatches

1. **Match List**: Required `GET /api/matches` → Implemented: **Missing** (only `GET /api/match/live`).
2. **Ball History & Replay**: Required `GET /api/matches/:id/balls?since=seq` → Implemented: **Missing** (`DeliveryEntity` has no `seq` column and no controller endpoint).
3. **Demo Match ID**: Required match ID `"demo"` → Implemented: numeric `Long id = 1L` in `MatchStateEntity`.
4. **WebSocket URL**: Required `/ws?matchId=demo&since=seq` → Implemented: `/ws/match` in `WebSocketConfig.java` (no `matchId` or `since` handling).
5. **WebSocket Ball Frame**: Required `{"type":"ball","seq":...}` → Implemented: `{"type":"SCOREBOARD_UPDATE","payload":...}` and `{"type":"COMMENTARY_EVENT","payload":...}` in `MatchWebSocketHandler.java`.
6. **Prediction Buckets**: Required `0-5`, `6-10`, `11+` → Implemented: `"Under 9"`, `"10 or more"` under `"Next over runs"` (plus `"Match winner"`, `"Next wicket"`, `"Final total"`).
7. **Prediction Scoring**: Required `10` (exact) / `3` (adjacent) → Implemented: `40` (over) / `60` (match), `0` otherwise.
8. **Moderation HTTP Status**: Required **HTTP 422** → Implemented: **HTTP 400** in `ChatController.java`.
9. **Admin Simulation Endpoint**: Required admin-only simulation control endpoint → Implemented: **Missing**.

---

## 3. Critical Bugs & Missing Functionality

1. **Synchronous AI Call Blocks Live Feed (`MatchSimulatorService.java`)**: `simulateNextBall()` calls `aiService.generateBallCommentary()` synchronously inside `@Scheduled` + `@Transactional`. If Gemini/Groq takes 2–4 seconds or times out, it delays the 3-second ball cadence and holds a database connection open.
2. **No WebSocket Reconnect Replay (`MatchWebSocketHandler.java`)**: Clients reconnecting after a network drop miss all deliveries sent while disconnected.
3. **No Per-Over Prediction Lock or Uniqueness (`PredictionController.java`, `PredictionEntity.java`)**: Users can change `"Next over runs"` mid-over and are only blocked after the over finishes (`resolved == true`). Also, `overRunsAccumulator` in `MatchSimulatorService` is an in-memory `int` field that resets to `0` on server restart.
4. **No Rate Limiting on Chat (`ChatController.java`)**: Fans can spam unlimited messages per second.
5. **Ask the Match Hallucination Risk (`AiService.java`)**: Prompt does not strictly instruct the LLM to refuse out-of-scope questions, and `fallbackMatchAnswer()` returns a generic score summary instead of refusing unsupported queries.
6. **No RBAC (`FAN` / `ADMIN`) (`UserEntity.java`, `SecurityConfig.java`)**: Every authenticated user has empty authorities; no admin role or endpoint exists.
7. **100,000-Fan Bottlenecks**:
   - Single-JVM `CopyOnWriteArraySet<WebSocketSession>` cannot scale horizontally across instances (needs Redis Pub/Sub or a dedicated WS gateway).
   - Synchronous `synchronized (session) { session.sendMessage(...) }` loop blocks all other clients if one client's TCP buffer stalls.
   - `ChatMessageRepository` and `DeliveryRepository` lack composite indexes on `(cycle_number, id)` / `(moderation_status, id)`.

---

## 4. UI / UX Shortcomings (`expo/`)

1. **Silent Fallback on Initial Load**: `MatchesScreen` initializes with hardcoded `fallbackMatch` (`Mumbai Comets 168/5`) instead of showing a loading indicator while `GET /api/match/live` resolves, which can briefly flash stale demo numbers.
2. **No Empty States**: If `deliveries` or `chatMessages` is empty, the lists render blank space with no helpful empty-state message.
3. **Weak Error Visibility**: Offline/backend-unreachable state is only indicated by a small `SIMULATED DATA` pill; there is no retry button or error banner.
4. **Non-Functional `Report` Button**: Pressing `Report` in `FanZoneScreen` only triggers a local toast (`"Reported to AI moderation queue"`) with no backend API call.
5. **Prediction UI Mismatch**: `PicksScreen` displays 4 markets instead of the exact `0-5`, `6-10`, `11+` over-runs buckets and does not display lock status per over.

---

## 5. Top 10 Fixes in Priority Order

1. **Add `seq` to `DeliveryEntity` and `matchId` (`"demo"`) to `MatchStateEntity`**, and expose `GET /api/matches` + `GET /api/matches/:id/balls?since=seq`.
2. **Fix WebSocket contract**: Move endpoint to `/ws`, parse `matchId` and `since`, replay all missed balls (`seq > since`) on connect before live broadcasts, and emit `{"type":"ball","seq":...}` frames (and update `expo/lib/krikbuzz-live.tsx` to match).
3. **Decouple AI commentary from the 3s simulator transaction**: Save and broadcast the ball immediately with deterministic commentary, then asynchronously enrich/update with Gemini/Groq commentary (or pre-generate/non-blocking `CompletableFuture`) so the live feed is never blocked.
4. **Implement exact M4 predictions**: Switch over-runs market to `0-5`, `6-10`, `11+`, key `PredictionEntity` by `(user_id, match_id, over_number)`, lock submissions once the over starts (`ballsBowled % 6 > 0` or `overNumber <= currentOver`), and score `10` (exact) / `3` (adjacent).
5. **Add `role` (`FAN` / `ADMIN`) to `UserEntity`, `JwtService`, `JwtAuthFilter`, and `SecurityConfig`**, and add an `ADMIN`-only simulation control endpoint (e.g., `POST /api/admin/matches/:id/simulate`).
6. **Add chat rate limiting (5 messages / 10 seconds per user) and return HTTP `422`** for AI-moderated rejections in `ChatController`.
7. **Harden Ask the Match (`AiService.askTheMatch`)**: Enforce strict refusal when questions ask about data not present in the stored match state (both in LLM prompt and fallback).
8. **Add async/non-blocking WebSocket send** (`ConcurrentWebSocketSessionDecorator` or per-session send queue) and load-test 50+ concurrent clients.
9. **Update Frontend (`expo/components/match-screens.tsx`)**: Add loading/empty/error states with retry, wire `0-5`/`6-10`/`11+` over-runs UI, handle HTTP `422` cleanly, and remove/wire the `Report` button.
10. **Verify against live MySQL 8 and a real `GEMINI_API_KEY` / `GROQ_API_KEY`**, and expand `KrikbuzzIntegrationTests` to cover WS replay, `10`/`3` scoring, rate limiting, `422` moderation, and `ADMIN` RBAC.

---

## 6. Realistic Assessment: What Is Ready for the Hackathon

- **Ready / Working Today**:
  - Clean, responsive Lovable-styled Expo frontend (`Matches`, `Intel`, `Picks`, `Fan Zone`, `Profile`) that builds cleanly for Vercel (`expo export --platform web`).
  - Spring Boot 3.4 + Java 21 backend with BCrypt + JWT auth, persistent JPA entities, 3-second infinite match simulator, live WebSocket updates, leaderboard, and graceful AI fallback.
  - Docker + Railway/Render/Vercel deployment configs and documentation.
- **Not Yet Compliant for Strict Judging**:
  - Exact API & WebSocket contracts (`M2`, `M3`), exact prediction buckets/scoring/locking (`M4`), chat rate-limit & `422` status (`M5`), `FAN`/`ADMIN` RBAC (`M1`), non-blocking AI commentary & strict Ask-the-Match refusal (`M6`), and live MySQL 8 + live Gemini/Groq API verification.
  - If judges run automated contract tests against `/api/matches`, `/api/matches/:id/balls?since=seq`, `/ws?matchId=demo&since=seq`, `0-5`/`6-10`/`11+`, or HTTP `422`, **those tests will fail** until Fixes #1–#7 above are applied.
