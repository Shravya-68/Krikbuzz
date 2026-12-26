import { supabase } from "@/integrations/supabase/client";

export async function registerWithProfile({
  email,
  password,
  username,
  displayName,
}: {
  email: string;
  password: string;
  username: string;
  displayName: string;
}): Promise<{ confirmationRequired: boolean }> {
  const { data, error } = await supabase.auth.signUp({
    email: email.trim(),
    password,
    options: { data: { username: username.trim().toLowerCase(), display_name: displayName.trim() } },
  });
  if (error) throw error;
  return { confirmationRequired: data.session === null };
}