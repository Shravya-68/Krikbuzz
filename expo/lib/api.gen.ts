// lovable-skill: expo-backend-api@14. Generated from src/routes/api/public/ by `bun run gen:api`; do not edit.
import { api, setTokenProvider } from "./lovable-api";
import { getAccessToken } from "./api-auth";

export { ApiError } from "./lovable-api";

setTokenProvider(getAccessToken);

export interface DeleteMyAccountOutput {
  deleted: boolean;
}
export function deleteMyAccount(): Promise<DeleteMyAccountOutput> {
  return api.post<DeleteMyAccountOutput>(`/api/public/account/delete`);
}

export interface GetMyProfileOutput {
  id: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
}
export function getMyProfile(): Promise<GetMyProfileOutput> {
  return api.get<GetMyProfileOutput>(`/api/public/profile`);
}

export interface UpdateMyProfileInput {
  username: string;
  displayName: string;
}
export interface UpdateMyProfileOutput {
  id: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
}
export function updateMyProfile(input: UpdateMyProfileInput): Promise<UpdateMyProfileOutput> {
  return api.patch<UpdateMyProfileOutput>(`/api/public/profile`, input);
}
