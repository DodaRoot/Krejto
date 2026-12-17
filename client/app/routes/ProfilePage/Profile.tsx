import { useEffect, useState, type SubmitEvent } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { AsYouType, parsePhoneNumberFromString } from "libphonenumber-js";
import { Link, useNavigate } from "react-router";

import deleteMyServices from "~/apis/deleteMyServices";
import useUpdateProfile from "~/apis/updateProfile";
import profile from "../../assets/images/Profile.svg";
import { Button } from "../../components/ui/button";
import { Avatar, AvatarImage } from "../../components/ui/avatar";
import {
  Field,
  FieldGroup,
  FieldLabel,
  FieldSet,
} from "../../components/ui/field";
import { Input } from "../../components/ui/input";
import type {
  ProfileFormProps,
  ProfileFormErrors,
  ProfileFormValues,
  ProfileHeaderProps,
  ServiceCardProps,
} from "./types";
import { Spinner } from "~/components/ui/spinner";
import { useGetMyServicesQuery } from "~/hooks/queries/useGetMyServicesQuery";
import { useProfileDataQuery } from "~/hooks/queries/useProfileDataQuery";
import type { ProfileDataResponse } from "~/apis/profileData/types";

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function formatPhoneNumberInput(value: string) {
  if (!value) {
    return "";
  }

  return new AsYouType().input(value);
}

export function validateProfileForm(
  values: ProfileFormValues,
  t: (key: string) => string,
): ProfileFormErrors {
  const errors: ProfileFormErrors = {};
  const name = values.name.trim();
  const email = values.email.trim();
  const number = values.number?.trim() ?? "";

  if (!name || name.length < 2) {
    errors.name = t("Full name must be at least 2 characters long.");
  }

  if (number && !parsePhoneNumberFromString(number)?.isValid()) {
    errors.number = t("Enter a valid phone number.");
  }

  if (!email) {
    errors.email = t("Email is required.");
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = t("Enter a valid email address.");
  }

  if (values.password) {
    if (values.password.length < 8) {
      errors.password = t("Password must be at least 8 characters long.");
    } else if (!/[A-Za-z]/.test(values.password)) {
      errors.password = t("Password must include at least one letter.");
    } else if (!/\d/.test(values.password)) {
      errors.password = t("Password must include at least one number.");
    }
  }

  return errors;
}

function ProfileHeader({ activeDate }: ProfileHeaderProps) {
  const [t] = useTranslation();

  return (
    <div className="flex h-full flex-col items-center justify-center gap-4 rounded-lg bg-background shadow">
      <div className="relative">
        <Avatar className="h-28 w-28 bg-gray-100">
          <AvatarImage src={profile} className="p-3" />
        </Avatar>
      </div>

      <p className="mb-3 text-center text-xs text-muted-foreground">
        {t("Active since", { date: activeDate })}
      </p>
    </div>
  );
}

