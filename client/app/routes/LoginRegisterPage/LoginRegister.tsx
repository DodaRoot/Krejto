import { LockKeyhole, Mail, UserRound } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router";
import { useEffect, useState, type SubmitEvent } from "react";

import { Button } from "../../components/ui/button";
import { Input } from "../../components/ui/input";
import {
  Tabs,
  TabsContent,
  TabsList,
  TabsTrigger,
} from "../../components/ui/tabs";
import type {
  AuthFieldProps,
  LoginData,
  LoginErrors,
  RegisterData,
  RegisterErrors,
} from "./types";
import { validateLoginForm, validateRegisterForm } from "./validation";

import postLogin from "~/apis/login";
import postRegister from "~/apis/register";

type AuthStage = "auth" | "register-code" | "forgot-email" | "forgot-code";

const CODE_EXPIRATION_SECONDS = 5 * 60;

function formatCountdown(seconds: number) {
  const minutes = Math.floor(seconds / 60);
  const remainingSeconds = seconds % 60;

  return `${minutes}:${String(remainingSeconds).padStart(2, "0")}`;
}

function AuthField({
  id,
  label,
  type,
  placeholder,
  autoComplete,
  icon: Icon,
  value,
  error,
  onChange,
}: AuthFieldProps) {
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="text-sm font-medium">
        {label}
      </label>
      <div className="relative">
        <Icon
          className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
          aria-hidden="true"
        />
        <Input
          id={id}
          name={id}
          type={type}
          autoComplete={autoComplete}
          placeholder={placeholder}
          required
          value={value}
          aria-invalid={Boolean(error)}
          className="h-11 pl-10"
          onChange={onChange}
        />
      </div>
      {error ? <p className="text-xs text-red-500">{error}</p> : null}
    </div>
  );
}

