import { render, screen } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";

import Navbar from "../components/feature/Navbar/Navbar";
import { getConversations } from "../apis/messaging";
import type { Conversation } from "../apis/messaging/types";

const { translate } = vi.hoisted(() => ({
  translate: (key: string) => key,
}));

vi.mock("react-i18next", () => ({
  useTranslation: () => [translate],
}));

vi.mock("../apis/messaging", () => ({
  getConversations: vi.fn(),
  MESSAGES_READ_EVENT: "krejto:messages-read",
}));

const conversations: Conversation[] = [
  {
    conversationId: "conversation-1",
    conversatorDTO: {
      id: "user-2",
      fullName: "Arta Krasniqi",
      email: "arta@example.com",
      phoneNumber: null,
      createdAt: "2026-03-01T10:00:00",
    },
    conversatorLastReadAt: null,
    createdAt: "2026-03-01T10:00:00",
    hasUnreadMessages: true,
  },
];

describe("Navbar unread message indicator", () => {
  beforeEach(() => {
    localStorage.setItem("token", "test-token");
    vi.clearAllMocks();
    vi.mocked(getConversations).mockResolvedValue(conversations);
  });

  it("shows a red-dot status for unread conversations", async () => {
    const router = createMemoryRouter([{ path: "/", element: <Navbar /> }], {
      initialEntries: ["/"],
    });
    render(<RouterProvider router={router} />);

    expect(await screen.findByText("Unread messages")).toBeTruthy();
    expect(screen.getByRole("link", { name: /Messages/ })).toBeTruthy();
  });
});