function ProfileForm({ fullName, number, email }: ProfileFormProps) {
  const [t] = useTranslation();
  const queryClient = useQueryClient();
  const updateProfileMutation = useUpdateProfile();
  const [formData, setFormData] = useState<ProfileFormValues>({
    name: fullName,
    number: number ?? "",
    email: email,
    password: "",
  });
  const [errors, setErrors] = useState<ProfileFormErrors>({});

  const hasChanges =
    formData.name !== fullName ||
    formData.number !== (number ?? "") ||
    formData.email !== email ||
    formData.password !== "";

  const isFormValid =
    Object.keys(validateProfileForm(formData, t)).length === 0 && hasChanges;

  const updateField = (field: keyof typeof formData, value: string) => {
    const nextFormData = { ...formData, [field]: value };
    const currentError = validateProfileForm(nextFormData, t)[field];

    updateProfileMutation.reset();
    setFormData(nextFormData);
    setErrors((previous) => ({ ...previous, [field]: currentError }));
  };

  const handleSubmit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();

    const nextErrors = validateProfileForm(formData, t);
    setErrors(nextErrors);

    if (Object.keys(nextErrors).length > 0) {
      return;
    }

    updateProfileMutation.mutate(
      {
        fullName: formData.name.trim(),
        email: formData.email.trim(),
        phoneNumber: formData.number?.trim() || null,
        ...(formData.password ? { password: formData.password } : {}),
      },
      {
        onSuccess: (updatedProfile) => {
          setFormData({
            name: updatedProfile.fullName,
            number: updatedProfile.phoneNumber ?? "",
            email: updatedProfile.email,
            password: "",
          });
          setErrors({});
          queryClient.setQueryData<ProfileDataResponse>(
            ["profileData"],
            (currentProfile) =>
              currentProfile
                ? {
                    ...currentProfile,
                    fullName: updatedProfile.fullName,
                    email: updatedProfile.email,
                    phoneNumber: updatedProfile.phoneNumber,
                  }
                : currentProfile,
          );
        },
      },
    );
  };

  return (
    <form
      className="rounded-lg bg-background p-6 shadow"
      onSubmit={handleSubmit}
      noValidate
    >
      <div className="mb-4 flex items-center justify-between">
        <h3 className="text-md font-medium md:text-lg">{t("Profile")}</h3>
        {hasChanges ? (
          <Button
            type="submit"
            size="sm"
            disabled={!isFormValid || updateProfileMutation.isPending}
          >
            {t("Save changes")}
          </Button>
        ) : null}
      </div>

      <FieldSet>
        <FieldGroup className="gap-3 md:gap-7">
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <Field>
              <FieldLabel className="text-xs md:text-sm" htmlFor="name">
                {t("Full name")}
              </FieldLabel>
              <Input
                id="name"
                value={formData.name}
                onChange={(event) => updateField("name", event.target.value)}
                className="text-xs md:text-sm"
                placeholder={t("Your full name")}
                aria-invalid={Boolean(errors.name)}
              />
              {errors.name ? (
                <p className="mt-1 text-xs text-red-500">{errors.name}</p>
              ) : null}
            </Field>

            <Field>
              <FieldLabel className="text-xs md:text-sm" htmlFor="number">
                {t("Number")}
              </FieldLabel>
              <Input
                className="text-xs md:text-sm"
                id="number"
                name="number"
                type="tel"
                inputMode="tel"
                autoComplete="tel"
                value={formData.number ?? ""}
                onChange={(event) => {
                  const nextValue = event.target.value;

                  updateField(
                    "number",
                    nextValue ? formatPhoneNumberInput(nextValue) : "",
                  );
                }}
                placeholder="+1 415 555 2671"
                aria-invalid={Boolean(errors.number)}
              />
              {errors.number ? (
                <p className="mt-1 text-xs text-red-500">{errors.number}</p>
              ) : null}
            </Field>
          </div>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <Field>
              <FieldLabel className="text-xs md:text-sm" htmlFor="email">
                {t("Email")}
              </FieldLabel>
              <Input
                className="text-xs md:text-sm"
                id="email"
                name="email"
                type="email"
                autoComplete="email"
                inputMode="email"
                value={formData.email}
                onChange={(event) => updateField("email", event.target.value)}
                placeholder={t("Email")}
                aria-invalid={Boolean(errors.email)}
              />
              {errors.email ? (
                <p className="mt-1 text-xs text-red-500">{errors.email}</p>
              ) : null}
            </Field>

            <Field>
              <FieldLabel className="text-xs md:text-sm" htmlFor="password">
                {t("Password")}
              </FieldLabel>
              <Input
                className="text-xs md:text-sm"
                id="password"
                type="password"
                onChange={(event) =>
                  updateField("password", event.target.value)
                }
                value={formData.password}
                placeholder={t("Password placeholder")}
                aria-invalid={Boolean(errors.password)}
              />
              {errors.password ? (
                <p className="mt-1 text-xs text-red-500">{errors.password}</p>
              ) : null}
            </Field>
          </div>
        </FieldGroup>
      </FieldSet>
      {updateProfileMutation.isError ? (
        <p className="mt-3 text-sm text-destructive" role="alert">
          {t("Unable to update profile. Please try again.")}
        </p>
      ) : null}
      {updateProfileMutation.isSuccess ? (
        <p className="mt-3 text-sm text-green-600" role="status">
          {t("Profile updated successfully.")}
        </p>
      ) : null}
    </form>
  );
}

