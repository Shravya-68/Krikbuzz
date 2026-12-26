import { NativeTabs } from "expo-router/native-tabs";

import { usePlatformTabsOptions } from "@/components/native";
import { appTabs, tabAccent, tabAccentTint } from "@/lib/tabs";

export default function TabLayout() {
  const platformOptions = usePlatformTabsOptions();
  return (
    <NativeTabs
      {...platformOptions}
      tintColor={tabAccent}
      indicatorColor={tabAccentTint}
      labelVisibilityMode="labeled"
    >
      {appTabs.map((tab) => (
        <NativeTabs.Trigger key={tab.name} name={tab.name}>
          <NativeTabs.Trigger.Icon sf={tab.sf} md={tab.md} />
          <NativeTabs.Trigger.Label>{tab.title}</NativeTabs.Trigger.Label>
        </NativeTabs.Trigger>
      ))}
    </NativeTabs>
  );
}