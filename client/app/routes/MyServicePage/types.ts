export type ServiceFormValues = {
  serviceTypeId?: string;
  price: string;
  description: string;
  locationIds: string[];
  photoCount?: number;
};

export type ServiceFormErrorKey =
  "serviceType" | "price" | "description" | "locations" | "photos";

export type ServiceFormErrors = Partial<Record<ServiceFormErrorKey, string>>;
