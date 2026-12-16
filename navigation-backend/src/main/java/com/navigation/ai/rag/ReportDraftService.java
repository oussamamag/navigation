package com.navigation.ai.rag;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.ReportDraftResponse;
import com.navigation.apron.service.ApronService;
import com.navigation.apron.web.ApronDtos.ApronDailyReportData;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import java.time.LocalDate;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aide à la rédaction de rapports (SPEC §8.8): drafts the narrative section of the bureau-de-piste
 * (apron) daily report. This does NOT replace the existing CSV/PDF/Excel export
 * ({@code ApronService#dailyReportPdf} etc.) — it drafts prose a human reviews and edits before it
 * is used in or alongside that report. Grounded strictly in the real movements/log data for the
 * day (SPEC §6.2): the exact data handed to the model is also persisted (traceable), and gated by
 * the same {@code APRON:READ} permission as the report exports.
 */
@Service
public class ReportDraftService {

  private static final String SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Draft the narrative section of a bureau-de-piste (apron) shift/daily report, in French,
      using ONLY the structured data given below (the scheduled-movements count and the log
      entries). Do NOT invent any figure, flight number, time, agent name or event that is not
      explicitly listed. Mention the exact figures you were given. If there are no log entries,
      say explicitly that nothing notable was reported for the period rather than inventing
      content. This is a DRAFT for a human to review and edit — end with a short reminder of that.
      """;

  private final ApronService apronService;
  private final ChatClient chatClient;
  private final AiService aiService;
  private final AiConversationRepository conversations;

  public ReportDraftService(ApronService apronService, ChatClient.Builder chatClientBuilder,
      AiService aiService, AiConversationRepository conversations) {
    this.apronService = apronService;
    this.chatClient = chatClientBuilder.build();
    this.aiService = aiService;
    this.conversations = conversations;
  }

  @Transactional
  public ReportDraftResponse draftApronReport(LocalDate date, String actor) {
    ApronDailyReportData data = apronService.dailyReportData(date);
    String context = buildContext(data);

    String draft = chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(PromptSafety.wrap(context))
        .call()
        .content();

    AiConversation conv = record(data, context, draft, actor);
    return new ReportDraftResponse(conv.getId(), data.day(), data.movements(),
        data.entries().size(), draft, aiService.provider(), aiService.model());
  }

  /** Même brouillon, affiché mot par mot (NDJSON : meta, token…, done). */
  @Transactional
  public void streamDraft(LocalDate date, String actor, RagService.StreamSink sink) {
    ApronDailyReportData data = apronService.dailyReportData(date);
    String context = buildContext(data);
    sink.send(java.util.Map.of("type", "meta", "date", data.day().toString(),
        "movements", data.movements(), "entryCount", data.entries().size(),
        "provider", aiService.provider(), "model", aiService.model()));
    String draft = AiStreams.pipe(chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(PromptSafety.wrap(context))
        .stream()
        .content(), sink);
    AiConversation conv = record(data, context, draft, actor);
    sink.send(java.util.Map.of("type", "done", "conversationId", String.valueOf(conv.getId()),
        "unverified", AnswerChecks.unsupportedNumbers(draft, context)));
  }

  private AiConversation record(ApronDailyReportData data, String context, String draft,
      String actor) {
    AiConversation conv = new AiConversation();
    conv.setKind("REPORT_DRAFT");
    conv.setActor(actor);
    conv.setQuestion("Brouillon du rapport bureau de piste du " + data.day());
    conv.setContext(context);
    conv.setAnswer(draft);
    conv.setProvider(aiService.provider());
    conv.setModel(aiService.model());
    conversations.save(conv); // nouvelle entité : persistée telle quelle (même instance)
    return conv;
  }

  private static String buildContext(ApronDailyReportData data) {
    StringBuilder sb = new StringBuilder();
    sb.append("Date : ").append(data.day()).append('\n');
    sb.append("Mouvements programmés : ").append(data.movements()).append('\n');
    sb.append("Entrées de journal (").append(data.entries().size()).append(") :\n");
    for (ApronLogResponse e : data.entries()) {
      sb.append("- [").append(e.occurredAt()).append("] ")
          .append(e.category()).append('/').append(e.severity());
      if (e.flightNumber() != null && !e.flightNumber().isBlank()) {
        sb.append(" · vol ").append(e.flightNumber());
      }
      sb.append(" : ").append(e.message());
      if (e.loggedBy() != null) {
        sb.append(" (agent : ").append(e.loggedBy()).append(')');
      }
      if (e.coordinationStatus() != null) {
        sb.append(" [coordination → ").append(e.coordinationTarget())
            .append(" : ").append(e.coordinationStatus()).append(']');
      }
      sb.append('\n');
    }
    return sb.toString();
  }
}
