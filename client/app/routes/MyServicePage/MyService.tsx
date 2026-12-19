import { useEffect, useRef, useState, type SubmitEvent } from "react";
import { ArrowLeft, ImagePlus, MapPin } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link, useLocation, useNavigate, useParams } from "react-router";

import type { GetMyServicesResponse } from "~/apis/getMyServices/types";
import patchMyServices from "~/apis/patchMyServices";
import useSaveMyService from "~/apis/postMyServices";
import { Button } from "~/components/ui/button";
import {
  Combobox,
  ComboboxContent,
  ComboboxEmpty,
  ComboboxInput,
  ComboboxItem,
  ComboboxList,
} from "~/components/ui/combobox";
import {
  Field,
  FieldError,
  FieldGroup,
  FieldLabel,
  FieldSet,
} from "~/components/ui/field";
import { Input } from "~/components/ui/input";
import { Label } from "~/components/ui/label";
import { Spinner } from "~/components/ui/spinner";
import { Textarea } from "~/components/ui/textarea";
import { useLocationsAndTypesQuery } from "~/hooks/queries/useLocationsAndTypesQuery";

import type {
  ServiceFormErrorKey,
  ServiceFormErrors,
  ServiceFormValues,
} from "./types";
import { hasSupportedImageSignature } from "./imageValidation";
import { validateServiceForm } from "./validation";

const PHOTO_SLOTS = [0, 1, 2] as const;

