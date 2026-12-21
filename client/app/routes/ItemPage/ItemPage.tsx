import {
  Mail,
  MapPin,
  MessageCircle,
  Phone,
  Star,
  UserRound,
} from "lucide-react";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation, useNavigate } from "react-router";

import type { FilterService } from "~/apis/filterServices/types";
import { createConversation, getConversations } from "~/apis/messaging";
import { Alert, AlertDescription, AlertTitle } from "~/components/ui/alert";
import { Badge } from "~/components/ui/badge";
import { Button } from "~/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "~/components/ui/card";
import {
  Carousel,
  CarouselContent,
  CarouselItem,
  CarouselNext,
  CarouselPrevious,
} from "~/components/ui/carousel";
import { Separator } from "~/components/ui/separator";
import { Skeleton } from "~/components/ui/skeleton";
import { Textarea } from "~/components/ui/textarea";
import type { Route } from "./+types/ItemPage";
import type { ItemPageLocationState } from "./types";

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

export function isFilterService(value: unknown): value is FilterService {
  if (!isRecord(value)) {
    return false;
  }

  const locations = value.getLocationsResponses;
  const typeOfService = value.getTypeOfServiceResponse;
  const user = value.getUserResponse;

  return (
    typeof value.id === "string" &&
    typeof value.description === "string" &&
    typeof value.price === "number" &&
    Number.isFinite(value.price) &&
    (value.imageUrls === undefined ||
      (Array.isArray(value.imageUrls) &&
        value.imageUrls.every((url: unknown) => typeof url === "string"))) &&
    (typeof value.address === "string" || value.address === null) &&
    Array.isArray(locations) &&
    locations.every(
      (location: unknown) =>
        isRecord(location) &&
        typeof location.id === "string" &&
        typeof location.location === "string",
    ) &&
    Array.isArray(value.serviceReviews) &&
    isRecord(typeOfService) &&
    typeof typeOfService.serviceName === "string" &&
    typeof typeOfService.serviceDescription === "string" &&
    isRecord(user) &&
    typeof user.id === "string" &&
    typeof user.fullName === "string" &&
    typeof user.email === "string" &&
    (typeof user.phoneNumber === "string" || user.phoneNumber === null) &&
    typeof user.createdAt === "string"
  );
}

interface ServiceReview {
  rating: number;
  review: string;
  user?: unknown;
  createdAt?: string;
}

function isServiceReview(value: unknown): value is ServiceReview {
  return (
    isRecord(value) &&
    typeof value.rating === "number" &&
    Number.isInteger(value.rating) &&
    value.rating >= 1 &&
    value.rating <= 5 &&
    typeof value.review === "string" &&
    (value.createdAt === undefined || typeof value.createdAt === "string")
  );
}

const euroFormatter = new Intl.NumberFormat(undefined, {
  style: "currency",
  currency: "EUR",
});

export async function loader({ params }: Route.LoaderArgs) {
  return params.id;
}

