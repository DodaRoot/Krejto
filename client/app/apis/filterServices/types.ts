export interface FilterService {
  address: string | null;
  description: string;
  getLocationsResponses: {
    id: string;
    location: string;
  }[];
  getTypeOfServiceResponse: {
    serviceName: string;
    serviceDescription: string;
  };
  getUserResponse: {
    id: string;
    fullName: string;
    email: string;
    phoneNumber: string | null;
    createdAt: string;
  };
  id: string;
  imageUrls?: string[];
  price: number;
  serviceReviews: unknown[];
}

export interface filterServicesData {
  content: FilterService[];
  empty: boolean;
  first: boolean;
  last: boolean;
  number: number;
  numberOfElements: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
