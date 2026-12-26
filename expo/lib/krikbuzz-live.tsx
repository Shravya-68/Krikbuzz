import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";

import {
  type AuthUser,
  type ChatMessageItem,
  type ChatReactionType,
  type DeliveryItem,
  type LeaderboardEntry,
  type LiveMatchState,
  getStoredToken,
  getWsBaseUrl,
  krikbuzzApi,
  setStoredToken,
} from "@/lib/krikbuzz-api";

export type OverBucket = "0-5" | "6-10" | "11+";

interface KrikbuzzContextValue {
  match: LiveMatchState | null;
  deliveries: DeliveryItem[];
  loading: boolean;
  connected: boolean;
  reconnecting: boolean;
  onlineFans: number;
  backendError: string | null;
  aiProvider: string;
  user: AuthUser | null;
  authLoading: boolean;
  leaderboard: LeaderboardEntry[];
  chatMessages: ChatMessageItem[];
  myOverPick: OverBucket | null;
  myStats: { resolvedCount: number; wonCount: number; points: number };
  signIn: (email: string, password: string) => Promise<void>;
  signup: (payload: { username: string; displayName: string; email: string; password: string }) => Promise<void>;
  signOut: () => Promise<void>;
  submitOverBucket: (bucket: OverBucket, overNumber: number) => Promise<void>;
  sendChat: (message: string) => Promise<void>;
  reactToChat: (messageId: string, reaction: ChatReactionType) => Promise<void>;
  askMatch: (question: string) => Promise<{ answer: string; provider: string }>;
  refreshAll: () => Promise<void>;
}

const KrikbuzzContext = createContext<KrikbuzzContextValue | null>(null);

