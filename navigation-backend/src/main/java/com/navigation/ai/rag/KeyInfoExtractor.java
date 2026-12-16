package com.navigation.ai.rag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extraction d'informations clés d'un document (cahier des charges §16.1), par règles.
 *
 * <p>Choix volontaire : des expressions régulières propres au domaine aéronautique plutôt que le
 * LLM. Le petit modèle local produit mal une sortie structurée et pourrait inventer un chiffre ;
 * les règles sont déterministes, instantanées, sans hallucination possible, et chaque valeur est
 * montrée avec l'extrait d'où elle vient, pour que l'humain vérifie. C'est une reconnaissance
 * d'entités simple, limitée aux catégories ci-dessous.
 */
public final class KeyInfoExtractor {

  private KeyInfoExtractor() {}

  /** Une information trouvée : catégorie, valeur, et l'extrait du texte qui la contient. */
  public record Item(String category, String value, String excerpt) {}

  static final int MAX_PER_CATEGORY = 12;
  private static final int EXCERPT_CHARS = 110;

  private static final String MONTHS =
      "janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre";

  /** Ordre d'affichage des catégories. */
  private static final Map<String, List<Pattern>> RULES = new LinkedHashMap<>();

  static {
    RULES.put("Références", List.of(
        Pattern.compile("\\b(?:SUP|AIC|AIP|NOTAM)\\s*(?:[A-Z]{1,2}\\s*)?\\d{1,4}/\\d{2}\\b"),
        Pattern.compile("(?i)\\bnote de service\\s+\\d{1,4}/\\d{2}\\b"),
        Pattern.compile("\\bAIP\\s+AD\\s*\\d(?:\\.\\d)?\\s+[A-Z]{4}\\b")));
    RULES.put("Pistes", List.of(
        Pattern.compile("(?i)\\b(?:piste|pistes|RWY)\\s+(\\d{2}[LRC]?(?:/\\d{2}[LRC]?)?)")));
    RULES.put("Horaires", List.of(
        Pattern.compile("(?i)\\b(?:[01]?\\d|2[0-3])h[0-5]\\d\\s*(?:-|à|a)\\s*(?:[01]?\\d|2[0-3])h[0-5]\\d(?:\\s*UTC)?"),
        Pattern.compile("(?i)\\b(?:[01]?\\d|2[0-3])h[0-5]\\d(?:\\s*UTC)?")));
    RULES.put("Dates et périodes", List.of(
        Pattern.compile("\\b\\d{1,2}/\\d{1,2}/\\d{2,4}\\b"),
        Pattern.compile("(?i)\\b\\d{1,2}(?:er)?\\s+(?:" + MONTHS + ")(?:\\s+\\d{4})?\\b"),
        Pattern.compile("(?i)\\bdu\\s+\\d{1,2}\\s+au\\s+\\d{1,2}(?:\\s+(?:du mois|" + MONTHS + "))?")));
    RULES.put("Seuils et valeurs", List.of(
        Pattern.compile("(?i)\\b\\d+(?:[ .,]\\d+)?\\s*(?:km/h|NM|ft|kt|MHz|m|km|%)(?![\\p{L}])"),
        Pattern.compile("(?i)\\b\\d+\\s*(?:minutes?|min|heures?|jours?|ans|nuits?)\\b")));
    RULES.put("Fréquences radio", List.of(
        Pattern.compile("(?i)\\b1[1-3]\\d[.,]\\d{1,3}\\s*MHz\\b")));
  }

  /** Extrait les informations clés du texte, dédoublonnées, dans l'ordre d'apparition. */
  public static List<Item> extract(String text) {
    List<Item> out = new ArrayList<>();
    if (text == null || text.isBlank()) {
      return out;
    }
    String normalized = text.replace(' ', ' ');
    for (Map.Entry<String, List<Pattern>> rule : RULES.entrySet()) {
      Map<String, Item> found = new LinkedHashMap<>();
      List<int[]> spans = new ArrayList<>();
      for (Pattern p : rule.getValue()) {
        Matcher m = p.matcher(normalized);
        while (m.find() && found.size() < MAX_PER_CATEGORY) {
          int start = m.start();
          int end = m.end();
          if (overlaps(spans, start, end)) {
            continue; // déjà couvert par une règle plus précise (ex. une plage horaire)
          }
          String value = clean(m.groupCount() > 0 && m.group(1) != null && rule.getKey().equals("Pistes")
              ? m.group(1) : m.group());
          spans.add(new int[] {start, end});
          found.putIfAbsent(value.toLowerCase(), new Item(rule.getKey(), value, excerpt(normalized, start, end)));
        }
      }
      out.addAll(found.values());
    }
    out.addAll(responsibilities(normalized));
    out.addAll(obligations(normalized));
    return out;
  }