function AddServiceCard() {
  const [t] = useTranslation();

  return (
    <Link
      to="/myservice"
      className="flex flex-col items-center justify-center gap-3 rounded-lg border-2 border-dashed border-muted-foreground/30 bg-background p-8 transition-colors hover:border-muted-foreground/60"
    >
      <div className="text-3xl">+</div>
      <div className="text-sm font-medium">{t("Add new service")}</div>
      <div className="text-xs text-muted-foreground">
        {t("Click to offer a new service")}
      </div>
    </Link>
  );
}

function ServiceCard({ service }: ServiceCardProps) {
  const [t] = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const deleteServiceMutation = deleteMyServices();

  const handleDelete = () => {
    deleteServiceMutation.mutate(
      { id: service.id },
      {
        onSuccess: () => {
          void queryClient.invalidateQueries({ queryKey: ["getMyServices"] });
        },
      },
    );
  };

  return (
    <div className="flex flex-col gap-3 rounded-lg bg-background p-4 shadow">
      <div className="overflow-hidden">
        <p className="font-bold">
          {service.getTypeOfServiceResponse.serviceName}
        </p>
        <div className="flex">
          {service.getLocationsResponses.map((location) => (
            <p key={location.id} className="text-sm mr-2">
              {location.location}
            </p>
          ))}
        </div>
      </div>

      <p className="text-sm text-muted-foreground">{service.description}</p>
      <p className="text-sm text-muted-foreground">{service.address}</p>
      <div className="text-sm font-medium text-foreground">
        {service.price}€
      </div>

      <div className="flex gap-2 pt-2">
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() =>
            navigate(`/myservice/${encodeURIComponent(service?.id)}`, {
              state: service,
            })
          }
        >
          {t("Edit")}
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={deleteServiceMutation.isPending}
          onClick={handleDelete}
        >
          {deleteServiceMutation.isPending ? (
            <>
              <Spinner className="size-4" />
              {t("Loading...")}
            </>
          ) : (
            t("Delete")
          )}
        </Button>
      </div>
      {deleteServiceMutation.error ? (
        <p className="text-sm text-destructive" role="alert">
          {t("Unable to delete service. Please try again.")}
        </p>
      ) : null}
    </div>
  );
}

function ServicesSection() {
  const [t] = useTranslation();

  const { data } = useGetMyServicesQuery();

  return (
    <section className="space-y-4">
      <h3 className="text-lg font-medium">{t("My Services")}</h3>

      <div className="mb-6 grid grid-cols-1 gap-4">
        <AddServiceCard />
      </div>

      <div className="grid grid-cols-1 gap-4">
        {data?.map((service) => (
          <ServiceCard key={service.id} service={service} />
        ))}
      </div>
    </section>
  );
}

export default function Profile() {
  const { data, isFetching } = useProfileDataQuery();
  const navigate = useNavigate();

  useEffect(() => {
    if (!isFetching && !data) {
      localStorage.removeItem("token");
      navigate("/");
    }
  }, [data, isFetching, navigate]);

  const formatDate = (value: string | undefined) => {
    if (!value) {
      return "—";
    }

    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return "—";
    }

    return new Intl.DateTimeFormat("en-GB", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    }).format(date);
  };

  if (isFetching) {
    return (
      <div className="w-full h-96 flex justify-center items-center">
        <Spinner className="size-10" />
      </div>
    );
  }

  if (!data) {
    return null;
  }

  return (
    <div className="w-full space-y-6 p-2">
      <div className="grid grid-cols-1 gap-5 md:grid-cols-3 md:gap-8">
        <main className="space-y-6 md:col-span-1">
          <ProfileHeader activeDate={formatDate(data.createdAt)} />
        </main>

        <main className="space-y-6 md:col-span-2">
          <ProfileForm
            fullName={data.fullName}
            number={data.phoneNumber}
            email={data.email}
          />
        </main>
      </div>

      <ServicesSection />
    </div>
  );
}
