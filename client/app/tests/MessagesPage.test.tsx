import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";

import Messages from "../routes/MessagesPage/Messages";
import {
  getConversationMessages,
  getConversations,
  sendConversationMessage,
} from "../apis/messaging";
import type {
  Conversation,
  ConversationMessage,
} from "../apis/messaging/types";

const { translate } = vi.hoisted(() => ({
  translate: (key: string) => key,
}));

vi.mock("react-i18next", () => ({
  useTranslation: () => [translate],
}));

vi.mock("../apis/messaging", () => ({
  getConversationMessages: vi.fn(),
  getConversations: vi.fn(),
  sendConversationMessage: vi.fn(),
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
    hasUnreadMessages: false,
  },
  {
    conversationId: "conversation-2",
    conversatorDTO: {
      id: "user-3",
      fullName: "Blerim Gashi",
      email: "blerim@example.com",
      phoneNumber: null,
      createdAt: "2026-03-02T10:00:00",
    },
    conversatorLastReadAt: null,
    createdAt: "2026-03-02T10:00:00",
    hasUnreadMessages: true,
  },
];

const messages: ConversationMessage[] = [
  {
    messageId: "message-1",
    senderId: "user-1",
    content: "Hello from the API",
    createdAt: "2026-03-01T10:05:00",
  },
];

function renderMessages() {
  return render(
    <MemoryRouter>
      <Messages />
    </MemoryRouter>,
  );
}

describe("Messages page", () => {
  beforeEach(() => {
    localStorage.setItem("token", "test-token");
    vi.clearAllMocks();
    vi.mocked(getConversations).mockResolvedValue(conversations);
    vi.mocked(getConversationMessages).mockResolvedValue(messages);
  });

  it("loads the inbox and selected conversation from the messaging API", async () => {
    renderMessages();

    expect(await screen.findByRole("heading", { name: "Inbox" })).toBeTruthy();
    expect(
      await screen.findByRole("heading", { name: "Arta Krasniqi" }),
    ).toBeTruthy();
    expect(await screen.findByText("Hello from the API")).toBeTruthy();
    expect(getConversations).toHaveBeenCalledOnce();
    expect(getConversationMessages).toHaveBeenCalledWith("conversation-1");
  });

  it("sends a message to the selected conversation", async () => {
    const sentMessage: ConversationMessage = {
      messageId: "message-2",
      senderId: "user-1",
      content: "A new message",
      createdAt: "2026-03-01T10:06:00",
    };
    vi.mocked(sendConversationMessage).mockResolvedValue(sentMessage);

    renderMessages();

    const input = await screen.findByRole("textbox", {
      name: "Type a message",
    });
    fireEvent.change(input, { target: { value: "A new message" } });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));

    expect(sendConversationMessage).toHaveBeenCalledWith(
      "conversation-1",
      "A new message",
    );
    expect(await screen.findByText("A new message")).toBeTruthy();
    await waitFor(() => expect((input as HTMLInputElement).value).toBe(""));
  });

  it("filters conversations by contact name and email", async () => {
    renderMessages();

    const search = await screen.findByRole("searchbox", {
      name: "Search conversations",
    });
    fireEvent.change(search, { target: { value: "blerim@example.com" } });

    expect(
      await screen.findByRole("heading", { name: "Blerim Gashi" }),
    ).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Arta Krasniqi/ })).toBeNull();
  });

  it("shows unread status on the conversation that has a new message", async () => {
    renderMessages();

    const unreadIndicator = await screen.findByRole("img", {
      name: "Unread messages",
    });
    expect(unreadIndicator.closest("button")?.textContent).toContain(
      "Blerim Gashi",
    );
  });

  it("shows seen status on the latest outgoing message read by the contact", async () => {
    vi.mocked(getConversations).mockResolvedValue([
      {
        ...conversations[0],
        conversatorLastReadAt: "2026-03-01T10:06:00",
      },
      conversations[1],
    ]);

    renderMessages();

    expect(await screen.findByRole("img", { name: "Seen" })).toBeTruthy();
  });
});
