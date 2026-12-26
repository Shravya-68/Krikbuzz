# Krikbuzz Live — Architecture, Walkthrough & Deployment Guide

## 1. Existing Codebase Analysis

- **Frontend (`expo/`)**: Expo (~58.1.3) + React 19.3 + React Native 0.88 + Expo Router + NativeWind v4 (Tailwind CSS v3). Preserves the exact Lovable dark stadium theme (`#07111c` background, `#101d2a` cards, `#caf560` lime accent).
- **Lovable Web Backend (`src/`)**: TanStack Start + Drizzle + Supabase stub (`src/routes/api/public/*`), retained untouched for Lovable compatibility.
- **What Was Incomplete Before**:
  - `expo/app/(tabs)/` only contained `_layout.tsx` and `_layout.web.tsx`; the 4 tab route files (`matches.tsx`, `intel.tsx`, `picks.tsx`, `fan-zone.tsx`) and `/profile` route were missing.
  - All 4 screens in `expo/components/match-screens.tsx` used static arrays from `expo/lib/cricket-demo.ts`.
  - No Java Spring Boot + MySQL + WebSocket + AI backend existed yet.

## 2. Production Architecture Added

### Backend (`backend/` — Java 21 + Spring Boot 3.4.3 + MySQL 8)
- **Live Match Simulator (`MatchSimulatorService`)**: `@Scheduled(fixedRate = 3000)` ticks 1 ball every 3 seconds, looping forever across death-overs T20 chases, persisting `MatchStateEntity` and `DeliveryEntity` in MySQL, and broadcasting `SCOREBOARD_UPDATE` + `COMMENTARY_EVENT` over WebSocket (`/ws/match`).
- **WebSocket (`MatchWebSocketHandler`, `WebSocketConfig`)**: Native WebSocket endpoint `/ws/match` pushing live scoreboard, AI ball-by-ball commentary, moderated Fan Zone chat, and leaderboard updates.
- **Authentication (`AuthController`, `JwtService`, `JwtAuthFilter`, `SecurityConfig`)**: Stateless JWT + BCrypt password hashing (`/api/auth/register`, `/api/auth/login`, `/api/auth/me`).
- **Predictions & Leaderboard (`PredictionController`)**: 4 markets (`Match winner`, `Next over runs`, `Next wicket`, `Final total`) persisted in MySQL `predictions` table, auto-settled by the simulator when overs/match complete, updating user points & leaderboard rankings.
- **Persistent Fan Chat + AI Moderation (`ChatController`, `AiService`)**: Messages persisted in MySQL `chat_messages` and broadcast over `/ws/match` only after passing `AiService.moderateChatMessage()`.
- **AI Engine (`AiService`, `AiController`)**: Supports **Gemini API** (`GEMINI_API_KEY`) and **Groq API** (`GROQ_API_KEY`), with automatic cricket-context fallback when no key is configured:
  - AI-generated ball-by-ball commentary (`generateBallCommentary`)
  - AI-powered Ask the Match (`POST /api/ai/ask`)
  - AI chat moderation (`moderateChatMessage`)

### Frontend (`expo/`)
- Added missing routes: `expo/app/(tabs)/matches.tsx`, `intel.tsx`, `picks.tsx`, `fan-zone.tsx`, and `expo/app/profile.tsx`.
- Added `expo/lib/krikbuzz-api.ts` (REST + JWT storage) and `expo/lib/krikbuzz-live.tsx` (`KrikbuzzProvider` managing WebSocket `/ws/match` with auto-reconnect).
- Updated `expo/components/match-screens.tsx` and `expo/app/_layout.tsx` to connect the existing Lovable UI to live WebSocket & REST data.

## 3. Running Locally

### Option A: Docker Compose (MySQL + Backend)
```bash
docker compose up -d --build
```
Backend runs at `http://localhost:8080`, WebSocket at `ws://localhost:8080/ws/match`.

### Option B: Run Backend Locally (with H2 or MySQL)
```bash
cd backend
# Using in-memory H2 (MySQL mode) for quick local run:
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=h2"
# Or with MySQL running on localhost:3306:
./mvnw.cmd spring-boot:run
```

### Run Frontend (`expo/`)
```bash
cd expo
# Optional: point to your backend URL (defaults to http://localhost:8080)
# set EXPO_PUBLIC_API_URL=http://localhost:8080
npm run dev
```

## 4. Deployment

1. **Backend (Railway / Render / Fly.io using `backend/Dockerfile`)**:
   - Provision a managed **MySQL 8** database.
   - Deploy `backend/` using `backend/Dockerfile`.
   - Set env vars: `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, `GEMINI_API_KEY` (or `GROQ_API_KEY`), `CORS_ALLOWED_ORIGINS`.
2. **Frontend (Vercel using `expo/vercel.json`)**:
   - Set Root Directory in Vercel to `expo`.
   - Set env var `EXPO_PUBLIC_API_URL=https://<your-backend-domain>`.
   - Vercel builds `expo export --platform web` into `dist/` and serves the SPA.
