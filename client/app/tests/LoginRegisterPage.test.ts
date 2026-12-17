import { describe, expect, it } from "vitest";

import {
  validateLoginForm,
  validateRegisterForm,
} from "../routes/LoginRegisterPage/validation";

const translate = (key: string) => key;

describe("Login and registration validation", () => {
  it("requires login credentials", () => {
    expect(validateLoginForm({ email: "  ", password: "" }, translate)).toEqual(
      {
        email: "Email is required.",
        password: "Password is required.",
      },
    );
  });

  it("accepts valid registration details", () => {
    expect(
      validateRegisterForm(
        {
          fullName: "John Doe",
          email: "john@example.com",
          password: "secure123",
          confirmPassword: "secure123",
        },
        translate,
      ),
    ).toEqual({});
  });

  it("reports invalid registration details", () => {
    expect(
      validateRegisterForm(
        {
          fullName: "J",
          email: "not-an-email",
          password: "short",
          confirmPassword: "different",
        },
        translate,
      ),
    ).toEqual({
      fullName: "Full name must be at least 2 characters long.",
      email: "Enter a valid email address.",
      password: "Password must be at least 8 characters long.",
      confirmPassword: "Passwords do not match.",
    });
  });

  it("requires a confirmation password", () => {
    expect(
      validateRegisterForm(
        {
          fullName: "John Doe",
          email: "john@example.com",
          password: "secure123",
          confirmPassword: "",
        },
        translate,
      ),
    ).toEqual({ confirmPassword: "Please confirm your password." });
  });
});
