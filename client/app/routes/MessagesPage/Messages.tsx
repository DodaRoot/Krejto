import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Send, Search, ArrowLeft, Eye } from "lucide-react";
import { Link, useSearchParams } from "react-router";
import { Button } from "../../components/ui/button";
import { Input } from "../../components/ui/input";
import { Avatar, AvatarFallback } from "../../components/ui/avatar";
import {
  getConversationMessages,
  getConversations,
  sendConversationMessage,
} from "../../apis/messaging";
import type {
  Conversation,
  ConversationMessage,
} from "../../apis/messaging/types";
import type {
  ChatHeaderProps,
  ChatViewProps,
  ConversationListProps,
  MessageBubbleProps,
} from "./types";

function formatTimestamp(timestamp: string): string {
  const date = new Date(timestamp);
  return Number.isNaN(date.getTime()) ? timestamp : date.toLocaleString();
}

function ConversationList({
  conversations,
  selectedId,
  isFiltered,
  readConversationIds,
  onSelect,
}: ConversationListProps) {
  const [t] = useTranslation();

  if (conversations.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center h-full p-4 text-center">
        <p className="text-muted-foreground">
          {t(isFiltered ? "No matching conversations" : "No conversations")}
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-2 p-3">
      {conversations.map((conversation) => (
        <button
          key={conversation.conversationId}
          onClick={() => onSelect(conversation.conversationId)}
          className={`w-full flex items-center gap-3 p-3 rounded-lg transition-colors ${
            selectedId === conversation.conversationId
              ? "bg-primary/10 border border-primary/30"
              : "hover:bg-muted border border-transparent"
          }`}
        >
          <Avatar className="h-10 w-10 shrink-0">
            <AvatarFallback>
              {conversation.conversatorDTO.fullName.split(" ")[0]?.[0] ?? ""}
            </AvatarFallback>
          </Avatar>

          <div className="flex-1 min-w-0 text-left">
            <h3 className="text-sm font-medium truncate">
              {conversation.conversatorDTO.fullName}
            </h3>
            <p className="text-xs text-muted-foreground truncate">
              {t("Conversation started")}:{" "}
              {formatTimestamp(conversation.createdAt)}
            </p>
          </div>
          {conversation.hasUnreadMessages &&
            !readConversationIds.has(conversation.conversationId) && (
              <span
                role="img"
                aria-label={t("Unread messages")}
                className="size-2 shrink-0 rounded-full bg-red-500"
              />
            )}
        </button>
      ))}
    </div>
  );
}

function MessageBubble({ message, isMine, isSeen }: MessageBubbleProps) {
  const [t] = useTranslation();

  return (
    <div
      className={`flex gap-2 mb-4 ${isMine ? "justify-end" : "justify-start"}`}
    >
      <div
        className={`max-w-xs px-4 py-2 rounded-lg ${
          isMine
            ? "bg-primary text-primary-foreground rounded-br-none"
            : "bg-muted text-foreground rounded-bl-none"
        }`}
      >
        <p className="text-sm break-words">{message.content}</p>
        <time
          className={`text-xs mt-1 block ${
            isMine ? "text-primary-foreground/70" : "text-muted-foreground"
          }`}
          dateTime={message.createdAt}
        >
          {formatTimestamp(message.createdAt)}
        </time>
        {isMine && isSeen && (
          <span
            className="mt-1 flex justify-end"
            role="img"
            aria-label={t("Seen")}
          >
            <Eye
              aria-hidden="true"
              className="size-3 text-primary-foreground/70"
            />
          </span>
        )}
      </div>
    </div>
  );
}

function ChatHeader({ conversation, onBack }: ChatHeaderProps) {
  return (
    <div className="flex items-center gap-3 p-4 border-b border-border bg-background">
      {onBack && (
        <button
          onClick={onBack}
          className="md:hidden p-1 hover:bg-muted rounded-lg transition-colors"
          aria-label="Back"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
      )}
      <Avatar className="h-10 w-10">
        <AvatarFallback>
          {conversation.conversatorDTO.fullName.split(" ")[0]?.[0] ?? ""}
        </AvatarFallback>
      </Avatar>
      <div className="flex-1">
        <h2 className="text-sm font-semibold">
          {conversation.conversatorDTO.fullName}
        </h2>
      </div>
    </div>
  );
}

