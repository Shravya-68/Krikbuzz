import type { AndroidSymbol, SFSymbol } from "expo-symbols";

import { palette } from "@/lib/theme";

export const appTabs = [
  { name: "matches", title: "Match", sf: "bolt.fill", md: "bolt" },
  { name: "intel", title: "Intel", sf: "sparkles", md: "auto_awesome" },
  { name: "picks", title: "Picks", sf: "scope", md: "my_location" },
  { name: "fan-zone", title: "Fan Zone", sf: "message", md: "chat_bubble" },
] satisfies { name: string; title: string; sf: SFSymbol; md: AndroidSymbol }[];

export const tabAccent = palette.dark.primary;
export const tabAccentTint = "#26351b";