# Krikbuzz Live — AI-Powered Real-Time Cricket Match Centre

**Krikbuzz Live** is a full-stack real-time cricket match centre built for the **India AI Open Full Stack Developer Round 2** challenge. It pairs the original Lovable-designed **Expo / React Native Web** interface with a **Java 21 + Spring Boot 3.4 + MySQL 8** backend featuring WebSockets, a continuous 3-second live match simulator, JWT authentication, live predictions & leaderboard, persistent moderated fan chat, and Gemini/Groq AI integration.

---

## Features
- **Real-Time Scoreboard & Ball-by-Ball Commentary**: Live WebSocket updates (`/ws/match`) every 3 seconds with automatic reconnection.
- **Infinite Live Match Simulator**: `@Scheduled(fixedRate = 3000)` simulates a T20 death-overs chase and automatically starts a new cycle when a match ends.
- **JWT User Authentication**: Register, sign in, and persist sessions with BCrypt-hashed passwords and HMAC-SHA JWTs.
- **Match Predictions & Leaderboard**: Exact over-runs buckets (`0-5`, `6-10`, `11+`), one prediction per fan per innings & over, locked at over start, scored **10 pts** (exact) / **3 pts** (adjacent).
- **Persistent Fan Zone Chat**: Messages saved per match in MySQL, rate-limited to **5 messages per 10 seconds**, broadcast in real time after fail-closed AI moderation (**HTTP 422** for abusive content).
- **AI Engine (Gemini / Groq + Context Fallback)**:
  - Non-blocking asynchronous AI ball-by-ball commentary (generated from ball data only)
  - AI-powered **Ask the Match** (`POST /api/ai/ask`, strictly grounded in stored match data with refusal for unsupported questions)
  - Fail-closed AI chat moderation

---

## Demo & Test Credentials
Seeded automatically on backend startup by `DataInitializer`:
- **Fan**: `fan@krikbuzz.live` / `krikbuzz123` (`ROLE_FAN`)
- **Admin**: `admin@krikbuzz.live` / `admin123` (`ROLE_ADMIN`)

---

## Local Installation & Running

### Prerequisites
- **Java 21+**
- **Node.js 20+** & `npm`
- **MySQL 8** (or Docker, or use Spring's `h2` profile for zero-setup local testing)

### 1. Configure Environment
Copy `.env.example` values into your shell or platform environment:
- Backend variables: `backend/.env.example`
- Frontend variables: `expo/.env.example`

### 2. Run Backend + MySQL (Docker Compose)
```bash
docker compose up -d --build
```
Or run the backend directly against local MySQL or in-memory H2 (`MODE=MySQL`):
```bash
cd backend
# Quick local run (H2 in MySQL mode):
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=h2"

# Or with MySQL 8 running on localhost:3306:
./mvnw.cmd spring-boot:run
```

### 3. Run Frontend (`expo/`)
```bash
cd expo
npm install --legacy-peer-deps
npm run dev
```

---

## API Endpoints

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/health` | Public | Returns `{"status":"ok",...}` |
| `POST` | `/api/auth/signup` | Public | Register `FAN` account & receive JWT |
| `POST` | `/api/auth/login` | Public | Authenticate & receive JWT (with `role`) |
| `GET` | `/api/auth/me` | Bearer JWT | Current authenticated user profile |
| `GET` | `/api/matches` | Public | List matches (includes `"demo"`) |
| `GET` | `/api/matches/{id}` | Public | Get match state by ID (e.g. `demo`) |
| `GET` | `/api/matches/{id}/balls?since={seq}` | Public | Ordered ball deliveries with `seq > since` |
| `GET` | `/api/match/live` | Public | Legacy live match snapshot (Expo compat) |
| `POST` | `/api/admin/matches/{id}/simulate` | `ADMIN` JWT | Trigger next ball simulation for match |
| `GET` | `/api/predictions/markets` | Public | Available prediction markets (`0-5`, `6-10`, `11+`) |
| `GET` | `/api/predictions/my` | Bearer JWT | User's picks, over lock status & points |
| `POST` | `/api/matches/{id}/predictions` | Bearer JWT | Submit per-over prediction (409 if locked/duplicate) |
| `POST` | `/api/predictions` | Bearer JWT | Legacy prediction endpoint |
| `GET` | `/api/leaderboard` | Public | Top 20 users by points |
| `GET` | `/api/matches/{id}/chat` | Public | Latest 50 approved messages for match |
| `POST` | `/api/matches/{id}/chat` | Bearer JWT | Post chat (5/10s rate limit; 422 on abusive text) |
| `GET` | `/api/chat/messages` | Public | Legacy chat list endpoint |
| `POST` | `/api/chat/messages` | Bearer JWT | Legacy chat post endpoint |
| `POST` | `/api/ai/ask` | Public | Ask the Match AI analyst |
| `WS` | `/ws?matchId=demo&since=0` | Public | Reconnect-replayable `{"type":"ball","seq":...}` stream |
| `WS` | `/ws/match` | Public | Legacy Expo live scoreboard/chat stream |

---

## Production Deployment

### 1. Backend + MySQL 8 (Railway or Render)
- **Railway**:
  1. Create a new Railway project and add a **MySQL 8** database service.
  2. Add a service from this repo with Root Directory set to `backend` (uses `backend/Dockerfile` and `backend/railway.toml`).
  3. Set environment variables:
     - `SPRING_PROFILES_ACTIVE=prod`
     - `SPRING_DATASOURCE_URL=jdbc:mysql://<HOST>:<PORT>/<DB>?useSSL=true&allowPublicKeyRetrieval=true&serverTimezone=UTC`
     - `SPRING_DATASOURCE_USERNAME=<USER>`
     - `SPRING_DATASOURCE_PASSWORD=<PASSWORD>`
     - `JWT_SECRET=<32+-char-random-secret>`
     - `CORS_ALLOWED_ORIGINS=https://<your-vercel-domain>.vercel.app`
     - `GEMINI_API_KEY` (or `GROQ_API_KEY`)
- **Render**:
  - Import the repo using the root [`render.yaml`](render.yaml) blueprint, connect a managed MySQL 8 database (e.g. Aiven/Railway/PlanetScale), and fill in the `sync: false` environment variables.

### 2. Frontend (Vercel)
1. Import the repository in **Vercel** and set **Root Directory** to `expo`.
2. Vercel reads [`expo/vercel.json`](expo/vercel.json) (`npm run build` -> `dist/`).
3. Add Environment Variable:
   - `EXPO_PUBLIC_API_URL=https://<your-backend-domain>` (no trailing slash).
4. Deploy. The frontend automatically derives `wss://<your-backend-domain>/ws/match`.

---

## Documentation
- [ARCHITECTURE.md](ARCHITECTURE.md) — System diagram, database schema, and AI usage log.
- [VERIFICATION_REPORT.md](VERIFICATION_REPORT.md) — Audit results and test evidence.
