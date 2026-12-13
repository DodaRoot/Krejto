import i18next from "i18next";
import { beforeAll, describe, expect, it } from "vitest";

import { hasSupportedImageSignature } from "../routes/MyServicePage/imageValidation";
import { validateServiceForm } from "../routes/MyServicePage/validation";

let translate: ReturnType<typeof i18next.getFixedT>;

beforeAll(async () => {
  const instance = i18next.createInstance();
  await instance.init({ lng: "en", resources: { en: { translation: {} } } });
  translate = instance.getFixedT("en");
});

describe("Service form validation", () => {
  it("accepts complete service details", () => {
    expect(
      validateServiceForm(
        {
          serviceTypeId: "service-1",
          price: "25",
          description: "Professional cleaning",
          locationIds: ["location-1"],
        },
        translate,
      ),
    ).toEqual({});
  });

  it("reports missing and invalid service details", () => {
    expect(
      validateServiceForm(
        {
          price: "-1",
          description: " ",
          locationIds: [],
        },
        translate,
      ),
    ).toEqual({
      serviceType: "Type of service is required.",
      price: "Enter a valid non-negative price.",
      description: "Description is required.",
      locations: "Select at least one location.",
    });
  });

  describe("Service image format validation", () => {
    it("accepts files with PNG and JPEG signatures", async () => {
      const png = new File(
        [new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])],
        "photo.png",
        { type: "image/png" },
      );
      const jpeg = new File(
        [new Uint8Array([0xff, 0xd8, 0xff])],
        "photo.jpg",
        { type: "image/jpeg" },
      );

      await expect(hasSupportedImageSignature(png)).resolves.toBe(true);
      await expect(hasSupportedImageSignature(jpeg)).resolves.toBe(true);
    });

    it("rejects WebP bytes even when named and typed as PNG", async () => {
      const webp = new File(
        [new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50])],
        "bakery.png",
        { type: "image/png" },
      );

      await expect(hasSupportedImageSignature(webp)).resolves.toBe(false);
    });
  });
});
