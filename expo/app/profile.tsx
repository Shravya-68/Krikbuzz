import { useState } from "react";
import { ActivityIndicator, Pressable, Text, TextInput, View } from "react-native";
import { router } from "expo-router";

import { AppIcon, DemoFlag, PrimaryButton, QuietButton, ScreenScroll, ScreenTitle, SectionTitle } from "@/components/match-ui";
import { useToast } from "@/components/ui/Toast";
import { useKrikbuzz } from "@/lib/krikbuzz-live";
import { useThemeColors } from "@/lib/theme";

export default function ProfileScreen() {
  const colors = useThemeColors();
  const toast = useToast();
  const { user, authLoading, connected, signIn, signup, signOut } = useKrikbuzz();

  const [mode, setMode] = useState<"login" | "signup">("login");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [username, setUsername] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async () => {
    setFormError(null);
    if (!email.trim() || !email.includes("@")) {
      setFormError("Please enter a valid email address.");
      return;
    }
    if (password.length < 6) {
      setFormError("Password must be at least 6 characters.");
      return;
    }
    if (mode === "signup" && (username.trim().length < 3 || !displayName.trim())) {
      setFormError("Display name and username (min 3 characters) are required.");
      return;
    }

    setSubmitting(true);
    try {
      if (mode === "login") {
        await signIn(email.trim(), password);
        toast.show({ message: "Signed in to Krikbuzz Live" });
      } else {
        await signup({
          username: username.trim(),
          displayName: displayName.trim(),
          email: email.trim(),
          password,
        });
        toast.show({ message: "Account created!" });
      }
    } catch (err) {
      setFormError(err instanceof Error ? err.message : "Authentication failed.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <ScreenScroll>
      <View className="mb-4 flex-row items-center justify-between">
        <Pressable
          accessibilityRole="button"
          onPress={() => (router.canGoBack() ? router.back() : router.replace("/(tabs)/matches"))}
          className="min-h-[44px] flex-row items-center gap-2 rounded-control border border-border bg-card px-3 active:opacity-70"
        >
          <AppIcon symbol="chevron.left" size={16} />
          <Text className="text-[14px] font-semibold text-foreground">Back</Text>
        </Pressable>
        <DemoFlag active={connected}>{connected ? "WS LIVE" : "OFFLINE"}</DemoFlag>
      </View>

      <ScreenTitle title="Fan Account" detail="Sync your over predictions, leaderboard rank, and Fan Zone chat." />

      {authLoading ? (
        <View className="py-10 items-center">
          <ActivityIndicator color={colors.primary} />
        </View>
      ) : user ? (
        <View className="gap-5">
          <View className="rounded-hero border border-border bg-card p-5">
            <View className="mb-4 flex-row items-center gap-3">
              <View className="h-12 w-12 items-center justify-center rounded-full bg-primary">
                <Text className="text-[16px] font-extrabold text-primary-foreground">
                  {user.displayName.slice(0, 2).toUpperCase()}
                </Text>
              </View>
              <View className="flex-1">
                <View className="flex-row items-center gap-2">
                  <Text className="text-[18px] font-bold text-foreground">{user.displayName}</Text>
                  <View className="rounded-control bg-primary/15 px-2 py-0.5">
                    <Text className="text-[10px] font-extrabold text-primary">{user.role ?? "FAN"}</Text>
                  </View>
                </View>
                <Text className="text-[13px] text-muted-foreground">@{user.username} · {user.email}</Text>
              </View>
            </View>
            <View className="flex-row gap-3">
              <View className="flex-1 rounded-card bg-secondary p-4">
                <Text className="text-[11px] font-bold text-muted-foreground">POINTS</Text>
                <Text className="mt-1 text-[26px] font-black tabular-nums text-primary">{user.points}</Text>
              </View>
              <View className="flex-1 rounded-card bg-secondary p-4">
                <Text className="text-[11px] font-bold text-muted-foreground">EXACT CALLS</Text>
                <Text className="mt-1 text-[26px] font-black tabular-nums text-foreground">{user.correctCalls}</Text>
              </View>
            </View>
          </View>

          <QuietButton
            label="Sign out"
            symbol="rectangle.portrait.and.arrow.right"
            onPress={async () => {
              await signOut();
              toast.show({ message: "Signed out" });
            }}
          />
        </View>
      ) : (
        <View className="rounded-hero border border-border bg-card p-5">
          <View className="mb-5 flex-row gap-2">
            <Pressable
              accessibilityRole="button"
              onPress={() => {
                setMode("login");
                setFormError(null);
              }}
              className={`min-h-[44px] flex-1 items-center justify-center rounded-control ${mode === "login" ? "bg-primary" : "bg-secondary"}`}
            >
              <Text className={`text-[14px] font-bold ${mode === "login" ? "text-primary-foreground" : "text-secondary-foreground"}`}>
                Sign in
              </Text>
            </Pressable>
            <Pressable
              accessibilityRole="button"
              onPress={() => {
                setMode("signup");
                setFormError(null);
              }}
              className={`min-h-[44px] flex-1 items-center justify-center rounded-control ${mode === "signup" ? "bg-primary" : "bg-secondary"}`}
            >
              <Text className={`text-[14px] font-bold ${mode === "signup" ? "text-primary-foreground" : "text-secondary-foreground"}`}>
                Sign up
              </Text>
            </Pressable>
          </View>

          {formError ? (
            <View className="mb-4 rounded-control border border-destructive/40 bg-destructive/10 px-3.5 py-2.5">
              <Text className="text-[13px] font-semibold text-destructive">{formError}</Text>
            </View>
          ) : null}

          <View className="gap-3">
            {mode === "signup" ? (
              <>
                <TextInput
                  value={displayName}
                  onChangeText={setDisplayName}
                  placeholder="Display name (e.g. Aarav Nair)"
                  placeholderTextColor={colors.mutedForeground}
                  className="min-h-[50px] rounded-control bg-input px-4 text-[15px] text-foreground"
                />
                <TextInput
                  value={username}
                  onChangeText={setUsername}
                  autoCapitalize="none"
                  placeholder="Username (e.g. aarav_cricket)"
                  placeholderTextColor={colors.mutedForeground}
                  className="min-h-[50px] rounded-control bg-input px-4 text-[15px] text-foreground"
                />
              </>
            ) : null}
            <TextInput
              value={email}
              onChangeText={setEmail}
              autoCapitalize="none"
              keyboardType="email-address"
              placeholder="Email address"
              placeholderTextColor={colors.mutedForeground}
              className="min-h-[50px] rounded-control bg-input px-4 text-[15px] text-foreground"
            />
            <TextInput
              value={password}
              onChangeText={setPassword}
              secureTextEntry
              placeholder="Password (min 6 characters)"
              placeholderTextColor={colors.mutedForeground}
              className="min-h-[50px] rounded-control bg-input px-4 text-[15px] text-foreground"
            />
            <View className="mt-2">
              <PrimaryButton
                label={submitting ? "Please wait…" : mode === "login" ? "Sign in" : "Create account"}
                disabled={submitting}
                onPress={handleSubmit}
              />
            </View>
          </View>

          <View className="mt-5 rounded-control bg-secondary p-3.5">
            <SectionTitle
              title="Demo fan account"
              trailing={
                <Pressable
                  accessibilityRole="button"
                  onPress={() => {
                    setMode("login");
                    setEmail("fan@krikbuzz.live");
                    setPassword("krikbuzz123");
                    setFormError(null);
                  }}
                  className="rounded-control bg-primary/15 px-2.5 py-1"
                >
                  <Text className="text-[11px] font-bold text-primary">Auto-fill</Text>
                </Pressable>
              }
            />
            <Text className="text-[12px] leading-[18px] text-secondary-foreground">
              Email: fan@krikbuzz.live · Password: krikbuzz123
            </Text>
          </View>
        </View>
      )}
    </ScreenScroll>
  );
}
