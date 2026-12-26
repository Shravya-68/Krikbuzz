import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod/v4";

import { apiGet, apiHandlers, apiPatch } from "@/lib/api-route";

const Profile = z.object({
  id: z.uuid(),
  username: z.string(),
  displayName: z.string(),
  avatarUrl: z.string().nullable(),
});

const profileColumns = "id, username, display_name, avatar_url";

export const Route = createFileRoute("/api/public/profile")({
  server: {
    handlers: apiHandlers(
      apiGet({
        name: "getMyProfile",
        output: Profile,
        handler: async ({ supabase, userId }) => {
          const { data, error } = await supabase.from("profiles").select(profileColumns).eq("id", userId).single();
          if (error) throw error;
          return {
            id: data.id,
            username: data.username,
            displayName: data.display_name,
            avatarUrl: data.avatar_url,
          };
        },
      }),
      apiPatch({
        name: "updateMyProfile",
        input: z.object({
          username: z.string().trim().toLowerCase().regex(/^[a-z0-9_]{3,24}$/),
          displayName: z.string().trim().min(1).max(64),
        }),
        output: Profile,
        handler: async ({ input, supabase, userId }) => {
          const { data, error } = await supabase
            .from("profiles")
            .update({ username: input.username, display_name: input.displayName })
            .eq("id", userId)
            .select(profileColumns)
            .single();
          if (error) throw error;
          return {
            id: data.id,
            username: data.username,
            displayName: data.display_name,
            avatarUrl: data.avatar_url,
          };
        },
      }),
    ),
  },
});