export default function Login() {
  const [t] = useTranslation();
  const navigate = useNavigate();
  const [tab, setTab] = useState<"login" | "register">("login");
  const [stage, setStage] = useState<AuthStage>("auth");
  const [resetEmail, setResetEmail] = useState("");
  const [verificationCode, setVerificationCode] = useState("");
  const [verificationMessage, setVerificationMessage] = useState("");
  const [secondsRemaining, setSecondsRemaining] = useState(
    CODE_EXPIRATION_SECONDS,
  );

  const [loginData, setLoginData] = useState<LoginData>({
    email: "",
    password: "",
  });
  const [loginErrors, setLoginErrors] = useState<LoginErrors>({});
  const [registerData, setRegisterData] = useState<RegisterData>({
    fullName: "",
    email: "",
    password: "",
    confirmPassword: "",
  });
  const [registerErrors, setRegisterErrors] = useState<RegisterErrors>({});

  const registerMutation = postRegister();
  const loginMutation = postLogin();

  useEffect(() => {
    if (
      (stage !== "register-code" && stage !== "forgot-code") ||
      secondsRemaining === 0
    ) {
      return;
    }

    const timer = window.setTimeout(() => {
      setSecondsRemaining((remaining) => Math.max(remaining - 1, 0));
    }, 1000);

    return () => window.clearTimeout(timer);
  }, [stage, secondsRemaining]);

  const showCodeEntry = (nextStage: "register-code" | "forgot-code") => {
    setStage(nextStage);
    setVerificationCode("");
    setVerificationMessage("");
    setSecondsRemaining(CODE_EXPIRATION_SECONDS);
  };

  const updateLoginField = (field: keyof LoginData, value: string) => {
    setLoginData((previous) => ({ ...previous, [field]: value }));
    if (value.trim()) {
      setLoginErrors((previous) => ({ ...previous, [field]: undefined }));
    }
  };

  const updateRegisterField = (field: keyof RegisterData, value: string) => {
    const nextState = { ...registerData, [field]: value };
    const nextErrors = validateRegisterForm(nextState, t);

    setRegisterData(nextState);
    setRegisterErrors((previous) => ({
      ...previous,
      [field]: nextErrors[field],
      ...(field === "password" && {
        confirmPassword: nextErrors.confirmPassword,
      }),
    }));
  };

  const handleLoginSubmit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = validateLoginForm(loginData, t);
    setLoginErrors(nextErrors);

    if (Object.keys(nextErrors).length > 0) {
      return;
    }

    loginMutation.mutate(
      { email: loginData.email, password: loginData.password },
      {
        onSuccess: (token) => {
          localStorage.setItem("token", token);
          navigate("/");
        },
      },
    );
  };

  const handleRegisterSubmit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();

    const nextErrors = validateRegisterForm(registerData, t);
    setRegisterErrors(nextErrors);

    if (Object.keys(nextErrors).length > 0) {
      return;
    }

    const { fullName, email, password } = registerData;
    registerMutation.mutate(
      { fullName, email, password },
      {
        onSuccess: () => showCodeEntry("register-code"),
      },
    );
  };

  const handleForgotPasswordSubmit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    showCodeEntry("forgot-code");
  };

  const handleCodeSubmit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();

    if (secondsRemaining === 0) {
      setVerificationMessage(t("This code has expired."));
      return;
    }

    if (!/^\d{6}$/.test(verificationCode)) {
      setVerificationMessage(t("Enter a valid 6-digit code."));
      return;
    }

    setVerificationMessage(t("Code verification isn't connected yet."));
  };

  const leaveCodeFlow = () => {
    setStage("auth");
    setTab("login");
    setVerificationMessage("");
  };

  const heading =
    stage === "register-code"
      ? t("Verify your email")
      : stage === "forgot-email"
        ? t("Reset your password")
        : stage === "forgot-code"
          ? t("Enter your reset code")
          : t("Welcome to Krejto");
  const intro =
    stage === "register-code"
      ? t("Enter the 6-digit code sent to {{email}}.", {
          email: registerData.email,
        })
      : stage === "forgot-email"
        ? t("Enter your email address to receive a password reset code.")
        : stage === "forgot-code"
          ? t("Enter the 6-digit code sent to {{email}}.", {
              email: resetEmail,
            })
          : t("Auth intro");

  return (
    <main className="flex min-h-[calc(100svh-1rem)] w-full items-center justify-center px-4 py-5 sm:py-8">
      <section className="w-full max-w-md rounded-2xl border bg-background px-5 py-6 shadow-sm sm:px-8 sm:py-8">
        <div className="mb-6">
          <h1 className="text-2xl font-semibold tracking-tight">{heading}</h1>
          <p className="mt-2 text-sm leading-6 text-muted-foreground">
            {intro}
          </p>
        </div>

        <Tabs value={tab} className={stage === "auth" ? "gap-0" : "hidden"}>
          <TabsList className="grid h-11 w-full grid-cols-2 rounded-lg bg-muted p-1">
            <TabsTrigger
              value="login"
              onClick={() => {
                setTab("login");
                setStage("auth");
              }}
              className="data-[state=active]:bg-background data-[state=active]:shadow-sm"
            >
              {t("Login")}
            </TabsTrigger>
            <TabsTrigger
              value="register"
              onClick={() => {
                setTab("register");
                setStage("auth");
              }}
              className="data-[state=active]:bg-background data-[state=active]:shadow-sm"
            >
              {t("Register")}
            </TabsTrigger>
          </TabsList>

          <TabsContent value="login" className="mt-5">
            <form onSubmit={handleLoginSubmit} className="space-y-4" noValidate>
              <AuthField
                id="email"
                label={t("Email")}
                type="email"
                autoComplete="email"
                placeholder={t("Email placeholder")}
                value={loginData.email}
                error={loginErrors.email}
                icon={Mail}
                onChange={(event) =>
                  updateLoginField("email", event.target.value)
                }
              />
              <div className="space-y-1.5">
                <div className="flex items-center justify-between gap-3">
                  <label htmlFor="password" className="text-sm font-medium">
                    {t("Password")}
                  </label>
                  <button
                    type="button"
                    className="text-xs font-medium text-gray-500 transition-colors hover:text-black"
                    onClick={() => {
                      setVerificationMessage("");
                      setStage("forgot-email");
                    }}
                  >
                    {t("Forgot password?")}
                  </button>
                </div>
                <div className="relative">
                  <LockKeyhole
                    className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
                    aria-hidden="true"
                  />
                  <Input
                    id="password"
                    name="password"
                    type="password"
                    autoComplete="current-password"
                    placeholder={t("Enter your password")}
                    value={loginData.password}
                    aria-invalid={Boolean(loginErrors.password)}
                    required
                    onChange={(event) =>
                      updateLoginField("password", event.target.value)
                    }
                    className="h-11 pl-10"
                  />
                </div>
                {loginErrors.password ? (
                  <p className="text-xs text-red-500">{loginErrors.password}</p>
                ) : null}
              </div>

              <Button
                className="h-11 w-full"
                type="submit"
                disabled={loginMutation.isPending}
              >
                {t("Login")}
              </Button>
              {loginMutation.error && (
                <p className="text-sm text-destructive" role="alert">
                  {t("Login Error")}
                </p>
              )}
            </form>
          </TabsContent>

          <TabsContent value="register" className="mt-5">
            <form
              onSubmit={handleRegisterSubmit}
              className="space-y-4"
              noValidate
            >
              <AuthField
                id="fullName"
                label={t("Full name")}
                type="text"
                autoComplete="name"
                placeholder={t("Your full name")}
                value={registerData.fullName}
                error={registerErrors.fullName}
                onChange={(event) =>
                  updateRegisterField("fullName", event.target.value)
                }
                icon={UserRound}
              />
              <AuthField
                id="email"
                label={t("Email")}
                type="email"
                autoComplete="email"
                placeholder={t("Email placeholder")}
                value={registerData.email}
                error={registerErrors.email}
                onChange={(event) =>
                  updateRegisterField("email", event.target.value)
                }
                icon={Mail}
              />
              <AuthField
                id="password"
                label={t("Password")}
                type="password"
                autoComplete="new-password"
                placeholder={t("Create a password")}
                value={registerData.password}
                error={registerErrors.password}
                onChange={(event) =>
                  updateRegisterField("password", event.target.value)
                }
                icon={LockKeyhole}
              />
              <AuthField
                id="confirmPassword"
                label={t("Confirm password")}
                type="password"
                autoComplete="new-password"
                placeholder={t("Confirm your password")}
                value={registerData.confirmPassword}
                error={registerErrors.confirmPassword}
                onChange={(event) =>
                  updateRegisterField("confirmPassword", event.target.value)
                }
                icon={LockKeyhole}
              />
              <Button
                type="submit"
                className="h-11 w-full"
                disabled={registerMutation.isPending}
              >
                {t("Create account")}
              </Button>
              {registerMutation.isError && (
                <p className="text-sm text-destructive" role="alert">
                  {t("Register Error")}
                </p>
              )}
            </form>
          </TabsContent>
        </Tabs>
        {stage === "forgot-email" ? (
          <form onSubmit={handleForgotPasswordSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <label htmlFor="reset-email" className="text-sm font-medium">
                {t("Email")}
              </label>
              <Input
                id="reset-email"
                name="email"
                type="email"
                autoComplete="email"
                placeholder={t("Email placeholder")}
                required
                value={resetEmail}
                onChange={(event) => setResetEmail(event.target.value)}
                className="h-11"
              />
            </div>
            <Button className="h-11 w-full" type="submit">
              {t("Send reset code")}
            </Button>
            <Button
              className="w-full"
              type="button"
              variant="ghost"
              onClick={leaveCodeFlow}
            >
              {t("Back to login")}
            </Button>
          </form>
        ) : stage === "register-code" || stage === "forgot-code" ? (
          <form onSubmit={handleCodeSubmit} className="space-y-4" noValidate>
            <div className="space-y-1.5">
              <label
                htmlFor="verification-code"
                className="text-sm font-medium"
              >
                {t("6-digit code")}
              </label>
              <Input
                id="verification-code"
                name="verificationCode"
                type="text"
                inputMode="numeric"
                autoComplete="one-time-code"
                pattern="[0-9]{6}"
                maxLength={6}
                placeholder="000000"
                required
                value={verificationCode}
                className="h-11 text-center text-lg tracking-[0.4em]"
                onChange={(event) => {
                  setVerificationCode(
                    event.target.value.replace(/\D/g, "").slice(0, 6),
                  );
                  setVerificationMessage("");
                }}
              />
            </div>
            <p
              className="text-sm text-muted-foreground"
              role="timer"
              aria-live="off"
            >
              {secondsRemaining > 0
                ? t("Time remaining: {{time}}", {
                    time: formatCountdown(secondsRemaining),
                  })
                : t("This code has expired.")}
            </p>
            <p className="text-sm text-muted-foreground" role="note">
              {t("Email delivery and code verification aren't connected yet.")}
            </p>
            {verificationMessage ? (
              <p className="text-sm text-muted-foreground" role="status">
                {verificationMessage}
              </p>
            ) : null}
            <Button
              className="h-11 w-full"
              type="submit"
              disabled={secondsRemaining === 0 || verificationCode.length !== 6}
            >
              {t("Verify code")}
            </Button>
            <Button
              className="w-full"
              type="button"
              variant="ghost"
              onClick={leaveCodeFlow}
            >
              {t("Back to login")}
            </Button>
          </form>
        ) : null}
      </section>
    </main>
  );
}
