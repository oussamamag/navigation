package com.navigation.ai.rag;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.StatsInsightResponse;
import com.navigation.statistics.service.StatisticsService;
import com.navigation.statistics.web.StatisticsDtos.CategoryCount;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aide à l'analyse statistique (SPEC §8.8): a narrative read of the traffic statistics for a
 * period — delay/cancellation trends, busiest aircraft/airline/route/hour. Grounded strictly in
 * the real aggregated figures from {@link StatisticsService#overview}: the prompt contains ONLY
 * those numbers (built in {@link #buildContext}), never a free-form request to the model, so it
 * has nothing else to draw on. Same governance as the RAG chat (SPEC §6.2): the exact figures
 * given are persisted for traceability, and this sits behind {@code STATISTICS:READ} like the
 * overview it narrates (not {@code STATISTICS:EXPORT} — it doesn't produce a file).
 */
@Service
public class StatsInsightService {

  private static final String SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Write a short narrative analysis (French, 4 to 8 sentences) of the air-traffic statistics
      given below for the period. Base every statement strictly on these numbers — do NOT invent,
      extrapolate, or cite a figure that is not explicitly given. When you mention a figure, state
      it exactly as given. Point out notable patterns if visible in the data: delay or
      cancellation trends, busiest aircraft types/airlines/routes/hours. If the dataset is empty
      (no flights), say plainly that there is no traffic to analyze for the period.
      """;

  private final StatisticsService statisticsService;
  private final ChatClient chatClient;
  private final AiService aiService;
  private final AiConversationRepository conversations;

  public StatsInsightService(StatisticsService statisticsService,
      ChatClient.Builder chatClientBuilder, AiService aiService,
      AiConversationRepository conversations) {
    this.statisticsService = statisticsService;
    this.chatClient = chatClientBuilder.build();
    this.aiService = aiService;
    this.conversations = conversations;
  }

  @Transactional
  public StatsInsightResponse insight(Instant from, Instant to, String actor) {
    Overview overview = statisticsService.overview(from, to);
    String context = buildContext(overview);

    String narrative = chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(PromptSafety.wrap(context))
        .call()
        .content();

    AiConversation conv = record(from, to, context, narrative, actor);
    return new StatsInsightResponse(conv.getId(), from, to, narrative,
        aiService.provider(), aiService.model());
  }

  /** Même analyse, affichée mot par mot (NDJSON : meta, token…, done). */
  @Transactional
  public void streamInsight(Instant from, Instant to, String actor, RagService.StreamSink sink) {
    Overview overview = statisticsService.overview(from, to);
    String context = buildContext(overview);
    sink.send(java.util.Map.of("type", "meta",
        "provider", aiService.provider(), "model", aiService.model()));
    String narrative = AiStreams.pipe(chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(PromptSafety.wrap(context))
        .stream()
        .content(), sink);
    AiConversation conv = record(from, to, context, narrative, actor);
    sink.send(java.util.Map.of("type", "done", "conversationId", String.valueOf(conv.getId()),
        "unverified", AnswerChecks.unsupportedNumbers(narrative, context)));
  }

  private AiConversation record(Instant from, Instant to, String context, String narrative,
      String actor) {
    AiConversation conv = new AiConversation();
    conv.setKind("STATS_INSIGHT");
    conv.setActor(actor);
    conv.setQuestion("Analyse IA des statistiques ("
        + (from == null ? "début" : from) + " → " + (to == null ? "maintenant" : to) + ")");
    conv.setContext(context);
    conv.setAnswer(narrative);
    conv.setProvider(aiService.provider());
    conv.setModel(aiService.model());
    conversations.save(conv); // nouvelle entité : persistée telle quelle (même instance)
    return conv;
  }

  /** The ONLY material the model receives — real aggregated figures, nothing else. */
  static String buildContext(Overview o) {
    StringBuilder sb = new StringBuilder();
    sb.append("Vols au total : ").append(o.totalFlights()).append('\n');
    sb.append("Retardés : ").append(o.delayed()).append(" (").append(o.delayRatePct()).append(" %)\n");
    sb.append("Retard moyen (sur vols retardés) : ").append(o.avgDelayMinutes()).append(" min\n");
    sb.append("Annulés : ").append(o.cancelled()).append(" (").append(o.cancellationRatePct()).append(" %)\n");
    sb.append("Compagnies distinctes : ").append(o.distinctAirlines()).append('\n');
    appendBreakdown(sb, "Par statut", o.byStatus());
    appendBreakdown(sb, "Par type d'appareil", o.byAircraftType());
    appendBreakdown(sb, "Par compagnie", o.byAirline());
    appendBreakdown(sb, "Par provenance", o.byOrigin());
    appendBreakdown(sb, "Par destination", o.byDestination());
    appendBreakdown(sb, "Par heure (UTC)", o.byHour());
    appendBreakdown(sb, "Par mois", o.monthly());
    return sb.toString();
  }

  private static void appendBreakdown(StringBuilder sb, String label, List<CategoryCount> rows) {
    if (rows.isEmpty()) {
      return;
    }
    sb.append(label).append(" : ")
        .append(rows.stream().map(c -> c.label() + "=" + c.count()).collect(Collectors.joining(", ")))
        .append('\n');
  }
}
