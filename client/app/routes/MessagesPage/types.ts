import type {
  Conversation,
  ConversationMessage,
} from "../../apis/messaging/types";

export interface ConversationListProps {
  conversations: Conversation[];
  selectedId: string | null;
  isFiltered: boolean;
  readConversationIds: Set<string>;
  onSelect: (id: string) => void;
}

export interface MessageBubbleProps {
  message: ConversationMessage;
  isMine: boolean;
  isSeen: boolean;
}

export interface ChatHeaderProps {
  conversation: Conversation;
  onBack?: () => void;
}

export interface ChatViewProps {
  conversation: Conversation | null;
  messages: ConversationMessage[];
  isLoading: boolean;
  error: string | null;
  sendError: string | null;
  isSending: boolean;
  draft: string;
  onDraftChange: (draft: string) => void;
  onSend: (content: string) => Promise<void>;
  onBack?: () => void;
}
