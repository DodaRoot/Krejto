import type { Conversation, ConversationMessage } from "./types";

const API_URL = "http://localhost:3000/api/v1/messaging";
export const MESSAGES_READ_EVENT = "krejto:messages-read";

function authHeaders(): HeadersInit {
  const token = localStorage.getItem("token");
  if (!token) {
    throw new Error("Sign in to use messaging.");
  }

  return {
    Authorization: `Bearer ${token}`,
    "Content-Type": "application/json",
  };
}

async function readResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    const message = await response.text();
    throw new Error(message || `Messaging request failed (${response.status})`);
  }

  return (await response.json()) as T;
}

export async function getConversations(): Promise<Conversation[]> {
  const response = await fetch(`${API_URL}/getConversations`, {
    headers: authHeaders(),
  });
  return readResponse<Conversation[]>(response);
}

export async function getConversationMessages(
  conversationId: string,
): Promise<ConversationMessage[]> {
  const response = await fetch(
    `${API_URL}/getMessagesByConversation?conversationId=${encodeURIComponent(conversationId)}`,
    { headers: authHeaders() },
  );
  const messages = await readResponse<ConversationMessage[]>(response);
  window.dispatchEvent(new Event(MESSAGES_READ_EVENT));
  return messages;
}

export async function createConversation(
  conversatorId: string,
): Promise<Conversation> {
  const response = await fetch(`${API_URL}/newConversation`, {
    method: "POST",
    headers: authHeaders(),
    body: JSON.stringify({ conversatorId }),
  });
  return readResponse<Conversation>(response);
}

export async function sendConversationMessage(
  conversationId: string,
  content: string,
): Promise<ConversationMessage> {
  const response = await fetch(`${API_URL}/newMessageInConversation`, {
    method: "POST",
    headers: authHeaders(),
    body: JSON.stringify({ conversationId, content }),
  });
  return readResponse<ConversationMessage>(response);
}
