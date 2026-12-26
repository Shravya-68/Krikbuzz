import { useMemo, useState } from "react";
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from "react-native";
import { LinearGradient } from "expo-linear-gradient";
import { router } from "expo-router";
import { useToast } from "@/components/ui/Toast";
import {
  AppIcon,
  ConnectionErrorBanner,
  DemoFlag,
  EmptyStateCard,
  LivePulseDot,
  ScreenScroll,
  ScreenTitle,
  SectionTitle,
  SkeletonCard,
} from "@/components/match-ui";
import { type ChatReactionType, type LiveMatchState } from "@/lib/krikbuzz-api";
import { type OverBucket, useKrikbuzz } from "@/lib/krikbuzz-live";
import { useThemeColors } from "@/lib/theme";

const Lime = "#caf560";

function isMatchCompleted(match: LiveMatchState): boolean {
  return (
    match.status === "COMPLETED" ||
    match.status === "WON" ||
    match.ballsBowled >= 120 ||
    match.wickets >= 10 ||
    match.runs >= match.target
  );
}

function getFinalResultText(match: LiveMatchState): string {
  if (match.resultText && match.resultText.trim().length > 0) {
    return match.resultText;
  }
  if (match.runs >= match.target) {
    const wkLeft = Math.max(1, 10 - match.wickets);
    return `${match.battingTeam} won by ${wkLeft} ${wkLeft === 1 ? "wicket" : "wickets"}`;
  }
  const firstInnings = match.target - 1;
  if (match.runs === firstInnings) {
    return "Match tied";
  }
  const margin = Math.max(1, firstInnings - match.runs);
  return `${match.bowlingTeam} won by ${margin} ${margin === 1 ? "run" : "runs"}`;
}

function ScoreGlyph({ value, kind }: { value: string; kind: string }) {
  const isBoundary = kind === "boundary";
  const isWicket = kind === "wicket";
  return (
    <View
      className={`h-10 w-10 items-center justify-center rounded-full ${isWicket ? "bg-destructive" : isBoundary ? "bg-primary" : "bg-secondary"}`}
    >
      <Text className={`text-[13px] font-extrabold ${isWicket ? "text-destructive-foreground" : isBoundary ? "text-primary-foreground" : "text-secondary-foreground"}`}>
        {value}
      </Text>
    </View>
  );
}

function TopBar() {
  const colors = useThemeColors();
  const { connected, reconnecting, user } = useKrikbuzz();
  return (
    <View className="mb-5 flex-row items-center justify-between">
      <View className="flex-row items-center gap-2.5">
        <View className="h-9 w-9 items-center justify-center rounded-control bg-primary">
          <AppIcon symbol="bolt.fill" size={18} color={colors.primaryForeground} />
        </View>
        <View>
          <Text className="text-[15px] font-black tracking-[1.6px] text-foreground">KRIKBUZZ LIVE</Text>
          <Text className="text-[10px] font-semibold tracking-[1px] text-muted-foreground">AI MATCH CENTRE</Text>
        </View>
      </View>
      <View className="flex-row items-center gap-2.5">
        <DemoFlag active={connected}>
          {connected ? "WS LIVE" : reconnecting ? "RECONNECTING" : "OFFLINE"}
        </DemoFlag>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Open profile"
          onPress={() => router.push("/profile")}
          className="min-h-[44px] min-w-[44px] items-center justify-center rounded-full border border-border bg-card active:opacity-70"
        >
          {user ? (
            <Text className="text-[13px] font-extrabold text-primary">{user.displayName.slice(0, 2).toUpperCase()}</Text>
          ) : (
            <AppIcon symbol="person.crop.circle" size={22} />
          )}
        </Pressable>
      </View>
    </View>
  );
}