function ChatView({
  conversation,
  messages,
  isLoading,
  error,
  sendError,
  isSending,
  draft,
  onDraftChange,
  onSend,
  onBack,
}: ChatViewProps) {
  const [t] = useTranslation();
  const lastSeenMessageId = (() => {
    if (!conversation?.conversatorLastReadAt) {
      return null;
    }

    const lastReadTime = Date.parse(conversation.conversatorLastReadAt);
    if (!Number.isFinite(lastReadTime)) {
      return null;
    }

    return [...messages]
      .reverse()
      .find(
        (message) =>
          message.senderId !== conversation.conversatorDTO.id &&
          Date.parse(message.createdAt) <= lastReadTime,
      )?.messageId;
  })();

  if (!conversation) {
    return (
      <div className="flex flex-col items-center justify-center h-full p-4 text-center bg-background">
        <p className="text-muted-foreground">{t("Select a conversation")}</p>
      </div>
    );
  }

  return (
    <div className="flex flex-col h-full bg-background">
      <ChatHeader conversation={conversation} onBack={onBack} />

      <div className="flex-1 overflow-y-auto p-4 space-y-4">
        {isLoading ? (
          <p className="text-sm text-muted-foreground">{t("Loading...")}</p>
        ) : error ? (
          <p className="text-sm text-destructive" role="alert">
            {error}
          </p>
        ) : messages.length > 0 ? (
          messages.map((message) => (
            <MessageBubble
              key={message.messageId}
              message={message}
              isMine={message.senderId !== conversation.conversatorDTO.id}
              isSeen={message.messageId === lastSeenMessageId}
            />
          ))
        ) : (
          <p className="text-sm text-muted-foreground">
            {t("No messages yet")}
          </p>
        )}
      </div>

      <form
        className="border-t border-border p-4 bg-background"
        onSubmit={(event) => {
          event.preventDefault();
          void onSend(draft);
        }}
      >
        <div className="flex gap-2 items-end">
          <Input
            aria-label={t("Type a message")}
            placeholder={t("Type a message")}
            className="flex-1"
            maxLength={2000}
            value={draft}
            onChange={(event) => onDraftChange(event.target.value)}
            disabled={isSending}
          />
          <Button
            type="submit"
            size="icon"
            variant="ghost"
            aria-label={t("Send")}
            disabled={isSending || !draft.trim()}
          >
            <Send className="h-4 w-4" />
          </Button>
        </div>
      </form>
      {sendError && (
        <p className="px-4 pb-4 text-sm text-destructive" role="alert">
          {sendError}
        </p>
      )}
    </div>
  );
}

