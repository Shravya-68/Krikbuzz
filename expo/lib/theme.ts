import { DarkTheme, DefaultTheme, type Theme } from "expo-router";
import { colorScheme, useColorScheme } from "nativewind";
import { type ColorValue, DynamicColorIOS, Platform, StyleSheet } from "react-native";

export { innerRadius, radius } from "./radius";

// Spacing steps in pt; the same names as the Tailwind spacing tokens.
export const space = { inline: 4, stack: 8, item: 12, inset: 16, margin: 20, group: 32, pause: 48, hero: 96 } as const;

// One device pixel: the width of every separator line (`border-hairline`, `h-hairline` in classes).
export const hairline = StyleSheet.hairlineWidth;

// Hex mirror of the RGB channels in global.css — change a token in both places.
export const palette = {
  light: {
    background: "#f1f5f7",
    foreground: "#0c1720",
    card: "#ffffff",
    cardForeground: "#0c1720",
    primary: "#4f7400",
    primaryForeground: "#ffffff",
    secondary: "#e2eaee",
    secondaryForeground: "#101f2b",
    muted: "#e8eef1",
    mutedForeground: "#4b5e6c",
    destructive: "#be3636",
    destructiveForeground: "#ffffff",
    border: "#d7e1e6",
    input: "#e2eaee",
  },
  dark: {
    background: "#07111c",
    foreground: "#f4f8fa",
    card: "#101d2a",
    cardForeground: "#f4f8fa",
    primary: "#caf560",
    primaryForeground: "#111b15",
    secondary: "#192a39",
    secondaryForeground: "#e6edf2",
    muted: "#142433",
    mutedForeground: "#a4b4c0",
    destructive: "#ff706c",
    destructiveForeground: "#1f1114",
    border: "#273949",
    input: "#192a39",
  },
} as const;

export type ColorScheme = keyof typeof palette;
export type ThemeColors = (typeof palette)[ColorScheme];

// NativeWind's store is what `dark:` utilities read, so hook colors and utilities cannot disagree.
export function useAppColorScheme(): ColorScheme {
  return useColorScheme().colorScheme === "dark" ? "dark" : "light";
}

export function useThemeColors(): ThemeColors {
  return palette[useAppColorScheme()];
}

/**
 * A color with a light and a dark value, for style props on every platform (`DynamicColorIOS` throws on Android).
 *
 * iOS swaps it natively when the appearance changes. Android and web return the value for the scheme at the time
 * of the call, so call it while rendering a component that re-renders on a scheme change (one using `useThemeColors`).
 */
export function dynamicColor(light: string, dark: string): ColorValue {
  if (Platform.OS === "ios") return DynamicColorIOS({ light, dark });
  return colorScheme.get() === "dark" ? dark : light;
}

function navigationTheme(scheme: ColorScheme, base: Theme): Theme {
  const colors = palette[scheme];
  return {
    ...base,
    colors: {
      primary: colors.primary,
      background: colors.background,
      card: colors.card,
      text: colors.foreground,
      border: colors.border,
      notification: colors.destructive,
    },
  };
}

export const navigationThemes: Record<ColorScheme, Theme> = {
  light: navigationTheme("light", DefaultTheme),
  dark: navigationTheme("dark", DarkTheme),
};
