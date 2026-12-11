export interface PatchMyServiceData {
  locationsIds: string[];
  typeOfServiceId: string;
  description: string;
  price: number;
  address: string;
  files?: File[];
}

export interface PatchMyServiceVariables extends PatchMyServiceData {
  id: string;
}
