export interface MessagingUser {
  id: string;
  fullName: string;
  email: string;
  phoneNumber: string | null;
  createdAt: string;
}

export interface Conversation {
  conversationId: string;
  conversatorDTO: MessagingUser;
  conversatorLastReadAt: string | null;
  createdAt: string;
  hasUnreadMessages: boolean;
}

export interface ConversationMessage {
  messageId: string;
  senderId: string;
  content: string;
  createdAt: string;
}