export default function Messages() {
  const [t] = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const selectedId = searchParams.get("conversationId");
  const [token, setToken] = useState<string | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [readConversationIds, setReadConversationIds] = useState<Set<string>>(
    () => new Set(),
  );
  const [messages, setMessages] = useState<ConversationMessage[]>([]);
  const [searchQuery, setSearchQuery] = useState("");
  const [isLoadingConversations, setIsLoadingConversations] = useState(true);
  const [isLoadingMessages, setIsLoadingMessages] = useState(false);
  const [isSending, setIsSending] = useState(false);
  const [draft, setDraft] = useState("");
  const [conversationsError, setConversationsError] = useState<string | null>(
    null,
  );
  const [messagesError, setMessagesError] = useState<string | null>(null);
  const [sendError, setSendError] = useState<string | null>(null);
  const [isChatOpenMobile, setIsChatOpenMobile] = useState(
    () => selectedId !== null,
  );

  useEffect(() => {
    setToken(localStorage.getItem("token"));
    setAuthReady(true);
  }, []);

  useEffect(() => {
    if (!authReady || !token) {
      setIsLoadingConversations(false);
      return;
    }

    let cancelled = false;
    let timeout: ReturnType<typeof setTimeout> | undefined;

    const loadConversations = async (initialLoad = false) => {
      if (initialLoad) {
        setIsLoadingConversations(true);
      }

      try {
        const response = await getConversations();
        if (!cancelled) {
          setConversations(response);
          setReadConversationIds((currentIds) => {
            if (
              !response.some(
                (conversation) =>
                  conversation.hasUnreadMessages &&
                  currentIds.has(conversation.conversationId),
              )
            ) {
              return currentIds;
            }

            const updatedIds = new Set(currentIds);
            response.forEach((conversation) => {
              if (conversation.hasUnreadMessages) {
                updatedIds.delete(conversation.conversationId);
              }
            });
            return updatedIds;
          });
          setConversationsError(null);
        }
      } catch (requestError: unknown) {
        if (!cancelled) {
          setConversationsError(
            requestError instanceof Error
              ? requestError.message
              : t("Unable to load conversations."),
          );
        }
      } finally {
        if (!cancelled) {
          if (initialLoad) {
            setIsLoadingConversations(false);
          }
          timeout = setTimeout(() => void loadConversations(), 15000);
        }
      }
    };

    void loadConversations(true);

    return () => {
      cancelled = true;
      clearTimeout(timeout);
    };
  }, [authReady, t, token]);

  useEffect(() => {
    if (!selectedId && conversations.length > 0) {
      setSearchParams(
        { conversationId: conversations[0].conversationId },
        { replace: true },
      );
    }
  }, [conversations, selectedId, setSearchParams]);

  const selectedConversation =
    conversations.find(
      (conversation) => conversation.conversationId === selectedId,
    ) ?? null;
  const selectedConversationId = selectedConversation?.conversationId ?? null;
  const normalizedSearchQuery = searchQuery.trim().toLocaleLowerCase();
  const filteredConversations = conversations.filter((conversation) =>
    `${conversation.conversatorDTO.fullName} ${conversation.conversatorDTO.email}`
      .toLocaleLowerCase()
      .includes(normalizedSearchQuery),
  );

  useEffect(() => {
    if (!token || !selectedConversationId || isLoadingConversations) {
      setMessages([]);
      setIsLoadingMessages(false);
      setMessagesError(null);
      return;
    }

    let cancelled = false;
    setMessages([]);
    setMessagesError(null);
    setSendError(null);
    setIsLoadingMessages(true);
    getConversationMessages(selectedConversationId)
      .then((response) => {
        if (!cancelled) {
          setMessages(
            [...response].sort((a, b) =>
              a.createdAt.localeCompare(b.createdAt),
            ),
          );
          setReadConversationIds((currentIds) =>
            new Set(currentIds).add(selectedConversationId),
          );
        }
      })
      .catch((requestError: unknown) => {
        if (!cancelled) {
          setMessagesError(
            requestError instanceof Error
              ? requestError.message
              : t("Unable to load messages."),
          );
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsLoadingMessages(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [isLoadingConversations, selectedConversationId, t, token]);

  const handleSelectConversation = (id: string) => {
    setSearchParams({ conversationId: id });
    setIsChatOpenMobile(true);
  };

  const handleSend = async (content: string) => {
    if (!selectedConversation || !content.trim()) {
      return;
    }

    setIsSending(true);
    setSendError(null);
    try {
      const message = await sendConversationMessage(
        selectedConversation.conversationId,
        content.trim(),
      );
      setMessages((currentMessages) =>
        [...currentMessages, message].sort((a, b) =>
          a.createdAt.localeCompare(b.createdAt),
        ),
      );
      setDraft("");
    } catch (requestError: unknown) {
      setSendError(
        requestError instanceof Error
          ? requestError.message
          : t("Unable to send message."),
      );
    } finally {
      setIsSending(false);
    }
  };

  if (!authReady) {
    return <p className="p-6 text-muted-foreground">{t("Loading...")}</p>;
  }

  if (!token) {
    return (
      <div className="mx-auto flex max-w-xl flex-col items-center gap-4 py-12 text-center">
        <h1 className="text-2xl font-semibold">{t("Inbox")}</h1>
        <p className="text-muted-foreground">
          {t("Sign in to view messages.")}
        </p>
        <Button asChild>
          <Link to="/loginOrRegister">{t("Login")}</Link>
        </Button>
      </div>
    );
  }

  return (
    <div className="w-full grid grid-cols-1 md:grid-cols-3 h-[calc(100vh-120px)] gap-4 p-4">
      <div
        className={`md:col-span-1 bg-background shadow rounded-lg overflow-hidden flex flex-col ${
          isChatOpenMobile ? "hidden md:flex" : "flex"
        }`}
      >
        <div className="p-4 border-b border-border">
          <h1 className="text-lg font-semibold mb-3">{t("Inbox")}</h1>
          <div className="relative">
            <Search className="absolute left-2 top-2.5 h-4 w-4 text-muted-foreground" />
            <Input
              type="search"
              aria-label={t("Search conversations")}
              placeholder={t("Search")}
              className="pl-8"
              value={searchQuery}
              onChange={(event) => setSearchQuery(event.target.value)}
            />
          </div>
        </div>
        <div className="flex-1 overflow-y-auto">
          {isLoadingConversations && conversations.length === 0 ? (
            <p className="p-4 text-sm text-muted-foreground">
              {t("Loading conversations...")}
            </p>
          ) : conversationsError && conversations.length === 0 ? (
            <p className="p-4 text-sm text-destructive" role="alert">
              {conversationsError}
            </p>
          ) : (
            <>
              {conversationsError && (
                <p className="px-3 pt-2 text-sm text-destructive" role="alert">
                  {conversationsError}
                </p>
              )}
              <ConversationList
                conversations={filteredConversations}
                selectedId={selectedId}
                isFiltered={normalizedSearchQuery.length > 0}
                readConversationIds={readConversationIds}
                onSelect={handleSelectConversation}
              />
            </>
          )}
        </div>
      </div>

      <div
        className={`md:col-span-2 bg-background shadow rounded-lg overflow-hidden flex flex-col ${
          isChatOpenMobile ? "flex" : "hidden md:flex"
        }`}
      >
        {selectedId && !isLoadingConversations && !selectedConversation ? (
          <p className="m-auto p-4 text-center text-muted-foreground">
            {t("Conversation not found")}
          </p>
        ) : (
          <ChatView
            conversation={selectedConversation}
            messages={messages}
            isLoading={isLoadingMessages}
            error={messagesError}
            sendError={sendError}
            isSending={isSending}
            draft={draft}
            onDraftChange={setDraft}
            onSend={handleSend}
            onBack={() => setIsChatOpenMobile(false)}
          />
        )}
      </div>
    </div>
  );
}