  /** Verbes d'action typiques d'une ligne de responsabilité (3e personne du présent). */
  private static final String ACTION_VERBS = "décide|decide|vérifie|verifie|enregistre|confirme|informe|"
      + "signale|consigne|transmet|annonce|coordonne|valide|autorise|assure|contrôle|controle|"
      + "prévient|previent|déclenche|declenche|organise|supervise|suit|gère|gere|applique|diffuse|"
      + "alerte|rédige|redige|approuve|tient";

  /** « Rôle : verbe… » — qui fait quoi (ex. « Chef de tour : décide du déclenchement des LVP »). */
  private static final Pattern RESPONSIBILITY = Pattern.compile(
      "(?m)^[\\s\\-•*]*([\\p{Lu}][\\p{L}'’ \\-]{2,40}?)\\s*:\\s*((?:" + ACTION_VERBS + ")\\b[^\\n]*)$");

  /** Phrases d'obligation ou d'interdiction. */
  private static final Pattern OBLIGATION = Pattern.compile(
      "(?iU)[^.\\n]*\\b(doit|doivent|ne\\s+doit\\s+pas|est\\s+interdit|sont\\s+interdits?|interdiction|"
          + "obligatoire|est\\s+subordonné|est\\s+signalée?|sont\\s+signalés|fait\\s+l'objet\\s+d|"
          + "est\\s+limitée?\\s+à|sont\\s+accompagnés)\\b[^.\\n]*\\.?");

  private static List<Item> responsibilities(String text) {
    Map<String, Item> found = new LinkedHashMap<>();
    Matcher m = RESPONSIBILITY.matcher(text);
    while (m.find() && found.size() < MAX_PER_CATEGORY) {
      String role = clean(m.group(1));
      String action = shorten(clean(m.group(2)), 120);
      String value = role + " → " + action;
      found.putIfAbsent(value.toLowerCase(), new Item("Responsabilités", value, excerpt(text, m.start(1), m.end())));
    }
    return new ArrayList<>(found.values());
  }

  private static List<Item> obligations(String text) {
    Map<String, Item> found = new LinkedHashMap<>();
    Matcher m = OBLIGATION.matcher(text);
    while (m.find() && found.size() < MAX_PER_CATEGORY) {
      String sentence = clean(m.group()).replaceFirst("^[\\-•*\\d.\\s]+", "");
      if (sentence.length() < 15) {
        continue;
      }
      String value = shorten(sentence, 140);
      found.putIfAbsent(value.toLowerCase(), new Item("Obligations et interdictions", value,
          excerpt(text, m.start(), m.end())));
    }
    return new ArrayList<>(found.values());
  }

  private static String shorten(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max).strip() + "…";
  }

  private static boolean overlaps(List<int[]> spans, int start, int end) {
    for (int[] s : spans) {
      if (start < s[1] && end > s[0]) {
        return true;
      }
    }
    return false;
  }

  private static String clean(String s) {
    return s.replaceAll("\\s+", " ").strip();
  }

  /** La ligne (ou phrase) qui contient la valeur, raccourcie autour d'elle. */
  private static String excerpt(String text, int start, int end) {
    int ls = Math.max(text.lastIndexOf('\n', start - 1) + 1, 0);
    int le = text.indexOf('\n', end);
    if (le < 0) {
      le = text.length();
    }
    String line = text.substring(ls, le).strip();
    if (line.length() <= EXCERPT_CHARS) {
      return line;
    }
    int center = (start - ls + end - ls) / 2;
    int from = Math.max(0, center - EXCERPT_CHARS / 2);
    int to = Math.min(line.length(), from + EXCERPT_CHARS);
    return (from > 0 ? "…" : "") + line.substring(from, to).strip() + (to < line.length() ? "…" : "");
  }
}
