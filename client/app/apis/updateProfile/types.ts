export interface UpdateProfileRequest {
  fullName: string;
  email: string;
  phoneNumber: string | null;
  password?: string;
}

export interface UpdateProfileResponse {
  id: string;
  fullName: string;
  email: string;
  phoneNumber: string | null;
}
