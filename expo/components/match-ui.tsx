import { useEffect, useRef, type ReactNode } from "react";
import { Animated, Platform, Pressable, ScrollView, Text, useWindowDimensions, View } from "react-native";
import { SymbolView, type SFSymbol } from "expo-symbols";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { useTabBarClearance } from "@/components/floating-tab-bar";
import { symbolProps } from "@/lib/symbols";
import { useThemeColors } from "@/lib/theme";

export function ScreenScroll({ children }: { children: ReactNode }) {
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const tabClearance = useTabBarClearance();
  const paddingTop = Platform.OS === "ios" ? 16 : insets.top + 16;
  const paddingBottom = Platform.OS === "web" ? tabClearance + 36 : 36;
  const paddingHorizontal = width >= 1024 ? 32 : width >= 640 ? 24 : 16;

  return (
    <ScrollView
      className="flex-1 bg-background"
      style={Platform.OS === "web" ? ({ width: "100%", minHeight: "100vh" } as object) : undefined}
      contentContainerStyle={{
        width: "100%",
        flexGrow: 1,
        paddingTop,
        paddingHorizontal,
        paddingBottom,
      }}
      showsVerticalScrollIndicator={false}
      keyboardShouldPersistTaps="handled"
    >
      <View style={{ width: "100%", flex: 1 }}>{children}</View>
    </ScrollView>
  );
}

export function AppIcon({ symbol, size = 20, color }: { symbol: SFSymbol; size?: number; color?: string }) {
  const colors = useThemeColors();
  return <SymbolView {...symbolProps(symbol)} size={size} tintColor={color ?? colors.foreground} />;
}

export function ScreenTitle({ title, detail }: { title: string; detail?: string }) {
  return (
    <View className="mb-6 gap-1">
      <Text className="text-[28px] font-extrabold tracking-tight text-foreground">{title}</Text>
      {detail ? <Text className="text-[15px] leading-5 text-muted-foreground">{detail}</Text> : null}
    </View>
  );
}

export function SectionTitle({ title, trailing }: { title: string; trailing?: ReactNode }) {
  return (
    <View className="mb-3 flex-row items-center justify-between">
      <Text className="text-[17px] font-bold tracking-tight text-foreground">{title}</Text>
      {trailing}
    </View>
  );
}

export function DemoFlag({ children = "LIVE", active = false }: { children?: string; active?: boolean }) {
  return (
    <View className={`min-h-[28px] flex-row items-center gap-1.5 self-start rounded-control px-2.5 ${active ? "bg-primary/15" : "bg-secondary"}`}>
      <View className={`h-1.5 w-1.5 rounded-full ${active ? "bg-primary" : "bg-muted-foreground"}`} />
      <Text className={`text-[11px] font-bold tracking-[1.1px] ${active ? "text-primary" : "text-secondary-foreground"}`}>{children}</Text>
    </View>
  );
}

export function LivePulseDot() {
  const opacity = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    const anim = Animated.loop(
      Animated.sequence([
        Animated.timing(opacity, { toValue: 0.25, duration: 750, useNativeDriver: true }),
        Animated.timing(opacity, { toValue: 1, duration: 750, useNativeDriver: true }),
      ]),
    );
    anim.start();
    return () => anim.stop();
  }, [opacity]);

  return <Animated.View style={{ opacity }} className="h-2 w-2 rounded-full bg-destructive" />;
}

export function SkeletonCard({ height = 120 }: { height?: number }) {
  return <View style={{ height }} className="mb-4 w-full rounded-hero bg-card/80 opacity-60" />;
}

export function ConnectionErrorBanner({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <View className="mb-5 flex-row items-center justify-between gap-3 rounded-card border border-destructive/40 bg-destructive/10 px-4 py-3">
      <View className="flex-1">
        <Text className="text-[13px] font-bold text-destructive">Connection issue</Text>
        <Text className="mt-0.5 text-[12px] text-foreground/80">{message}</Text>
      </View>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Retry backend connection"
        onPress={onRetry}
        className="min-h-[40px] justify-center rounded-control bg-destructive px-3 active:opacity-80"
      >
        <Text className="text-[12px] font-bold text-destructive-foreground">Retry</Text>
      </Pressable>
    </View>
  );
}

export function EmptyStateCard({ title, detail }: { title: string; detail: string }) {
  return (
    <View className="items-center rounded-card border border-border bg-card px-5 py-7">
      <Text className="text-[15px] font-bold text-foreground">{title}</Text>
      <Text className="mt-1 text-center text-[13px] leading-5 text-muted-foreground">{detail}</Text>
    </View>
  );
}

export function QuietButton({
  label,
  onPress,
  symbol,
}: {
  label: string;
  onPress: () => void;
  symbol?: SFSymbol;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      className="min-h-[44px] flex-row items-center justify-center gap-2 rounded-control bg-secondary px-4 active:opacity-70"
    >
      {symbol ? <AppIcon symbol={symbol} size={17} /> : null}
      <Text className="text-[14px] font-semibold text-secondary-foreground">{label}</Text>
    </Pressable>
  );
}

export function PrimaryButton({
  label,
  onPress,
  symbol,
  disabled = false,
}: {
  label: string;
  onPress: () => void;
  symbol?: SFSymbol;
  disabled?: boolean;
}) {
  const colors = useThemeColors();
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      className="min-h-[52px] flex-row items-center justify-center gap-2 rounded-control bg-primary px-4 active:opacity-80 disabled:opacity-50"
    >
      {symbol ? <AppIcon symbol={symbol} size={18} color={colors.primaryForeground} /> : null}
      <Text className="text-[15px] font-bold text-primary-foreground">{label}</Text>
    </Pressable>
  );
}
