export interface AiInfo {
  provider: string;
  model: string;
}

export interface SourceRef {
  documentId: string;
  title: string;
  version: number;
}

export interface AskResponse {
  conversationId: string;
  answer: string;
  sources: SourceRef[];
  provider: string;
  model: string;
}

/** One line of the progressive answer (POST /api/v1/ai/ask/stream, NDJSON). */
export type AiStreamEvent =
  | { type: 'meta'; sources: SourceRef[]; threadId: string; provider: string; model: string }
  | { type: 'token'; text: string }
  | { type: 'done'; conversationId: string; threadId?: string; unverified?: string[] }
  | { type: 'error'; message: string };

/** One line of a progressive summary / report draft / statistics narrative (NDJSON). The meta
 * event carries the feature's own fields (date, movements, documentTitle, truncated…). */
export type AiGenerationEvent =
  | ({ type: 'meta'; provider: string; model: string } & Record<string, unknown>)
  | { type: 'token'; text: string }
  | { type: 'done'; conversationId: string; unverified?: string[] }
  | { type: 'error'; message: string };

/** One of my assistant conversations (GET /api/v1/ai/threads). */
export interface ThreadSummary {
  threadId: string;
  title: string;
  exchanges: number;
  lastAt: string;
}

/** One exchange of a reopened conversation (GET /api/v1/ai/threads/{id}). */
export interface ThreadExchange {
  conversationId: string;
  question: string;
  answer: string;
  synthesis: boolean;
  sources: SourceRef[];
  createdAt: string;
}

export interface QAEntry {
  question: string;
  answer: string;
  sources: SourceRef[];
  loading: boolean;
  /** True while the answer is still arriving word by word. */
  streaming?: boolean;
  /** Figures of the answer not found in the sources given to the model (to be checked). */
  unverified?: string[];
  error?: boolean;
  errorMessage?: string;
  /** True when this entry was asked in "synthesis" mode (SPEC §8.8), not the quick Q&A. */
  synthesis?: boolean;
}

/** SPEC §8.8 "aide à la rédaction de rapports" — AI-drafted narrative for the apron daily report.
 * A DRAFT: the human reviews/edits it before it is used anywhere near the published report. */
export interface ReportDraftResponse {
  conversationId: string;
  date: string;
  movements: number;
  entryCount: number;
  draft: string;
  provider: string;
  model: string;
  /** Figures of the draft not found in the day's data (to be checked). */
  unverified?: string[];
}

/** SPEC §8.8 "aide à l'analyse statistique" — narrative read of the traffic statistics for a
 * period, grounded strictly in the aggregated figures (never invented). */
export interface StatsInsightResponse {
  conversationId: string;
  from: string | null;
  to: string | null;
  insight: string;
  provider: string;
  model: string;
  /** Figures of the narrative not found in the statistics (to be checked). */
  unverified?: string[];
}

/** SPEC §8.8 "classification automatique de contenus" — a suggested category only; {@code
 * recognized} is false when the model's pick didn't match a real active category, in which case
 * nothing should be pre-selected. */
export interface ClassificationSuggestion {
  conversationId: string;
  suggestedCategoryCode: string | null;
  suggestedCategoryName: string | null;
  rationale: string;
  recognized: boolean;
  provider: string;
  model: string;
}
