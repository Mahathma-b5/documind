export type Citation = {
  index: number;
  documentId: string;
  documentName: string;
  pageNumber: number;
  snippet: string;
  score: number;
};

export type ChatReply = {
  conversationId: string;
  answer: string;
  citations: Citation[];
  latencyMs: number;
};

export type ConversationSummary = {
  id: string;
  title: string;
  createdAt: string;
};

export type ConversationMessage = {
  id: string;
  role: "USER" | "ASSISTANT";
  content: string;
  citations: Citation[];
  latencyMs: number | null;
  createdAt: string;
};

export type ConversationDetail = {
  id: string;
  title: string;
  createdAt: string;
  messages: ConversationMessage[];
};

export type ChatQuestion = {
  question: string;
  conversationId?: string;
  documentIds?: string[];
};