export function MatchesScreen() {
  const { width } = useWindowDimensions();
  const isWide = width >= 768;
  const isDesktop = width >= 1180;
  const { match, deliveries, loading, connected, backendError, refreshAll } = useKrikbuzz();
  const lastSix = deliveries.slice(0, 6).reverse();
  const completed = match ? isMatchCompleted(match) : false;
  const finalResult = match && completed ? getFinalResultText(match) : "";

  return (
    <ScreenScroll>
      <TopBar />
      {backendError ? <ConnectionErrorBanner message={backendError} onRetry={refreshAll} /> : null}

      {loading && !match ? (
        <View>
          <SkeletonCard height={240} />
          <SkeletonCard height={110} />
          <SkeletonCard height={180} />
        </View>
      ) : !match ? (
        <EmptyStateCard title="No live match available" detail="Tap Retry above once the Spring Boot backend is running." />
      ) : (
        <View className={isDesktop ? "flex-row items-start gap-6" : "gap-0"}>
          <View style={isDesktop ? { flex: 1.35, minWidth: 0 } : { width: "100%" }}>
            <View className={isWide && !isDesktop ? "mb-6 flex-row gap-4" : "mb-6 gap-4"}>
              <LinearGradient
                colors={["#132436", "#0b1622"]}
                start={{ x: 0, y: 0 }}
                end={{ x: 1, y: 1 }}
                style={{ borderRadius: 20, padding: 20, flex: isWide && !isDesktop ? 1.4 : undefined }}
                className="border border-border"
              >
              <View className="mb-4 flex-row items-center justify-between">
                {completed ? (
                  <View className="flex-row items-center gap-2 rounded-control bg-primary/15 px-3 py-1.5">
                    <View className="h-2 w-2 rounded-full bg-primary" />
                    <Text className="text-[11px] font-extrabold tracking-[1px] text-primary">COMPLETED</Text>
                  </View>
                ) : (
                  <View className="flex-row items-center gap-2 rounded-control bg-destructive/15 px-3 py-1.5">
                    <LivePulseDot />
                    <Text className="text-[11px] font-extrabold tracking-[1px] text-destructive">
                      {connected ? `LIVE · ${match.status}` : match.status}
                    </Text>
                  </View>
                )}
                <Text className="text-[12px] font-medium text-muted-foreground">{match.venue} · {match.matchTitle}</Text>
              </View>

              <View className="mb-5 flex-row items-center justify-between">
                <View className="flex-1">
                  <View className="mb-2 h-11 w-11 items-center justify-center rounded-control bg-secondary">
                    <Text className="text-[14px] font-black text-primary">{match.battingShort}</Text>
                  </View>
                  <Text className="text-[16px] font-bold text-foreground">{match.battingTeam}</Text>
                  <Text className="mt-1 text-[12px] text-muted-foreground">vs {match.bowlingTeam} · {match.overs} ov</Text>
                </View>
                <View className="items-end">
                  <Text className="text-[54px] font-black leading-[60px] tracking-[-2px] tabular-nums text-foreground">
                    {match.runs}
                    <Text className="text-[30px] font-semibold text-muted-foreground">/{match.wickets}</Text>
                  </Text>
                  <Text className="text-[13px] font-medium text-muted-foreground">Target {match.target}</Text>
                </View>
              </View>

              <View className="mb-4 h-px bg-border" />
              <View className="mb-4 flex-row items-center justify-between gap-3">
                <View className="flex-1">
                  {completed ? (
                    <>
                      <Text className="text-[11px] font-bold tracking-[1px] text-primary">FINAL RESULT</Text>
                      <Text className="mt-1 text-[16px] font-extrabold text-foreground">{finalResult}</Text>
                    </>
                  ) : (
                    <>
                      <Text className="text-[11px] font-bold tracking-[1px] text-muted-foreground">
                        NEED {match.runsNeeded} OFF {match.ballsRemaining} {match.ballsRemaining === 1 ? "BALL" : "BALLS"}
                      </Text>
                      <Text className="mt-1 text-[16px] font-bold text-foreground">
                        Required RR {match.requiredRunRate.toFixed(2)}
                      </Text>
                    </>
                  )}
                </View>
                <View className="rounded-control bg-secondary px-3.5 py-2">
                  <Text className="text-[10px] font-bold tracking-[1px] text-muted-foreground">CURRENT RR</Text>
                  <Text className="mt-0.5 text-right text-[18px] font-extrabold tabular-nums text-primary">
                    {match.currentRunRate.toFixed(2)}
                  </Text>
                </View>
              </View>

              <Text className="mb-2 text-[11px] font-bold tracking-[1px] text-muted-foreground">RECENT DELIVERIES</Text>
              <View className="flex-row gap-2">
                {lastSix.length === 0 ? (
                  <Text className="text-[12px] text-muted-foreground">Waiting for next delivery…</Text>
                ) : (
                  lastSix.map((ball) => (
                    <View key={`${ball.seq}-${ball.id}`} className="flex-1 items-center rounded-control bg-secondary py-2">
                      <Text className={`text-[14px] font-extrabold ${ball.kind === "boundary" ? "text-primary" : ball.kind === "wicket" ? "text-destructive" : "text-secondary-foreground"}`}>
                        {ball.mark}
                      </Text>
                      <Text className="mt-0.5 text-[10px] text-muted-foreground">{ball.ball}</Text>
                    </View>
                  ))
                )}
              </View>
            </LinearGradient>

            <View style={{ flex: isWide && !isDesktop ? 1 : undefined }} className={isDesktop ? "flex-row gap-4" : "gap-3"}>
              <View style={isDesktop ? { flex: 1.2, minWidth: 0 } : undefined} className="rounded-card border border-border bg-card p-4">
                <Text className="mb-3 text-[11px] font-bold tracking-[1px] text-muted-foreground">AT THE CREASE</Text>
                <View className="mb-2 flex-row items-center justify-between">
                  <Text className="text-[14px] font-bold text-primary">{match.strikerName} *</Text>
                  <Text className="text-[14px] font-bold tabular-nums text-foreground">
                    {match.strikerRuns} <Text className="text-[12px] font-normal text-muted-foreground">({match.strikerBalls})</Text>
                  </Text>
                </View>
                <View className="mb-3 flex-row items-center justify-between">
                  <Text className="text-[14px] font-semibold text-foreground">{match.nonStrikerName}</Text>
                  <Text className="text-[14px] font-semibold tabular-nums text-foreground">
                    {match.nonStrikerRuns} <Text className="text-[12px] font-normal text-muted-foreground">({match.nonStrikerBalls})</Text>
                  </Text>
                </View>
                <View className="h-px bg-border my-2" />
                <View className="flex-row items-center justify-between pt-1">
                  <Text className="text-[12px] font-semibold text-muted-foreground">BOWLING</Text>
                  <Text className="text-[13px] font-bold text-foreground">{match.bowlerName}</Text>
                </View>
              </View>

              <View style={isDesktop ? { flex: 1, minWidth: 0 } : undefined} className="flex-row gap-3">
                <View className="flex-1 rounded-card border border-border bg-card p-4">
                  <Text className="text-[11px] font-bold tracking-[1px] text-muted-foreground">PARTNERSHIP</Text>
                  <Text className="mt-2 text-[24px] font-extrabold tabular-nums text-foreground">
                    {match.partnershipRuns}
                    <Text className="text-[13px] font-medium text-muted-foreground"> ({match.partnershipBalls})</Text>
                  </Text>
                </View>
                <View className="flex-1 rounded-card border border-border bg-card p-4">
                  <Text className="text-[11px] font-bold tracking-[1px] text-muted-foreground">
                    {completed ? "FINAL RESULT" : "WIN CHANCE"}
                  </Text>
                  {completed ? (
                    <Text className="mt-2 text-[15px] font-extrabold leading-5 text-primary">{finalResult}</Text>
                  ) : (
                    <Text className="mt-2 text-[24px] font-extrabold tabular-nums text-primary">
                      {match.winProbability}
                      <Text className="text-[14px]">%</Text>
                    </Text>
                  )}
                </View>
              </View>
            </View>
          </View>
          </View>

          <View style={isDesktop ? { flex: 1, minWidth: 0 } : { width: "100%" }} className="mb-8">
            <SectionTitle
              title="Ball-by-ball timeline"
              trailing={<Text className="text-[12px] font-semibold text-muted-foreground">Seq #{match.lastSeq}</Text>}
            />
            {deliveries.length === 0 ? (
              <EmptyStateCard title="No deliveries recorded yet" detail="The live simulator delivers a new ball every 3 seconds." />
            ) : (
              <View className="rounded-card border border-border bg-card px-4">
                {deliveries.slice(0, 12).map((ball, index, arr) => (
                  <View key={`${ball.seq}-${ball.id}`} className={`flex-row items-start gap-3 py-3.5 ${index < arr.length - 1 ? "border-b border-border" : ""}`}>
                    <ScoreGlyph value={ball.mark} kind={ball.kind} />
                    <View className="flex-1 gap-1 pt-0.5">
                      <View className="flex-row items-center justify-between">
                        <Text className="text-[12px] font-bold text-muted-foreground">OVER {ball.ball}</Text>
                        <Text className="text-[11px] font-semibold text-muted-foreground">SEQ {ball.seq}</Text>
                      </View>
                      <Text className="text-[14px] leading-5 text-foreground">{ball.text ?? ball.commentary}</Text>
                    </View>
                  </View>
                ))}
              </View>
            )}
          </View>
        </View>
      )}
    </ScreenScroll>
  );
}

interface QaItem {
  id: string;
  question: string;
  answer: string;
  provider: string;
}

export function IntelScreen() {
  const { match, loading, aiProvider, backendError, refreshAll, askMatch } = useKrikbuzz();
  const [question, setQuestion] = useState("");
  const [history, setHistory] = useState<QaItem[]>([]);
  const [thinking, setThinking] = useState(false);
  const [askError, setAskError] = useState<string | null>(null);

  const ask = async (text: string) => {
    const trimmed = text.trim();
    if (!trimmed || thinking) return;
    setThinking(true);
    setAskError(null);
    setQuestion("");
    try {
      const res = await askMatch(trimmed);
      setHistory((prev) => [{ id: `${Date.now()}`, question: trimmed, answer: res.answer, provider: res.provider }, ...prev]);
    } catch (err) {
      setAskError(err instanceof Error ? err.message : "Could not reach AI Match Assistant.");
    } finally {
      setThinking(false);
    }
  };

  return (
    <KeyboardAvoidingView className="flex-1 bg-background" behavior={Platform.OS === "ios" ? "padding" : "height"}>
      <ScreenScroll>
        <TopBar />
        <ScreenTitle title="AI Match Assistant" detail="Ask live tactical questions grounded strictly in stored match telemetry." />
        {backendError ? <ConnectionErrorBanner message={backendError} onRetry={refreshAll} /> : null}

        {loading && !match ? (
          <SkeletonCard height={180} />
        ) : match ? (
          <LinearGradient
            colors={["#132436", "#0b1622"]}
            start={{ x: 0, y: 0 }}
            end={{ x: 1, y: 1 }}
            style={{ borderRadius: 20, padding: 20, marginBottom: 24 }}
            className="border border-border"
          >
            <View className="mb-3 flex-row items-center justify-between">
              <Text className="text-[12px] font-bold tracking-[1px] text-muted-foreground">
                {isMatchCompleted(match) ? "FINAL MATCH SUMMARY" : "LIVE WIN PROBABILITY"}
              </Text>
              <DemoFlag active>{`AI · ${aiProvider.toUpperCase()}`}</DemoFlag>
            </View>
            {isMatchCompleted(match) ? (
              <Text className="mb-3 text-[22px] font-black text-primary">{getFinalResultText(match)}</Text>
            ) : (
              <>
                <View className="mb-3 flex-row items-end gap-2">
                  <Text className="text-[48px] font-black leading-[54px] tabular-nums text-primary">{match.winProbability}%</Text>
                  <Text className="mb-2 text-[14px] font-semibold text-muted-foreground">{match.battingTeam} to win</Text>
                </View>
                <View className="mb-4 h-2.5 overflow-hidden rounded-full bg-secondary">
                  <View className="h-full rounded-full bg-primary" style={{ width: `${match.winProbability}%` }} />
                </View>
              </>
            )}
            <Text className="text-[14px] leading-5 text-foreground">
              {isMatchCompleted(match)
                ? `Final score: ${match.runs}/${match.wickets} (${match.overs} ov) chasing ${match.target}.`
                : `Score: ${match.runs}/${match.wickets} (${match.overs} ov). Need ${match.runsNeeded} off ${match.ballsRemaining} balls (RRR ${match.requiredRunRate.toFixed(2)}).`}
            </Text>
          </LinearGradient>
        ) : null}

        <SectionTitle title="Ask the Match" trailing={<Text className="text-[12px] text-muted-foreground">Grounded AI</Text>} />
        <View className="mb-3 flex-row flex-wrap gap-2">
          {[
            "Who is favoured to win?",
            "What is the required run rate?",
            "Who are the batters at the crease?",
            "What was the weather in 1992?",
          ].map((prompt) => (
            <Pressable
              key={prompt}
              accessibilityRole="button"
              onPress={() => ask(prompt)}
              className="min-h-[44px] justify-center rounded-control border border-border bg-card px-3.5 active:opacity-70"
            >
              <Text className="text-[13px] font-semibold text-foreground">{prompt}</Text>
            </Pressable>
          ))}
        </View>

        <View className="mb-5 flex-row items-center gap-2 rounded-control border border-border bg-input px-4">
          <TextInput
            value={question}
            onChangeText={setQuestion}
            onSubmitEditing={() => ask(question)}
            returnKeyType="send"
            placeholder="Ask about score, batters, RRR, or win probability…"
            placeholderTextColor="#a4b4c0"
            className="min-h-[52px] flex-1 text-[15px] text-foreground"
          />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Ask the match"
            onPress={() => ask(question)}
            disabled={thinking}
            className="min-h-[44px] min-w-[44px] items-center justify-center rounded-control bg-primary active:opacity-70"
          >
            {thinking ? <ActivityIndicator size="small" color="#111b15" /> : <AppIcon symbol="paperplane.fill" size={17} color="#111b15" />}
          </Pressable>
        </View>

        {askError ? <ConnectionErrorBanner message={askError} onRetry={() => setAskError(null)} /> : null}

        {history.length === 0 ? (
          <EmptyStateCard title="No questions asked yet" detail="Tap a suggested question above or ask anything about the live match." />
        ) : (
          <View className="mb-8 gap-3">
            {history.map((item) => (
              <View key={item.id} className="rounded-card border border-border bg-card p-4">
                <View className="mb-2 flex-row items-center justify-between">
                  <Text className="flex-1 text-[13px] font-bold text-primary">{item.question}</Text>
                  <Text className="ml-2 text-[10px] font-bold uppercase text-muted-foreground">{item.provider}</Text>
                </View>
                <Text className="text-[14px] leading-[21px] text-foreground">{item.answer}</Text>
              </View>
            ))}
          </View>
        )}
      </ScreenScroll>
    </KeyboardAvoidingView>
  );
}

const BUCKETS: { value: OverBucket; label: string; hint: string }[] = [
  { value: "0-5", label: "0–5 runs", hint: "Tight bowling / wicket over" },
  { value: "6-10", label: "6–10 runs", hint: "Balanced rotation & 1 boundary" },
  { value: "11+", label: "11+ runs", hint: "Big death-overs charge" },
];

export function PicksScreen() {
  const { width } = useWindowDimensions();
  const isWide = width >= 768;
  const { match, myOverPick, myStats, leaderboard, user, loading, backendError, refreshAll, submitOverBucket } = useKrikbuzz();
  const [submitting, setSubmitting] = useState(false);
  const toast = useToast();

  const currentOver = match ? Math.floor(match.ballsBowled / 6) + 1 : 1;
  const overStarted = match ? match.ballsBowled % 6 > 0 : false;
  const targetOver = overStarted ? currentOver + 1 : currentOver;

  const handlePick = async (bucket: OverBucket) => {
    if (!user) {
      toast.show({ message: "Sign in on Profile to submit predictions" });
      router.push("/profile");
      return;
    }
    setSubmitting(true);
    try {
      await submitOverBucket(bucket, targetOver);
      toast.show({ message: `Over ${targetOver} pick locked: ${bucket}` });
    } catch (err) {
      toast.show({ message: err instanceof Error ? err.message : "Prediction could not be saved" });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <ScreenScroll>
      <TopBar />
      <ScreenTitle title="Predictions & Leaderboard" detail="Predict runs in the upcoming over. 10 pts exact · 3 pts adjacent." />
      {backendError ? <ConnectionErrorBanner message={backendError} onRetry={refreshAll} /> : null}

      <View className={isWide ? "mb-8 flex-row items-start gap-5" : "mb-8 gap-6"}>
        <View style={{ flex: isWide ? 1 : undefined }}>
          <View className="mb-4 flex-row items-center justify-between rounded-card border border-border bg-card p-4">
            <View>
              <Text className="text-[11px] font-bold tracking-[1px] text-muted-foreground">{user ? "YOUR POINTS" : "SIGN IN TO COMPETE"}</Text>
              <Text className="mt-1 text-[28px] font-black tabular-nums text-primary">
                {user ? user.points : myStats.points}
                <Text className="text-[14px] font-semibold text-muted-foreground"> pts</Text>
              </Text>
            </View>
            <View className="items-end">
              <Text className="text-[11px] font-bold tracking-[1px] text-muted-foreground">CORRECT CALLS</Text>
              <Text className="mt-1 text-[16px] font-bold text-foreground">{user ? user.correctCalls : myStats.wonCount}</Text>
            </View>
          </View>

          <View className="rounded-hero border border-border bg-card p-5">
            <View className="mb-2 flex-row items-center justify-between">
              <Text className="text-[19px] font-bold text-foreground">Over {targetOver} runs</Text>
              <DemoFlag active={!overStarted || Boolean(myOverPick)}>
                {myOverPick ? "LOCKED IN" : overStarted ? `NEXT OVER (${targetOver})` : "OPEN"}
              </DemoFlag>
            </View>
            <Text className="mb-4 text-[13px] leading-5 text-muted-foreground">
              {overStarted
                ? `Over ${currentOver} is in progress and locked. Pick your bucket for Over ${targetOver}.`
                : `Over ${targetOver} hasn't started yet. One prediction per fan per over.`}
            </Text>

            <View className="gap-3">
              {BUCKETS.map((b) => {
                const selected = myOverPick === b.value;
                return (
                  <Pressable
                    key={b.value}
                    accessibilityRole="button"
                    accessibilityState={{ selected, disabled: submitting }}
                    disabled={submitting}
                    onPress={() => handlePick(b.value)}
                    className={`min-h-[58px] flex-row items-center justify-between rounded-control px-4 ${selected ? "bg-primary" : "bg-secondary"} active:opacity-75`}
                  >
                    <View>
                      <Text className={`text-[15px] font-bold ${selected ? "text-primary-foreground" : "text-foreground"}`}>{b.label}</Text>
                      <Text className={`text-[12px] ${selected ? "text-primary-foreground/80" : "text-muted-foreground"}`}>{b.hint}</Text>
                    </View>
                    {selected ? (
                      <AppIcon symbol="checkmark.circle.fill" color="#111b15" size={22} />
                    ) : (
                      <View className="h-5 w-5 rounded-full border border-border" />
                    )}
                  </Pressable>
                );
              })}
            </View>
          </View>
        </View>

        <View style={{ flex: isWide ? 1 : undefined }}>
          <SectionTitle title="Live Leaderboard" trailing={<Text className="text-[12px] text-muted-foreground">Top players</Text>} />
          {loading && leaderboard.length === 0 ? (
            <SkeletonCard height={220} />
          ) : leaderboard.length === 0 ? (
            <EmptyStateCard title="Leaderboard empty" detail="Sign up and submit a prediction to claim #1." />
          ) : (
            <View className="gap-2.5">
              {leaderboard.map((player) => {
                const topThree = player.rank <= 3;
                return (
                  <View
                    key={`${player.rank}-${player.name}`}
                    className={`flex-row items-center gap-3 rounded-card border px-3.5 py-3 ${player.self ? "border-primary bg-primary/10" : topThree ? "border-primary/30 bg-card" : "border-border bg-card"}`}
                  >
                    <View className={`h-8 w-8 items-center justify-center rounded-full ${player.rank === 1 ? "bg-primary" : topThree ? "bg-secondary" : "bg-muted"}`}>
                      <Text className={`text-[13px] font-extrabold ${player.rank === 1 ? "text-primary-foreground" : topThree ? "text-primary" : "text-muted-foreground"}`}>
                        #{player.rank}
                      </Text>
                    </View>
                    <View className="h-9 w-9 items-center justify-center rounded-full bg-secondary">
                      <Text className="text-[12px] font-bold text-foreground">{player.initials}</Text>
                    </View>
                    <View className="flex-1">
                      <Text className="text-[14px] font-bold text-foreground">
                        {player.name}{player.self ? " · you" : ""}
                      </Text>
                      <Text className="mt-0.5 text-[12px] text-muted-foreground">{player.right} exact calls</Text>
                    </View>
                    <Text className="text-[16px] font-black tabular-nums text-foreground">{player.points}</Text>
                  </View>
                );
              })}
            </View>
          )}
        </View>
      </View>
    </ScreenScroll>
  );
}

const REACTIONS: { key: ChatReactionType; emoji: string }[] = [
  { key: "fire", emoji: "🔥" },
  { key: "clap", emoji: "👏" },
  { key: "hundred", emoji: "💯" },
];

export function FanZoneScreen() {
  const { width } = useWindowDimensions();
  const isWide = width >= 768;
  const {
    match,
    user,
    chatMessages,
    loading,
    connected,
    reconnecting,
    onlineFans,
    backendError,
    refreshAll,
    sendChat,
    reactToChat,
  } = useKrikbuzz();
  const toast = useToast();
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [chatFeedback, setChatFeedback] = useState<string | null>(null);
  const [muted, setMuted] = useState<string[]>([]);
  const colors = useThemeColors();

  const shownMessages = useMemo(
    () => chatMessages.filter((message) => !muted.includes(message.name)),
    [chatMessages, muted],
  );

  const send = async () => {
    const text = draft.trim();
    if (!text || sending) return;
    if (!user) {
      toast.show({ message: "Sign in to post in Fan Zone" });
      router.push("/profile");
      return;
    }
    setSending(true);
    setChatFeedback(null);
    try {
      await sendChat(text);
      setDraft("");
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Message could not be posted";
      setChatFeedback(msg);
      toast.show({ message: msg });
    } finally {
      setSending(false);
    }
  };

  const handleReact = async (messageId: string, reaction: ChatReactionType) => {
    try {
      await reactToChat(messageId, reaction);
    } catch (err) {
      toast.show({ message: err instanceof Error ? err.message : "Could not add reaction" });
    }
  };

  return (
    <KeyboardAvoidingView className="flex-1 bg-background" behavior={Platform.OS === "ios" ? "padding" : "height"}>
      <ScreenScroll>
        <TopBar />

        {/* 1. Broadcast Match Header */}
        <LinearGradient
          colors={["#14273a", "#0a1420"]}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={{ borderRadius: 18, padding: 16, marginBottom: 18 }}
          className="border border-border"
        >
          <View className="flex-row flex-wrap items-center justify-between gap-3">
            <View className="flex-row items-center gap-3">
              {match && isMatchCompleted(match) ? (
                <View className="flex-row items-center gap-1.5 rounded-control bg-primary/15 px-2.5 py-1">
                  <View className="h-2 w-2 rounded-full bg-primary" />
                  <Text className="text-[10px] font-black tracking-[1px] text-primary">COMPLETED</Text>
                </View>
              ) : (
                <View className="flex-row items-center gap-1.5 rounded-control bg-destructive/15 px-2.5 py-1">
                  <LivePulseDot />
                  <Text className="text-[10px] font-black tracking-[1px] text-destructive">LIVE</Text>
                </View>
              )}
              <View>
                <Text className="text-[14px] font-extrabold text-foreground">
                  {match ? `${match.battingTeam} vs ${match.bowlingTeam}` : "Match Centre"}
                </Text>
                <Text className="text-[11px] text-muted-foreground">
                  {match ? `${match.venue} · ${match.overs} overs` : "Connecting to live match…"}
                </Text>
              </View>
            </View>
            {match ? (
              <View className="items-end">
                <Text className="text-[22px] font-black tabular-nums text-primary">
                  {match.runs}/{match.wickets}
                </Text>
                <Text className="text-[11px] font-semibold text-muted-foreground">Target {match.target}</Text>
              </View>
            ) : null}
          </View>
        </LinearGradient>

        {/* 2. Fan Zone Title + Online Fan Count + WS Status */}
        <View className="mb-4 flex-row flex-wrap items-center justify-between gap-3">
          <View>
            <Text className="text-[26px] font-black tracking-tight text-foreground">Fan Zone</Text>
            <Text className="text-[13px] text-muted-foreground">Real-time stadium stands · AI moderated</Text>
          </View>
          <View className="flex-row items-center gap-2">
            <View className="flex-row items-center gap-1.5 rounded-control border border-primary/30 bg-primary/10 px-3 py-1.5">
              <View className="h-2 w-2 rounded-full bg-primary" />
              <Text className="text-[12px] font-extrabold tabular-nums text-primary">
                {onlineFans} {onlineFans === 1 ? "fan" : "fans"} online
              </Text>
            </View>
            <DemoFlag active={connected}>
              {connected ? "WS CONNECTED" : reconnecting ? "RECONNECTING" : "DISCONNECTED"}
            </DemoFlag>
          </View>
        </View>

        {backendError ? <ConnectionErrorBanner message={backendError} onRetry={refreshAll} /> : null}
        {!connected && !backendError ? (
          <View className="mb-4 flex-row items-center justify-between rounded-card border border-border bg-secondary/70 px-4 py-2.5">
            <Text className="text-[12px] font-semibold text-muted-foreground">
              {reconnecting ? "Reconnecting to live Fan Zone WebSocket…" : "Live WebSocket disconnected."}
            </Text>
            <Pressable accessibilityRole="button" onPress={refreshAll} className="rounded-control bg-card px-3 py-1.5">
              <Text className="text-[11px] font-bold text-primary">Refresh</Text>
            </Pressable>
          </View>
        ) : null}

        <View className={isWide ? "mb-8 flex-row items-start gap-5" : "mb-8 gap-4"}>
          {/* Desktop Broadcast Sidebar */}
          {isWide ? (
            <View style={{ width: 270 }} className="gap-3">
              <View className="rounded-hero border border-border bg-card/90 p-4">
                <Text className="mb-2 text-[11px] font-bold tracking-[1px] text-primary">COMMUNITY PULSE</Text>
                <Text className="text-[13px] leading-5 text-muted-foreground">
                  Chat live with fans during every ball. Messages are persisted in MySQL and screened by AI moderation.
                </Text>
                <View className="mt-3 gap-2 border-t border-border pt-3">
                  <View className="flex-row items-center justify-between">
                    <Text className="text-[12px] text-muted-foreground">Rate limit</Text>
                    <Text className="text-[12px] font-bold text-foreground">5 msgs / 10s</Text>
                  </View>
                  <View className="flex-row items-center justify-between">
                    <Text className="text-[12px] text-muted-foreground">Moderation</Text>
                    <Text className="text-[12px] font-bold text-primary">AI Guard (422)</Text>
                  </View>
                </View>
              </View>
              {muted.length > 0 ? (
                <Pressable
                  accessibilityRole="button"
                  onPress={() => setMuted([])}
                  className="rounded-control border border-border bg-secondary px-3 py-2.5"
                >
                  <Text className="text-center text-[12px] font-semibold text-foreground">
                    Unmute {muted.length} {muted.length === 1 ? "fan" : "fans"}
                  </Text>
                </Pressable>
              ) : null}
            </View>
          ) : null}

          {/* 3. Main Glass Chat Panel + Composer */}
          <View style={{ flex: 1 }}>
            {!user ? (
              <Pressable
                accessibilityRole="button"
                onPress={() => router.push("/profile")}
                className="mb-4 min-h-[48px] flex-row items-center justify-center gap-2 rounded-control border border-primary/40 bg-primary/10 active:opacity-70"
              >
                <AppIcon symbol="person.crop.circle.badge.plus" size={18} color={Lime} />
                <Text className="text-[14px] font-bold text-primary">Sign in to join the live Fan Zone</Text>
              </Pressable>
            ) : null}

            {/* 4. Modern Message Composer */}
            <View className="mb-3 rounded-hero border border-border bg-card/90 p-3">
              <View className="flex-row items-center gap-2 rounded-control bg-input px-3">
                <TextInput
                  value={draft}
                  onChangeText={setDraft}
                  onSubmitEditing={send}
                  returnKeyType="send"
                  maxLength={300}
                  placeholder={user ? "Cheer, react, or call the next over…" : "Sign in to chat…"}
                  placeholderTextColor={colors.mutedForeground}
                  className="min-h-[48px] flex-1 text-[14px] text-foreground"
                />
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Send message"
                  onPress={send}
                  disabled={sending}
                  className="min-h-[40px] min-w-[40px] items-center justify-center rounded-control bg-primary active:opacity-70"
                >
                  {sending ? (
                    <ActivityIndicator size="small" color={colors.primaryForeground} />
                  ) : (
                    <AppIcon symbol="paperplane.fill" size={16} color={colors.primaryForeground} />
                  )}
                </Pressable>
              </View>
              <View className="mt-2 flex-row items-center justify-between px-1">
                <Text className="text-[11px] text-muted-foreground">
                  {user ? `Posting as ${user.displayName}` : "Read-only mode"}
                </Text>
                <Text className="text-[11px] tabular-nums text-muted-foreground">{draft.length}/300</Text>
              </View>
            </View>

            {chatFeedback ? (
              <View className="mb-3 rounded-card border border-destructive/40 bg-destructive/10 px-4 py-3">
                <Text className="text-[13px] font-semibold text-destructive">{chatFeedback}</Text>
              </View>
            ) : null}

            {/* Chat Stream */}
            <LinearGradient
              colors={["#0e1b29", "#08101a"]}
              start={{ x: 0, y: 0 }}
              end={{ x: 0, y: 1 }}
              style={{ borderRadius: 20, padding: 14 }}
              className="border border-border"
            >
              {loading && shownMessages.length === 0 ? (
                <View className="gap-3">
                  <SkeletonCard height={78} />
                  <SkeletonCard height={78} />
                </View>
              ) : shownMessages.length === 0 ? (
                <EmptyStateCard title="The stands are quiet" detail="Be the first fan to post a live reaction!" />
              ) : (
                <View className="gap-3.5">
                  {shownMessages.map((message) => {
                    const isMine = Boolean(
                      user &&
                        ((message.userId !== undefined && message.userId === user.id) ||
                          message.name === user.displayName),
                    );
                    const initials =
                      message.initials ??
                      message.name
                        .split(" ")
                        .map((part) => part[0])
                        .join("")
                        .slice(0, 2)
                        .toUpperCase();

                    return (
                      <View
                        key={message.id}
                        style={{
                          alignSelf: isMine ? "flex-end" : "flex-start",
                          maxWidth: "88%",
                        }}
                        className={`flex-row items-end gap-2.5 ${isMine ? "flex-row-reverse" : ""}`}
                      >
                        <View
                          className={`h-8 w-8 items-center justify-center rounded-full border ${isMine ? "border-primary bg-primary" : "border-border bg-secondary"}`}
                        >
                          <Text
                            className={`text-[11px] font-extrabold ${isMine ? "text-primary-foreground" : "text-primary"}`}
                          >
                            {initials}
                          </Text>
                        </View>

                        <View
                          style={{
                            borderRadius: 18,
                            borderTopRightRadius: isMine ? 4 : 18,
                            borderTopLeftRadius: isMine ? 18 : 4,
                          }}
                          className={`border px-3.5 py-2.5 ${isMine ? "border-primary/45 bg-primary/15" : "border-border bg-card/90"}`}
                        >
                          <View className="mb-1 flex-row items-center justify-between gap-3">
                            <Text className={`text-[12px] font-extrabold ${isMine ? "text-primary" : "text-foreground"}`}>
                              {isMine ? `${message.name} (You)` : message.name}
                            </Text>
                            <Text className="text-[10px] tabular-nums text-muted-foreground">{message.time}</Text>
                          </View>

                          <Text className="text-[14px] leading-[20px] text-foreground">{message.message}</Text>

                          <View className="mt-2.5 flex-row flex-wrap items-center justify-between gap-2">
                            <View className="flex-row items-center gap-1.5">
                              {REACTIONS.map((r) => {
                                const count = message.reactions?.[r.key] ?? 0;
                                return (
                                  <Pressable
                                    key={r.key}
                                    accessibilityRole="button"
                                    accessibilityLabel={`React with ${r.key}`}
                                    onPress={() => handleReact(message.id, r.key)}
                                    className="flex-row items-center gap-1 rounded-full border border-border bg-secondary/80 px-2 py-0.5 active:opacity-70"
                                  >
                                    <Text className="text-[11px]">{r.emoji}</Text>
                                    {count > 0 ? (
                                      <Text className="text-[10px] font-bold tabular-nums text-foreground">{count}</Text>
                                    ) : null}
                                  </Pressable>
                                );
                              })}
                            </View>
                            {!isMine ? (
                              <Pressable
                                accessibilityRole="button"
                                accessibilityLabel={`Mute ${message.name}`}
                                onPress={() => {
                                  setMuted((names) => (names.includes(message.name) ? names : [...names, message.name]));
                                  toast.show({ message: `Muted ${message.name}` });
                                }}
                                className="px-1.5 py-0.5 active:opacity-70"
                              >
                                <Text className="text-[10px] font-semibold text-muted-foreground">Mute</Text>
                              </Pressable>
                            ) : null}
                          </View>
                        </View>
                      </View>
                    );
                  })}
                </View>
              )}
            </LinearGradient>
          </View>
        </View>
      </ScreenScroll>
    </KeyboardAvoidingView>
  );
}
