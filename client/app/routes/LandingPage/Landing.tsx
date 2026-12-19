import Autoplay from "embla-carousel-autoplay";
import { ArrowUp, Star } from "lucide-react";
import { useTranslation } from "react-i18next";

import SearchBar from "../../components/feature/SearchBar/SearchBar";

import bannerOne from "/Banner.png";
import bannerTwo from "/Banner2.png";
import bannerThree from "/Banner3.png";
import bannerFour from "/Banner4.png";
import headerSvg from "../../assets/images/Header.svg";

import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
  CardDescription,
} from "../../components/ui/card";

import {
  Carousel,
  CarouselContent,
  CarouselItem,
  CarouselNext,
  CarouselPrevious,
} from "../../components/ui/carousel";
import { Avatar, AvatarFallback } from "../../components/ui/avatar";
import type { CategoryCardProps, ReviewCardProps } from "./types";

import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "../../components/ui/accordion";

import { useTopTypesOfServiceQuery } from "../../hooks/queries/useTopTypesOfServiceQuery";
import { useSiteReviewsQuery } from "../../hooks/queries/useSiteReviewsQuery";
import { Link, useNavigate } from "react-router";
import { useEffect, useState } from "react";

const CAROUSEL_ITEMS = [bannerOne, bannerTwo, bannerThree, bannerFour];

function CategoryCard({
  name,
  description,
  image,
  navigate,
}: CategoryCardProps) {
  return (
    <Card
      onClick={() => {
        navigate({
          pathname: "/search",
          search: `?typeOfService=${name}`,
        });
      }}
      className="
        group mx-auto w-full max-w-sm overflow-hidden rounded-2xl
        border bg-card p-0 transition-all duration-300
        hover:shadow-xl sm:max-w-none gap-3
      "
    >
      <div className="aspect-video overflow-hidden">
        <img
          src={image}
          alt={name}
          className="
            h-full w-full object-cover
            transition-transform duration-500
            group-hover:scale-105
          "
        />
      </div>

      <div className="space-y-3 p-3 sm:p-4">
        <div className="flex items-start justify-between">
          <h3 className="text-base font-semibold sm:text-lg">{name}</h3>

          <ArrowUp
            className="
              h-4 w-4 opacity-0 transition-all duration-300
              group-hover:-translate-y-1
              group-hover:translate-x-1
              group-hover:opacity-100
            "
          />
        </div>

        <p className="text-xs text-muted-foreground sm:text-sm">
          {description}
        </p>
      </div>
    </Card>
  );
}

function ReviewCard({ name, comment, stars }: ReviewCardProps) {
  const [t] = useTranslation();
  const initials = name
    .split(" ")
    .map((word) => word[0])
    .join("")
    .slice(0, 2)
    .toUpperCase();

  return (
    <Card className="h-full w-full select-none">
      <CardContent className="flex flex-col p-3">
        {/* Stars */}
        <div className="mb-5 flex gap-1 items-center justify-center">
          {Array.from({ length: 5 }).map((_, i) => (
            <Star
              key={i}
              className={`h-6 w-6 ${
                i < stars
                  ? "fill-yellow-400 text-yellow-400"
                  : "text-muted-foreground/30"
              }`}
            />
          ))}
        </div>

        {/* Review */}
        <blockquote className="flex-1 wrap-break-word whitespace-normal text-sm text-center leading-7 text-muted-foreground">
          “{comment}”
        </blockquote>

        {/* Reviewer */}
        <div className="mt-6 flex items-center gap-3 border-t pt-4">
          <Avatar className="h-10 w-10">
            <AvatarFallback>{initials}</AvatarFallback>
          </Avatar>

          <div>
            <p className="font-medium leading-none">{name}</p>
            <p className="mt-1 text-xs text-muted-foreground">
              {t("Verified Customer")}
            </p>
          </div>
        </div>
      </CardContent>
    </Card>
  );
}

