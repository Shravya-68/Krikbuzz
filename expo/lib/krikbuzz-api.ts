import AsyncStorage from "@react-native-async-storage/async-storage";

const TOKEN_KEY = "krikbuzz_jwt_token";

export function getApiBaseUrl(): string {
  const configured = process.env.EXPO_PUBLIC_API_URL;
  if (configured && configured.trim().length > 0) {
    return configured.trim().replace(/\/+$/, "");
  }
  return "http://localhost:8080";
}

export function getWsBaseUrl(): string {
  const base = getApiBaseUrl();
  if (base.startsWith("https://")) return "wss://" + base.slice("https://".length);
  if (base.startsWith("http://")) return "ws://" + base.slice("http://".length);
  return base;
}

export async function getStoredToken(): Promise<string | null> {
  try {
    return await AsyncStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export async function setStoredToken(token: string | null): Promise<void> {
  try {
    if (token) await AsyncStorage.setItem(TOKEN_KEY, token);
    else await AsyncStorage.removeItem(TOKEN_KEY);
  } catch {
    // Ignore storage errors in restricted environments
  }
}

export class HttpError extends Error {
  readonly status: number;
  readonly body: unknown;

  constructor(status: number, message: string, body?: unknown) {
    super(message);
    this.name = "HttpError";
    this.status = status;
    this.body = body;
  }
}

export interface DeliveryItem {
  id: string;
  seq: number;
  matchId?: string;
  ball: string;
  runs?: number;
  wicket?: boolean;
  boundary?: boolean;
  mark: string;
  kind: "run" | "boundary" | "wicket" | string;
  text: string;
  commentary?: string;
  aiGenerated?: boolean;
  totalRuns?: number;
  totalWickets?: number;
  ballsBowled?: number;
  overs?: string;
  runsNeeded?: number;
  ballsRemaining?: number;
  currentRunRate?: number;
  requiredRunRate?: number;
  winProbability?: number;
  status?: string;
  resultText?: string;
  strikerName?: string;
  strikerRuns?: number;
  strikerBalls?: number;
  nonStrikerName?: string;
  nonStrikerRuns?: number;
  nonStrikerBalls?: number;
  bowlerName?: string;
  partnershipRuns?: number;
  partnershipBalls?: number;
}

export interface LiveMatchState {
  id: string;
  matchId: string;
  lastSeq: number;
  matchTitle: string;
  venue: string;
  battingTeam: string;
  battingShort: string;
  bowlingTeam: string;
  bowlingShort: string;
  runs: number;
  wickets: number;
  overs: string;
  ballsBowled: number;
  target: number;
  runsNeeded: number;
  ballsRemaining: number;
  currentRunRate: number;
  requiredRunRate: number;
  partnershipRuns: number;
  partnershipBalls: number;
  strikerName: string;
  strikerRuns: number;
  strikerBalls: number;
  nonStrikerName: string;
  nonStrikerRuns: number;
  nonStrikerBalls: number;
  bowlerName: string;
  winProbability: number;
  status: string;
  resultText?: string;
  cycleNumber: number;
  aiProvider?: string;
  deliveries: DeliveryItem[];
}

export interface LeaderboardEntry {
  rank: number;
  username?: string;
  name: string;
  points: number;
  right: number;
  initials: string;
  self?: boolean;
}

export type ChatReactionType = "fire" | "clap" | "hundred";

export interface ChatMessageItem {
  id: string;
  matchId?: string;
  userId?: number;
  name: string;
  initials?: string;
  time: string;
  message: string;
  flair: string;
  reactions?: {
    fire: number;
    clap: number;
    hundred: number;
  };
}

export interface AuthUser {
  id: number;
  username: string;
  displayName: string;
  email: string;
  role?: string;
  points: number;
  correctCalls: number;
}

async function apiRequest<T>(path: string, init: RequestInit = {}, token?: string | null): Promise<T> {
  const headers = new Headers(init.headers);
  if (!headers.has("Content-Type") && init.body) {
    headers.set("Content-Type", "application/json");
  }
  const activeToken = token !== undefined ? token : await getStoredToken();
  if (activeToken) {
    headers.set("Authorization", `Bearer ${activeToken}`);
  }
  const response = await fetch(`${getApiBaseUrl()}${path}`, { ...init, headers });
  const text = await response.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }
  if (!response.ok) {
    const errMsg =
      typeof data === "object" && data !== null && "error" in data
        ? String((data as { error: unknown }).error)
        : `Request failed (${response.status})`;
    throw new HttpError(response.status, errMsg, data);
  }
  return data as T;
}

export const krikbuzzApi = {
  getHealth: () => apiRequest<{ status: string; service: string; aiProvider: string }>("/api/health"),
  getMatches: () => apiRequest<LiveMatchState[]>("/api/matches"),
  getMatchBalls: async (matchId = "demo", since = 0): Promise<DeliveryItem[]> => {
    const res = await apiRequest<DeliveryItem[] | { balls: DeliveryItem[] }>(
      `/api/matches/${encodeURIComponent(matchId)}/balls?since=${since}`,
    );
    return Array.isArray(res) ? res : (res.balls ?? []);
  },
  getLeaderboard: (matchId = "demo") =>
    apiRequest<LeaderboardEntry[]>(`/api/matches/${encodeURIComponent(matchId)}/leaderboard`),
  getChatMessages: (matchId = "demo") =>
    apiRequest<ChatMessageItem[]>(`/api/matches/${encodeURIComponent(matchId)}/chat`),
  postChatMessage: (message: string, matchId = "demo") =>
    apiRequest<ChatMessageItem>(`/api/matches/${encodeURIComponent(matchId)}/chat`, {
      method: "POST",
      body: JSON.stringify({ message }),
    }),
  reactToChat: (messageId: string, reaction: ChatReactionType, matchId = "demo") =>
    apiRequest<ChatMessageItem>(`/api/matches/${encodeURIComponent(matchId)}/chat/${encodeURIComponent(messageId)}/react`, {
      method: "POST",
      body: JSON.stringify({ reaction }),
    }),
  askTheMatch: (question: string, matchId = "demo") =>
    apiRequest<{ matchId: string; question: string; answer: string; provider: string }>(
      `/api/matches/${encodeURIComponent(matchId)}/ask`,
      {
        method: "POST",
        body: JSON.stringify({ question }),
      },
    ),
  getMyPredictions: () =>
    apiRequest<{
      cycleNumber: number;
      currentOver: number;
      overStarted: boolean;
      picks: Record<string, string>;
      resolvedCount: number;
      wonCount: number;
      points: number;
    }>("/api/predictions/my"),
  submitPrediction: (
    payload: { market: string; bucket?: string; option?: string; overNumber?: number; innings?: number },
    matchId = "demo",
  ) =>
    apiRequest<{
      id: number;
      matchId: string;
      market: string;
      option: string;
      overNumber: number;
      innings: number;
      cycleNumber: number;
    }>(`/api/matches/${encodeURIComponent(matchId)}/predictions`, {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  signup: (payload: { username: string; displayName: string; email: string; password: string }) =>
    apiRequest<{ token: string; user: AuthUser }>("/api/auth/signup", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  login: (payload: { email: string; password: string }) =>
    apiRequest<{ token: string; user: AuthUser }>("/api/auth/login", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  me: (token?: string | null) => apiRequest<AuthUser>("/api/auth/me", {}, token),
};
