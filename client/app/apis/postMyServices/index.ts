import { useMutation } from "@tanstack/react-query";

import type { SaveMyServiceVariables } from "./types";

export default function useSaveMyService() {
  return useMutation({
    mutationKey: ["saveMyService"],
    mutationFn: saveMyService,
  });
}

async function saveMyService({ ...serviceData }: SaveMyServiceVariables) {
  const token = localStorage.getItem("token");

  if (!token) {
    throw new Error("Authentication token is missing");
  }

  const serviceUrl = "http://localhost:3000/api/v1/service";
  const formData = new FormData();
  for (const locationId of serviceData.locationsIds) {
    formData.append("locationsIds", locationId);
  }
  formData.append("typeOfServiceId", serviceData.typeOfServiceId);
  formData.append("description", serviceData.description);
  formData.append("price", String(serviceData.price));
  formData.append("address", serviceData.address);
  for (const file of serviceData.files) {
    formData.append("files", file);
  }

  const response = await fetch(serviceUrl, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
    },
    body: formData,
  });

  if (!response.ok) {
    throw new Error(`Unable to save service (${response.status})`);
  }
}