export default function MyService() {
  const [t] = useTranslation();
  const navigate = useNavigate();
  const { id } = useParams();
  const { state: locationState } = useLocation();
  const service = locationState as Partial<GetMyServicesResponse> | null;
  const { data: options, isLoading } = useLocationsAndTypesQuery();
  const [serviceType, setServiceType] = useState(
    service?.getTypeOfServiceResponse?.serviceName ?? "",
  );
  const createServiceMutation = useSaveMyService();
  const updateServiceMutation = patchMyServices();
  const [photoPreviews, setPhotoPreviews] = useState<(string | undefined)[]>([]);
  const [isValidatingPhotos, setIsValidatingPhotos] = useState(false);
  const submitInProgress = useRef(false);
  const isEditing = Boolean(id);
  const activeMutation = isEditing
    ? updateServiceMutation
    : createServiceMutation;
  const [errors, setErrors] = useState<ServiceFormErrors>({});

  useEffect(() => {
    setServiceType(service?.getTypeOfServiceResponse?.serviceName ?? "");
    setErrors({});
  }, [id, service?.getTypeOfServiceResponse?.serviceName]);

  const handleSubmit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submitInProgress.current || activeMutation.isPending) return;
    submitInProgress.current = true;
    setIsValidatingPhotos(true);
    let mutationStarted = false;

    try {
      const formData = new FormData(event.currentTarget);
      const serviceTypeOption = options?.typeOfServiceDTO.find(
        ({ serviceName }) => serviceName === serviceType,
      );
      const locationIds = formData
        .getAll("locations")
        .filter((value): value is string => typeof value === "string");
      const files = formData
        .getAll("files")
        .filter(
          (value): value is File =>
            value instanceof File && value.size > 0,
        )
        .slice(0, 3);
      const photoCount =
        files.length || (id ? service?.imageUrls?.length ?? 0 : 0);
      const values: ServiceFormValues = {
        serviceTypeId: serviceTypeOption?.id,
        price: String(formData.get("price") ?? ""),
        description: String(formData.get("description") ?? ""),
        locationIds,
        photoCount,
      };
      const nextErrors = validateServiceForm(values, t);
      setErrors(nextErrors);

      if (!serviceTypeOption || Object.keys(nextErrors).length > 0) {
        return;
      }

      let supportedFiles: boolean[];
      try {
        supportedFiles = await Promise.all(
          files.map(hasSupportedImageSignature),
        );
      } catch {
        setErrors((currentErrors) => ({
          ...currentErrors,
          photos: t(
            "Could not read this image. Please try selecting it again.",
          ),
        }));
        return;
      }

      if (supportedFiles.some((supported) => !supported)) {
        setErrors((currentErrors) => ({
          ...currentErrors,
          photos: t(
            "File contents must be PNG or JPEG. Convert this image and select it again.",
          ),
        }));
        return;
      }

      const serviceData = {
        locationsIds: locationIds,
        typeOfServiceId: serviceTypeOption.id,
        description: values.description.trim(),
        price: Number(values.price),
        address: String(formData.get("serviceAddress") ?? "").trim(),
        files,
      };
      const mutationOptions = {
        onSuccess: () => navigate("/profile"),
        onSettled: () => {
          submitInProgress.current = false;
        },
      };

      if (id) {
        updateServiceMutation.mutate({ id, ...serviceData }, mutationOptions);
        mutationStarted = true;
        return;
      }

      createServiceMutation.mutate(serviceData, mutationOptions);
      mutationStarted = true;
    } finally {
      setIsValidatingPhotos(false);
      if (!mutationStarted) submitInProgress.current = false;
    }
  };

  const clearError = (field: ServiceFormErrorKey) => {
    setErrors((currentErrors) => ({ ...currentErrors, [field]: undefined }));
  };

  const handlePhotoChange = async (
    input: HTMLInputElement,
    index: number,
  ) => {
    const file = input.files?.[0];
    if (!file) return;

    const clearPhoto = () => {
      input.value = "";
      setPhotoPreviews((current) => {
        const next = [...current];
        next[index] = undefined;
        return next;
      });
    };

    try {
      const supported = await hasSupportedImageSignature(file);
      if (input.files?.[0] !== file) return;
      if (!supported) {
        clearPhoto();
        setErrors((currentErrors) => ({
          ...currentErrors,
          photos: t(
            "File contents must be PNG or JPEG. Convert this image and select it again.",
          ),
        }));
        return;
      }

      const reader = new FileReader();
      reader.onload = () => {
        if (input.files?.[0] !== file) return;
        setPhotoPreviews((current) => {
          const next = [...current];
          next[index] = String(reader.result);
          return next;
        });
      };
      reader.onerror = () => {
        if (input.files?.[0] !== file) return;
        clearPhoto();
        setErrors((currentErrors) => ({
          ...currentErrors,
          photos: t("Could not read this image. Please try selecting it again."),
        }));
      };
      reader.readAsDataURL(file);
      clearError("photos");
    } catch {
      if (input.files?.[0] !== file) return;
      clearPhoto();
      setErrors((currentErrors) => ({
        ...currentErrors,
        photos: t("Could not read this image. Please try selecting it again."),
      }));
    }
  };

  if (isLoading) {
    return (
      <div className="w-full h-96 flex justify-center items-center">
        <Spinner className="size-10" />
      </div>
    );
  }

  return (
    <div className="mx-auto w-full max-w-4xl space-y-5 p-2 md:p-4">
      <header className="space-y-3">
        <Link
          to="/profile"
          className="inline-flex items-center gap-2 text-sm text-muted-foreground transition-colors hover:text-foreground"
        >
          <ArrowLeft className="size-4" aria-hidden="true" />
          {t("Back to profile")}
        </Link>
        <div>
          <h1 className="text-2xl font-semibold">
            {isEditing ? t("Edit service") : t("Add a service")}
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            {t("Share the details of the service you offer.")}
          </p>
        </div>
      </header>

      <form
        key={id ?? "new"}
        onSubmit={handleSubmit}
        noValidate
        className="space-y-7 rounded-lg bg-background p-5 shadow md:p-7"
      >
        <FieldSet>
          <FieldGroup className="gap-6">
            <section className="space-y-3">
              <div>
                <h2 className="text-base font-medium">{t("Photos")}</h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  {t("Add up to 3 photos of your service.")}
                </p>
              </div>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                {PHOTO_SLOTS.map((index) => (
                  <Label
                    key={index}
                    htmlFor={`service-photo-${index}`}
                    className="relative flex aspect-4/3 cursor-pointer flex-col items-center justify-center gap-2 rounded-md border-2 border-dashed border-muted-foreground/30 bg-muted/30 text-center transition-colors hover:border-muted-foreground/60 hover:bg-muted/50"
                  >
                    <Input
                      id={`service-photo-${index}`}
                      name="files"
                      type="file"
                      accept="image/png,image/jpeg"
                      className="sr-only"
                      onChange={(event) => {
                        void handlePhotoChange(event.currentTarget, index);
                      }}
                    />
                    {photoPreviews[index] ? (
                      <img
                        src={photoPreviews[index]}
                        alt={t("Selected photo {{number}}", { number: index + 1 })}
                        className="absolute inset-0 h-full w-full rounded-md object-cover"
                        decoding="async"
                      />
                    ) : !photoPreviews[index] && service?.imageUrls?.[index] ? (
                      <img
                        src={service.imageUrls[index]}
                        alt={t("Existing photo {{number}}", { number: index + 1 })}
                        className="absolute inset-0 h-full w-full rounded-md object-cover"
                        loading="lazy"
                        decoding="async"
                        fetchPriority="low"
                      />
                    ) : (
                    <ImagePlus
                      className="size-6 text-muted-foreground"
                      aria-hidden="true"
                    />
                    )}
                    <span className="text-sm font-medium">
                      {t("Add photo")}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {t("Photo {{number}}", { number: index + 1 })}
                    </span>
                  </Label>
                ))}
              </div>
              <FieldError>{errors.photos}</FieldError>
            </section>

            <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
              <Field>
                <FieldLabel htmlFor="service-type">
                  {t("Type of service")}
                </FieldLabel>
                {options?.typeOfServiceDTO.length ? (
                  <Combobox
                    items={options.typeOfServiceDTO.map(
                      ({ serviceName }) => serviceName,
                    )}
                    value={serviceType || null}
                    onValueChange={(value) => {
                      setServiceType(value ?? "");
                      clearError("serviceType");
                    }}
                  >
                    <ComboboxInput
                      id="service-type"
                      placeholder={t("Select a service type")}
                      className="w-full"
                      aria-invalid={Boolean(errors.serviceType)}
                    />
                    <ComboboxContent>
                      <ComboboxEmpty>
                        {t("No service types found")}
                      </ComboboxEmpty>
                      <ComboboxList>
                        {(serviceName) => (
                          <ComboboxItem key={serviceName} value={serviceName}>
                            {serviceName}
                          </ComboboxItem>
                        )}
                      </ComboboxList>
                    </ComboboxContent>
                  </Combobox>
                ) : (
                  <p className="text-sm text-muted-foreground">
                    {t("No service types found")}
                  </p>
                )}
                <FieldError>{errors.serviceType}</FieldError>
              </Field>

              <Field>
                <FieldLabel htmlFor="service-price">{t("Price")}</FieldLabel>
                <div className="relative">
                  <Input
                    id="service-price"
                    name="price"
                    type="number"
                    min="0"
                    step="1"
                    defaultValue={service?.price}
                    placeholder="00"
                    className="pr-10"
                    onChange={() => clearError("price")}
                    aria-invalid={Boolean(errors.price)}
                  />
                  <span className="pointer-events-none absolute inset-y-0 right-3 flex items-center text-sm text-muted-foreground">
                    €
                  </span>
                </div>
                <FieldError>{errors.price}</FieldError>
              </Field>
            </div>

            <Field>
              <FieldLabel htmlFor="service-description">
                {t("Description")}
              </FieldLabel>
              <Textarea
                id="service-description"
                name="description"
                defaultValue={service?.description}
                placeholder={t("Describe the service you offer")}
                className="min-h-32 resize-y"
                onChange={() => clearError("description")}
                aria-invalid={Boolean(errors.description)}
              />
              <FieldError>{errors.description}</FieldError>
            </Field>

            <Field>
              <FieldLabel>{t("Locations")}</FieldLabel>
              <div className="max-h-52 overflow-y-auto rounded-md border border-input p-3">
                {options?.locationDTO.length ? (
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                    {options.locationDTO.map(({ id: locationId, location }) => (
                      <Label
                        key={locationId}
                        htmlFor={`service-location-${locationId}`}
                        className="flex cursor-pointer items-center gap-2 rounded-sm px-2 py-1.5 text-sm hover:bg-muted"
                      >
                        <input
                          id={`service-location-${locationId}`}
                          type="checkbox"
                          name="locations"
                          value={locationId}
                          defaultChecked={service?.getLocationsResponses?.some(
                            ({ id: selectedLocationId }) =>
                              selectedLocationId === locationId,
                          )}
                          className="size-4 accent-primary"
                          onChange={() => clearError("locations")}
                          aria-invalid={Boolean(errors.locations)}
                        />
                        <MapPin
                          className="size-4 shrink-0 text-muted-foreground"
                          aria-hidden="true"
                        />
                        <span>{location}</span>
                      </Label>
                    ))}
                  </div>
                ) : (
                  <p className="text-sm text-muted-foreground">
                    {t("Locations are unavailable.")}
                  </p>
                )}
              </div>
              <FieldError>{errors.locations}</FieldError>
            </Field>

            <Field>
              <FieldLabel htmlFor="service-address">
                {t("Address")}{" "}
                <span className="text-muted-foreground">({t("Optional")})</span>
              </FieldLabel>
              <Input
                id="service-address"
                name="serviceAddress"
                defaultValue={service?.address}
                placeholder={t("Street address or meeting point")}
              />
            </Field>
          </FieldGroup>
        </FieldSet>

        {activeMutation.error ? (
          <p className="text-sm text-destructive" role="alert">
            {t("Unable to save service. Please try again.")}
          </p>
        ) : null}

        <div className="flex flex-col gap-3 border-t pt-5 sm:flex-row sm:justify-start">
          <Button
            type="submit"
            disabled={activeMutation.isPending || isValidatingPhotos}
          >
            {activeMutation.isPending || isValidatingPhotos ? (
              <>
                <Spinner className="size-4" />
                {t("Loading...")}
              </>
            ) : isEditing ? (
              t("Save changes")
            ) : (
              t("Publish service")
            )}
          </Button>
          <Button asChild variant="outline">
            <Link to="/profile">{t("Cancel")}</Link>
          </Button>
        </div>
      </form>
    </div>
  );
}