export default function Landing() {
  const [t] = useTranslation();
  const { data: topTypesOfServiceData } = useTopTypesOfServiceQuery();
  const { data: siteReviewsData } = useSiteReviewsQuery();
  const [isLoggedIn, setIsLoggedIn] = useState(false);
  const navigate = useNavigate();

  useEffect(() => {
    setIsLoggedIn(!!localStorage.getItem("token"));
  }, []);

  return (
    <div className="mt-1 flex flex-col gap-10 justify-center items-center">
      <section className="w-full py-8">
        <div
          className="
            mx-auto grid max-w-5xl grid-cols-1
            items-center gap-6 md:grid-cols-2
          "
        >
          <div className="space-y-3 text-center md:text-left">
            <h1 className="text-2xl font-bold tracking-tight md:text-4xl">
              {t("Header")}
            </h1>

            <p className="text-sm text-muted-foreground md:text-base">
              {t("Header Description")}
            </p>
          </div>

          <div className="flex justify-center md:justify-end">
            <img src={headerSvg} alt="Header illustration" className="w-80" />
          </div>
        </div>
      </section>

      <SearchBar />

      <Carousel
        plugins={[
          Autoplay({
            delay: 3000,
          }),
        ]}
        className="w-full overflow-clip rounded-xl"
      >
        <CarouselContent>
          {CAROUSEL_ITEMS.map((banner, index) => (
            <CarouselItem key={index}>
              <img src={banner} alt={`Banner ${index + 1}`} />
            </CarouselItem>
          ))}
        </CarouselContent>

        <CarouselPrevious />
        <CarouselNext />
      </Carousel>

      <section className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
        {topTypesOfServiceData?.map((typeOfService) => (
          <CategoryCard
            key={typeOfService.id}
            name={typeOfService.serviceName}
            description={typeOfService.serviceDescription}
            image={""}
            navigate={navigate}
          />
        ))}
      </section>

      <section className="w-full flex gap-5">
        <Card className="w-full h-full">
          <CardHeader>
            <CardTitle>{t("How to use Krejto")}</CardTitle>
            <CardDescription>
              {t(
                "Follow these steps to find or offer a service on Krejto.",
              )}
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Accordion type="single" collapsible defaultValue="item-1">
              <AccordionItem value="item-1">
                <AccordionTrigger>{t("How do I find a service?")}</AccordionTrigger>
                <AccordionContent>
                  {t(
                    "Use the search bar to enter a description, category, or city. Then open a result to see its price, location, photos, and reviews.",
                  )}
                </AccordionContent>
              </AccordionItem>
              <AccordionItem value="item-2">
                <AccordionTrigger>{t("How do I contact a provider?")}</AccordionTrigger>
                <AccordionContent>
                  {t(
                    "Open the service you want and use the email or phone number shown on the provider's profile to discuss availability and details.",
                  )}
                </AccordionContent>
              </AccordionItem>
              <AccordionItem value="item-3">
                <AccordionTrigger>{t("How do I offer a service?")}</AccordionTrigger>
                <AccordionContent>
                  {t(
                    "Register or log in, open your Profile, and choose Add new service. Fill in the description, category, locations, address, price, and up to 3 photos.",
                  )}
                </AccordionContent>
              </AccordionItem>
            </Accordion>
          </CardContent>
        </Card>
      </section>
      <section className="flex w-full min-w-0 flex-col items-center gap-4">
        <Carousel
          plugins={[
            Autoplay({
              delay: 1500,
            }),
          ]}
          opts={{
            align: "center",
            loop: true,
          }}
          className="mx-auto w-full max-w-xs rounded-xl sm:max-w-md lg:max-w-5xl"
        >
          <CarouselContent>
            {siteReviewsData?.map((review) => (
              <CarouselItem
                key={review.reviewId}
                className="basis-full sm:basis-2/3 lg:basis-1/3"
              >
                <ReviewCard
                  name={review.userDTO.fullName}
                  comment={review.reviewMessage}
                  stars={review.rating}
                />
              </CarouselItem>
            ))}
          </CarouselContent>

          <CarouselPrevious className="left-1" />
          <CarouselNext className="right-1" />
        </Carousel>
        <div className="w-full mt-1">
          {isLoggedIn ? (
            <Link
              className="w-full max-w-xs sm:w-auto items-center gap-2 text-sm text-muted-foreground transition-colors hover:text-foreground"
              to={"/review"}
            >
              <Link to="/review">{t("Leave a review")}</Link>
            </Link>
          ) : null}
        </div>
      </section>
    </div>
  );
}