export default function ItemPage({ loaderData }: Route.ComponentProps) {
  const location = useLocation();
  const navigate = useNavigate();
  const { t } = useTranslation();
  const [isLoggedIn, setIsLoggedIn] = useState(false);
  const [isStartingConversation, setIsStartingConversation] = useState(false);
  const [messageError, setMessageError] = useState<string | null>(null);
  const state = location.state as ItemPageLocationState;
  const service = isFilterService(state?.service) ? state.service : null;

  useEffect(() => {
    setIsLoggedIn(Boolean(localStorage.getItem("token")));
  }, []);

  const handleMessageProvider = async () => {
    if (!service) {
      return;
    }

    if (!localStorage.getItem("token")) {
      navigate("/loginOrRegister");
      return;
    }

    setIsStartingConversation(true);
    setMessageError(null);
    try {
      const conversations = await getConversations();
      const existingConversation = conversations.find(
        (conversation) =>
          conversation.conversatorDTO.id === service.getUserResponse.id,
      );
      const conversation =
        existingConversation ??
        (await createConversation(service.getUserResponse.id));
      navigate(`/messages?conversationId=${conversation.conversationId}`);
    } catch (requestError: unknown) {
      setMessageError(
        requestError instanceof Error
          ? requestError.message
          : t("Unable to start a conversation."),
      );
    } finally {
      setIsStartingConversation(false);
    }
  };

  if (!service || service.id !== loaderData) {
    return (
      <div className="mx-auto max-w-3xl py-8">
        <Alert>
          <AlertTitle>{t("Service details unavailable")}</AlertTitle>
          <AlertDescription>
            {t(
              "Open this service from the search results to view its details.",
            )}
          </AlertDescription>
        </Alert>
      </div>
    );
  }

  const memberSinceDate = new Date(service.getUserResponse.createdAt);
  const memberSince = Number.isNaN(memberSinceDate.getTime())
    ? null
    : memberSinceDate.toLocaleDateString();
  const reviews = service.serviceReviews.filter(isServiceReview);

  return (
    <main className="mx-auto w-full max-w-6xl space-y-6 py-6">
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1.6fr)_minmax(18rem,1fr)]">
        <section className="space-y-6" aria-label={t("Service photos")}>
          <Carousel opts={{ loop: false }} className="mx-12">
            <CarouselContent>
              {service.imageUrls && service.imageUrls.length > 0 ? (
                service.imageUrls.map((url, index) => (
                  <CarouselItem key={url}>
                    <img
                      src={url}
                      alt={t("Service photo {{number}}", { number: index + 1 })}
                      className="aspect-[16/10] w-full rounded-xl object-cover"
                      loading={index === 0 ? "eager" : "lazy"}
                      decoding="async"
                      fetchPriority={index === 0 ? "high" : "low"}
                    />
                  </CarouselItem>
                ))
              ) : (
                <CarouselItem>
                  <Skeleton
                    className="aspect-[16/10] w-full rounded-xl"
                    role="img"
                    aria-label={t("No service photos")}
                  />
                </CarouselItem>
              )}
            </CarouselContent>
            <CarouselPrevious
              variant="outline"
              className="left-[-3rem]"
              aria-label={t("Previous photo")}
            />
            <CarouselNext
              variant="outline"
              className="right-[-3rem]"
              aria-label={t("Next photo")}
            />
          </Carousel>

          <Card>
            <CardHeader>
              <CardTitle>{t("About this service")}</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <div>
                <h2 className="text-sm font-medium text-muted-foreground">
                  {t("Description")}
                </h2>
                <p className="mt-1 whitespace-pre-wrap text-sm leading-relaxed">
                  {service.description}
                </p>
              </div>
              <Separator />
              <div>
                <h2 className="text-sm font-medium text-muted-foreground">
                  {t("Category")}
                </h2>
                <p className="mt-1 text-sm">
                  {service.getTypeOfServiceResponse.serviceName}
                </p>
                <p className="mt-1 text-sm text-muted-foreground">
                  {service.getTypeOfServiceResponse.serviceDescription}
                </p>
              </div>
            </CardContent>
          </Card>
        </section>

        <aside className="space-y-6">
          <Card>
            <CardHeader className="space-y-3">
              <Badge variant="secondary" className="w-fit">
                {service.getTypeOfServiceResponse.serviceName}
              </Badge>
              <CardTitle className="text-2xl">{service.description}</CardTitle>
              <CardDescription className="flex items-center gap-2 text-lg font-semibold text-primary">
                {euroFormatter.format(service.price)}
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <Separator />
              <div className="space-y-2">
                <h2 className="text-sm font-medium">{t("Locations")}</h2>
                <p className="flex items-start gap-2 text-sm text-muted-foreground">
                  <MapPin
                    aria-hidden="true"
                    className="mt-0.5 size-4 shrink-0"
                  />
                  <span>
                    {service.getLocationsResponses.length > 0
                      ? service.getLocationsResponses
                          .map((location) => location.location)
                          .join(", ")
                      : t("Location not specified")}
                    {service.address && ` · ${service.address}`}
                  </span>
                </p>
                {service.address && (
                  <p className="pl-6 text-sm text-muted-foreground">
                    {t("Address")}: {service.address}
                  </p>
                )}
              </div>
              <Separator />
              <div className="space-y-3">
                <h2 className="flex items-center gap-2 text-sm font-medium">
                  <UserRound aria-hidden="true" className="size-4" />
                  {t("Provider")}
                </h2>
                <p className="text-sm font-medium">
                  {service.getUserResponse.fullName}
                </p>
                <a
                  className="flex items-center gap-2 text-sm text-muted-foreground underline-offset-4 hover:underline"
                  href={`mailto:${service.getUserResponse.email}`}
                >
                  <Mail aria-hidden="true" className="size-4" />
                  {service.getUserResponse.email}
                </a>
                {service.getUserResponse.phoneNumber && (
                  <a
                    className="flex items-center gap-2 text-sm text-muted-foreground underline-offset-4 hover:underline"
                    href={`tel:${service.getUserResponse.phoneNumber}`}
                  >
                    <Phone aria-hidden="true" className="size-4" />
                    {service.getUserResponse.phoneNumber}
                  </a>
                )}
                {memberSince && (
                  <p className="text-sm text-muted-foreground">
                    {t("Member since")}: {memberSince}
                  </p>
                )}
                <Button
                  className="w-full"
                  disabled={isStartingConversation}
                  onClick={() => void handleMessageProvider()}
                >
                  <MessageCircle aria-hidden="true" />
                  {isStartingConversation
                    ? t("Opening conversation...")
                    : t("Message provider")}
                </Button>
                {messageError && (
                  <p className="text-sm text-destructive" role="alert">
                    {messageError}
                  </p>
                )}
              </div>
            </CardContent>
          </Card>
        </aside>
      </div>

      <section aria-labelledby="service-reviews-heading" className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 id="service-reviews-heading" className="text-xl font-semibold">
            {t("Reviews")}
          </h2>
          <Badge variant="outline">
            {t("Service reviews")} ({reviews.length})
          </Badge>
        </div>

        {isLoggedIn ? (
          <Card>
            <CardHeader>
              <CardTitle>{t("Leave a review")}</CardTitle>
              <CardDescription>
                {t("Service reviews coming soon.")}
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div
                className="flex gap-1 text-amber-500"
                role="img"
                aria-label={t("Star rating")}
              >
                {Array.from({ length: 5 }, (_, index) => (
                  <Star key={index} aria-hidden="true" className="size-5" />
                ))}
              </div>
              <Textarea
                aria-label={t("Write your review")}
                disabled
                rows={3}
                placeholder={t("Share your thoughts about this service...")}
              />
              <Button className="w-full sm:w-auto" disabled>
                {t("Submit review")}
              </Button>
            </CardContent>
          </Card>
        ) : (
          <Card>
            <CardContent className="flex flex-col items-start justify-between gap-3 pt-6 sm:flex-row sm:items-center">
              <p className="text-sm text-muted-foreground">
                {t("Sign in to leave a review.")}
              </p>
              <Button asChild variant="outline" className="w-full sm:w-auto">
                <Link to="/loginOrRegister">{t("Login")}</Link>
              </Button>
            </CardContent>
          </Card>
        )}

        {reviews.length > 0 ? (
          <div className="grid gap-4 md:grid-cols-2">
            {reviews.map((review, index) => {
              const reviewer =
                isRecord(review.user) &&
                typeof review.user.fullName === "string"
                  ? review.user.fullName
                  : t("Customer");
              const createdAt = review.createdAt
                ? new Date(review.createdAt)
                : null;

              return (
                <Card key={index}>
                  <CardContent className="space-y-3 pt-6">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <p className="font-medium">{reviewer}</p>
                      {createdAt && !Number.isNaN(createdAt.getTime()) ? (
                        <time
                          className="text-sm text-muted-foreground"
                          dateTime={review.createdAt}
                        >
                          {createdAt.toLocaleDateString()}
                        </time>
                      ) : null}
                    </div>
                    <div
                      className="flex gap-1 text-amber-500"
                      role="img"
                      aria-label={t("Rated {{rating}} out of 5", {
                        rating: review.rating,
                      })}
                    >
                      {Array.from({ length: 5 }, (_, index) => (
                        <Star
                          key={index}
                          aria-hidden="true"
                          className={`size-4 ${
                            index < review.rating ? "fill-current" : ""
                          }`}
                        />
                      ))}
                    </div>
                    <p className="whitespace-pre-wrap break-words text-sm leading-relaxed">
                      {review.review}
                    </p>
                  </CardContent>
                </Card>
              );
            })}
          </div>
        ) : (
          <p className="rounded-lg border border-dashed px-4 py-6 text-center text-sm text-muted-foreground">
            {t("No reviews yet")}
          </p>
        )}
      </section>
    </main>
  );
}
