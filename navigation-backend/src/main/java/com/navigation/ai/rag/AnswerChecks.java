package com.navigation.ai.rag;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contrôle de fidélité des chiffres (lutte contre l'hallucination, sans LLM juge).
 *
 * <p>En navigation aérienne, l'erreur la plus grave d'un assistant est un chiffre faux : une RVR,
 * une distance, un horaire, une piste. Après chaque réponse, on extrait tous les nombres qu'elle
 * contient (valeurs, milliers « 2 400 », décimaux, horaires « 22h00 » ou « 22:00 », pistes
 * « 09/27 ») et on vérifie qu'ils figurent dans les données réellement fournies au modèle. Ceux
 * qui n'y figurent pas sont signalés « à vérifier » à l'utilisateur et journalisés.
 *
 * <p>Limites assumées : un nombre écrit en lettres (« quinze ») n'est pas contrôlé ; un calcul
 * légitime (une somme) est signalé à vérifier ; un chiffre présent dans les sources mais attribué
 * au mauvais objet n'est pas détecté.
 */
public final class AnswerChecks {

  private AnswerChecks() {}

  /** Horaires, pistes/références « 09/27 », puis nombres (milliers séparés par espace, décimaux). */
  private static final Pattern NUMBER = Pattern.compile(
      "\\b\\d{1,2}\\s?[h:]\\s?\\d{2}\\b"
          + "|\\b\\d{2,4}/\\d{2}\\b"
          + "|\\d{1,3}(?:[ \\u00A0\\u202F]\\d{3})+(?:[.,]\\d+)?"
          + "|\\d+(?:[.,]\\d+)?");

  /** Numéro de liste en début de ligne (« 1. », « 2) ») : pas une valeur. */
  private static final Pattern LIST_MARKER = Pattern.compile("(?m)^\\s*\\d{1,2}[.)]\\s");

  /** Les nombres de la réponse qui ne figurent pas dans le contexte, dans l'ordre, sans doublon. */
  public static List<String> unsupportedNumbers(String answer, String context) {
    if (answer == null || answer.isBlank()) {
      return List.of();
    }
    Set<String> known = numbersIn(context == null ? "" : context);
    String cleaned = LIST_MARKER.matcher(answer).replaceAll(" ");
    Set<String> unsupported = new LinkedHashSet<>();
    Matcher m = NUMBER.matcher(cleaned);
    while (m.find()) {
      String raw = m.group().strip();
      String n = normalize(raw);
      if (!known.contains(n)) {
        unsupported.add(raw.replaceAll("\\s+", " "));
      }
    }
    return new ArrayList<>(unsupported);
  }

  static Set<String> numbersIn(String text) {
    Set<String> out = new LinkedHashSet<>();
    Matcher m = NUMBER.matcher(text);
    while (m.find()) {
      String n = normalize(m.group().strip());
      out.add(n);
      // « 2 400 » est aussi connu comme « 2400 » ; « 09/27 » aussi comme « 09 » et « 27 ».
      if (n.contains("/")) {
        for (String part : n.split("/")) {
          out.add(stripZeros(part));
        }
      }
    }
    return out;
  }

  /** Forme canonique : sans espaces de milliers, virgule → point, « 22:00 » → « 22h00 », zéros de tête retirés. */
  static String normalize(String raw) {
    String s = raw.replaceAll("[\\s\\u00A0\\u202F]", "").replace(',', '.').toLowerCase();
    if (s.matches("\\d{1,2}[h:]\\d{2}")) {
      String[] p = s.split("[h:]");
      return Integer.parseInt(p[0]) + "h" + p[1];
    }
    if (s.contains("/")) {
      return s;
    }
    return stripZeros(s);
  }

  private static String stripZeros(String s) {
    if (s.contains(".")) {
      String[] p = s.split("\\.", 2);
      String dec = p[1].replaceAll("0+$", "");
      String intPart = p[0].replaceFirst("^0+(?=\\d)", "");
      return dec.isEmpty() ? intPart : intPart + "." + dec;
    }
    return s.replaceFirst("^0+(?=\\d)", "");
  }
}