export function KrikbuzzProvider({ children }: { children: ReactNode }) {
  const [match, setMatch] = useState<LiveMatchState | null>(null);
  const [deliveries, setDeliveries] = useState<DeliveryItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [connected, setConnected] = useState(false);
  const [reconnecting, setReconnecting] = useState(false);
  const [onlineFans, setOnlineFans] = useState(0);
  const [backendError, setBackendError] = useState<string | null>(null);
  const [aiProvider, setAiProvider] = useState("local-fallback");
  const [user, setUser] = useState<AuthUser | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [leaderboard, setLeaderboard] = useState<LeaderboardEntry[]>([]);
  const [chatMessages, setChatMessages] = useState<ChatMessageItem[]>([]);
  const [myOverPick, setMyOverPick] = useState<OverBucket | null>(null);
  const [myStats, setMyStats] = useState({ resolvedCount: 0, wonCount: 0, points: 0 });

  const wsRef = useRef<WebSocket | null>(null);
  const lastSeqRef = useRef<number>(0);
  const userRef = useRef<AuthUser | null>(null);

  useEffect(() => {
    userRef.current = user;
  }, [user]);

  const loadAuthenticatedData = useCallback(async () => {
    try {
      const token = await getStoredToken();
      if (!token) {
        setUser(null);
        return;
      }
      const me = await krikbuzzApi.me(token);
      setUser(me);
      const picksData = await krikbuzzApi.getMyPredictions().catch(() => null);
      if (picksData) {
        const pick = picksData.picks["Next over runs"];
        setMyOverPick(pick === "0-5" || pick === "6-10" || pick === "11+" ? pick : null);
        setMyStats({
          resolvedCount: picksData.resolvedCount,
          wonCount: picksData.wonCount,
          points: picksData.points,
        });
      }
    } catch {
      setUser(null);
    } finally {
      setAuthLoading(false);
    }
  }, []);

  const refreshAll = useCallback(async () => {
    setBackendError(null);
    try {
      const [health, matches, balls, board, chat] = await Promise.all([
        krikbuzzApi.getHealth(),
        krikbuzzApi.getMatches(),
        krikbuzzApi.getMatchBalls("demo", 0),
        krikbuzzApi.getLeaderboard("demo"),
        krikbuzzApi.getChatMessages("demo"),
      ]);
      setAiProvider(health.aiProvider ?? "local-fallback");
      const demo = matches.find((m) => m.id === "demo" || m.matchId === "demo") ?? matches[0] ?? null;
      if (demo) {
        setMatch(demo);
      }
      const orderedDesc = [...balls].sort((a, b) => (b.seq ?? 0) - (a.seq ?? 0));
      setDeliveries(orderedDesc.slice(0, 30));
      if (orderedDesc.length > 0) {
        lastSeqRef.current = Math.max(lastSeqRef.current, orderedDesc[0].seq ?? 0);
      } else if (demo?.lastSeq) {
        lastSeqRef.current = Math.max(lastSeqRef.current, demo.lastSeq);
      }
      setLeaderboard(board);
      setChatMessages(chat);
      setBackendError(null);
    } catch (err) {
      setBackendError(err instanceof Error ? err.message : "Unable to reach Krikbuzz Live backend.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    let reconnectTimer: ReturnType<typeof setTimeout> | null = null;

    const connectWs = () => {
      if (cancelled) return;
      try {
        const since = lastSeqRef.current;
        const ws = new WebSocket(`${getWsBaseUrl()}/ws?matchId=demo&since=${since}`);
        wsRef.current = ws;

        ws.onopen = () => {
          if (!cancelled) {
            setConnected(true);
            setReconnecting(false);
            setOnlineFans((prev) => Math.max(prev, 1));
            setBackendError(null);
          }
        };

        ws.onmessage = (event) => {
          if (cancelled) return;
          try {
            const parsed = JSON.parse(String(event.data)) as Record<string, unknown>;
            if (parsed.type === "ball") {
              const ball = parsed as unknown as DeliveryItem;
              const seq = Number(ball.seq ?? 0);
              if (seq > lastSeqRef.current) {
                lastSeqRef.current = seq;
              }
              setDeliveries((prev) => {
                const filtered = prev.filter((d) => d.seq !== seq && d.id !== ball.id);
                return [ball, ...filtered].sort((a, b) => (b.seq ?? 0) - (a.seq ?? 0)).slice(0, 30);
              });
              setMatch((prev) => {
                if (!prev) return prev;
                return {
                  ...prev,
                  lastSeq: Math.max(prev.lastSeq ?? 0, seq),
                  runs: ball.totalRuns ?? prev.runs,
                  wickets: ball.totalWickets ?? prev.wickets,
                  ballsBowled: ball.ballsBowled ?? prev.ballsBowled,
                  overs: ball.overs ?? prev.overs,
                  runsNeeded: ball.runsNeeded ?? prev.runsNeeded,
                  ballsRemaining: ball.ballsRemaining ?? prev.ballsRemaining,
                  currentRunRate: ball.currentRunRate ?? prev.currentRunRate,
                  requiredRunRate: ball.requiredRunRate ?? prev.requiredRunRate,
                  winProbability: ball.winProbability ?? prev.winProbability,
                  status: ball.status ?? prev.status,
                  resultText: ball.resultText ?? prev.resultText,
                  strikerName: ball.strikerName ?? prev.strikerName,
                  strikerRuns: ball.strikerRuns ?? prev.strikerRuns,
                  strikerBalls: ball.strikerBalls ?? prev.strikerBalls,
                  nonStrikerName: ball.nonStrikerName ?? prev.nonStrikerName,
                  nonStrikerRuns: ball.nonStrikerRuns ?? prev.nonStrikerRuns,
                  nonStrikerBalls: ball.nonStrikerBalls ?? prev.nonStrikerBalls,
                  bowlerName: ball.bowlerName ?? prev.bowlerName,
                  partnershipRuns: ball.partnershipRuns ?? prev.partnershipRuns,
                  partnershipBalls: ball.partnershipBalls ?? prev.partnershipBalls,
                };
              });
            } else if (parsed.type === "CHAT_MESSAGE") {
              const msg = parsed.payload as ChatMessageItem;
              setChatMessages((prev) => [msg, ...prev.filter((m) => m.id !== msg.id)].slice(0, 50));
            } else if (parsed.type === "CHAT_REACTION") {
              const updated = parsed.payload as ChatMessageItem;
              setChatMessages((prev) => prev.map((m) => (m.id === updated.id ? updated : m)));
            } else if (parsed.type === "FAN_COUNT") {
              const info = parsed.payload as { matchId?: string; count?: number };
              if (typeof info.count === "number") {
                setOnlineFans(info.count);
              }
            } else if (parsed.type === "LEADERBOARD_UPDATE") {
              const rows = parsed.payload as { username: string; displayName: string; points: number; correctCalls: number }[];
              const currentUser = userRef.current;
              setLeaderboard(
                rows.map((r, idx) => ({
                  rank: idx + 1,
                  username: r.username,
                  name: r.displayName,
                  points: r.points,
                  right: r.correctCalls,
                  initials: r.displayName
                    .split(" ")
                    .map((p) => p[0])
                    .join("")
                    .slice(0, 2)
                    .toUpperCase(),
                  self: currentUser ? r.username === currentUser.username : false,
                })),
              );
              if (currentUser) {
                const mine = rows.find((r) => r.username === currentUser.username);
                if (mine) {
                  setUser((prev) => (prev ? { ...prev, points: mine.points, correctCalls: mine.correctCalls } : prev));
                  setMyStats((prev) => ({ ...prev, points: mine.points }));
                }
              }
            }
          } catch {
            // Ignore malformed socket frames
          }
        };

        ws.onclose = () => {
          if (!cancelled) {
            setConnected(false);
            setReconnecting(true);
            reconnectTimer = setTimeout(connectWs, 3000);
          }
        };

        ws.onerror = () => {
          ws.close();
        };
      } catch {
        if (!cancelled) {
          setConnected(false);
          setReconnecting(true);
          reconnectTimer = setTimeout(connectWs, 3000);
        }
      }
    };

    refreshAll().then(() => {
      if (!cancelled) connectWs();
    });
    loadAuthenticatedData();

    return () => {
      cancelled = true;
      if (reconnectTimer) clearTimeout(reconnectTimer);
      wsRef.current?.close();
    };
  }, [refreshAll, loadAuthenticatedData]);

  const signIn = async (email: string, password: string) => {
    const res = await krikbuzzApi.login({ email, password });
    await setStoredToken(res.token);
    setUser(res.user);
    await refreshAll();
    const picksData = await krikbuzzApi.getMyPredictions().catch(() => null);
    if (picksData) {
      const pick = picksData.picks["Next over runs"];
      setMyOverPick(pick === "0-5" || pick === "6-10" || pick === "11+" ? pick : null);
      setMyStats({
        resolvedCount: picksData.resolvedCount,
        wonCount: picksData.wonCount,
        points: picksData.points,
      });
    }
  };

  const signup = async (payload: { username: string; displayName: string; email: string; password: string }) => {
    const res = await krikbuzzApi.signup(payload);
    await setStoredToken(res.token);
    setUser(res.user);
    setMyOverPick(null);
    setMyStats({ resolvedCount: 0, wonCount: 0, points: res.user.points });
    await refreshAll();
  };

  const signOut = async () => {
    await setStoredToken(null);
    setUser(null);
    setMyOverPick(null);
  };

  const submitOverBucket = async (bucket: OverBucket, overNumber: number) => {
    await krikbuzzApi.submitPrediction(
      { market: "Next over runs", bucket, overNumber, innings: 1 },
      "demo",
    );
    setMyOverPick(bucket);
  };

  const sendChat = async (message: string) => {
    const saved = await krikbuzzApi.postChatMessage(message, "demo");
    setChatMessages((prev) => [saved, ...prev.filter((m) => m.id !== saved.id)].slice(0, 50));
  };

  const reactToChat = async (messageId: string, reaction: ChatReactionType) => {
    const updated = await krikbuzzApi.reactToChat(messageId, reaction, "demo");
    setChatMessages((prev) => prev.map((m) => (m.id === updated.id ? updated : m)));
  };

  const askMatch = async (question: string) => {
    const res = await krikbuzzApi.askTheMatch(question, "demo");
    return { answer: res.answer, provider: res.provider };
  };

  return (
    <KrikbuzzContext.Provider
      value={{
        match,
        deliveries,
        loading,
        connected,
        reconnecting,
        onlineFans,
        backendError,
        aiProvider,
        user,
        authLoading,
        leaderboard,
        chatMessages,
        myOverPick,
        myStats,
        signIn,
        signup,
        signOut,
        submitOverBucket,
        sendChat,
        reactToChat,
        askMatch,
        refreshAll,
      }}
    >
      {children}
    </KrikbuzzContext.Provider>
  );
}

export function useKrikbuzz() {
  const ctx = useContext(KrikbuzzContext);
  if (!ctx) throw new Error("useKrikbuzz must be used inside KrikbuzzProvider");
  return ctx;
}
