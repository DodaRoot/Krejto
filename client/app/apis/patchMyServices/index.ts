import { useMutation } from "@tanstack/react-query";

import type { PatchMyServiceVariables } from "./types";

export default function patchMyServices() {
  return useMutation({
    mutationKey: ["patchMyServices"],
    mutationFn: patchMyServiceFunction,
  });
}

async function patchMyServiceFunction({
  id,
  ...serviceData
}: PatchMyServiceVariables): Promise<void> {
  const token = localStorage.getItem("token");

  if (!token) {
    throw new Error("Authentication token is missing");
  }

  const formData = new FormData();
  for (const locationId of serviceData.locationsIds) {
    formData.append("locationsIds", locationId);
  }
  formData.append("typeOfServiceId", serviceData.typeOfServiceId);
  formData.append("description", serviceData.description);
  formData.append("price", String(serviceData.price));
  formData.append("address", serviceData.address);
  for (const file of serviceData.files ?? []) {
    formData.append("files", file);
  }

  const response = await fetch(
    `http://localhost:3000/api/v1/service/${encodeURIComponent(id)}`,
    {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${token}`,
      },
      body: formData,
    },
  );

  if (!response.ok) {
    throw new Error(`Unable to update service (${response.status})`);
  }
}
