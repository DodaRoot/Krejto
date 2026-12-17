import { Outlet, useNavigation, useLocation } from "react-router";
import type { Route } from "./+types/Index";
import { userPrefs } from "../../cookies.server";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";

import Navbar from "../../components/feature/Navbar/Navbar";
import Banner from "../../components/feature/Banner/Banner";
import Footer from "../../components/feature/Footer/Footer";
import type { PreferencesData } from "./types";
import { Spinner } from "~/components/ui/spinner";

export async function loader({ request }: Route.LoaderArgs) {
  const cookieHeader = request.headers.get("Cookie");
  const cookie = (await userPrefs.parse(cookieHeader)) || {};
  return { theme: cookie.theme, lang: cookie.lang } satisfies PreferencesData;
}

export default function Index({ loaderData }: Route.ComponentProps) {
  const [t, i18n] = useTranslation();
  const { theme, lang } = loaderData;
  const location = useLocation();
  const hideNavbarRoutes = ["/loginOrRegister"];
  const hideFooterRoutes = ["/messages", "/loginOrRegister"];

  useEffect(() => {
    i18n.changeLanguage(lang);
  }, [i18n, lang]);

  useEffect(() => {
    if (theme === "system" && typeof window !== "undefined") {
      const systemTheme = window.matchMedia("(prefers-color-scheme: dark)")
        .matches
        ? "dark"
        : "light";
      document.documentElement.setAttribute("data-theme", systemTheme);
    } else {
      document.documentElement.setAttribute("data-theme", theme);
    }
  }, [theme]);

  const navigation = useNavigation();

  if (navigation.state === "loading") {
    return (
      <div className="w-full h-96 flex justify-center items-center">
        <Spinner className="size-10" />
        {t("Loading...")}
      </div>
    );
  }

  return (
    <>
      {!hideNavbarRoutes.includes(location.pathname) && <Banner />}
      {!hideNavbarRoutes.includes(location.pathname) && (
        <Navbar theme={theme} lang={lang} />
      )}
      <div className="flex w-full justify-center px-4 py-2 sm:px-5">
        <div className="flex w-full max-w-5xl min-w-0 items-center justify-center md:justify-between">
          <Outlet />
        </div>
      </div>
      {!hideFooterRoutes.includes(location.pathname) && <Footer />}
    </>
  );
}
