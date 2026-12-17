import { useMutation } from "@tanstack/react-query";

import type {
  UpdateProfileRequest,
  UpdateProfileResponse,
} from "./types";

export default function useUpdateProfile() {
  return useMutation({
    mutationKey: ["updateProfile"],
    mutationFn: updateProfile,
  });
}

async function updateProfile(
  profileData: UpdateProfileRequest,
): Promise<UpdateProfileResponse> {
  const token = localStorage.getItem("token");

  if (!token) {
    throw new Error("Authentication token is missing");
  }

  const response = await fetch("http://localhost:3000/api/v1/users", {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(profileData),
  });

  if (!response.ok) {
    throw new Error(`Unable to update profile (${response.status})`);
  }

  return (await response.json()) as UpdateProfileResponse;
}
