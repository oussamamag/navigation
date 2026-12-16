package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.ai.rag.KeyInfoExtractor.Item;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Extraction d'informations clés par règles, sur des textes du corpus de démonstration. */
class KeyInfoExtractorTest {

  private static final String SUP = """
      SUPPLÉMENT AIP — SUP 045/26
      Travaux sur la piste 09/27
      2. Période et horaires
      Du 3 au 28 du mois, chaque nuit de 22h00 à 05h30 UTC.
      - Pendant les travaux de nuit, la piste 09/27 est fermée ; les mouvements sont reportés sur la piste 14/32.
      - La longueur disponible au décollage (TODA) de la piste 14/32 est limitée à 2 400 m.
      Le bureau de piste confirme chaque soir à 21h30 UTC la fermeture effective.
      """;

  private static List<String> values(List<Item> items, String category) {
    return items.stream().filter(i -> i.category().equals(category)).map(Item::value).toList();
  }

  @Test
  void extractsReferencesRunwaysTimesPeriodsAndValues() {
    List<Item> items = KeyInfoExtractor.extract(SUP);

    assertThat(values(items, "Références")).containsExactly("SUP 045/26");
    assertThat(values(items, "Pistes")).containsExactly("09/27", "14/32");
    assertThat(values(items, "Horaires")).containsExactly("22h00 à 05h30 UTC", "21h30 UTC");
    assertThat(values(items, "Dates et périodes")).containsExactly("Du 3 au 28 du mois");
    assertThat(values(items, "Seuils et valeurs")).contains("2 400 m");
  }

  @Test
  void eachValueComesWithTheExcerptItWasFoundIn() {
    Item toda = KeyInfoExtractor.extract(SUP).stream()
        .filter(i -> i.value().equals("2 400 m")).findFirst().orElseThrow();
    assertThat(toda.excerpt()).contains("TODA").contains("2 400 m");
  }

  @Test
  void thresholdsWithUnitsFromTheLowVisibilityProcedure() {
    List<Item> items = KeyInfoExtractor.extract("""
        2.2 Phase active : lorsque la RVR descend sous 550 m, les procédures LVP sont déclarées.
        2.3 Levée : lorsque la RVR repasse au-dessus de 800 m pendant 15 minutes.
        - Espacement augmenté entre arrivées successives : 6 NM minimum.
        Plafond inférieur à 200 ft.
        """);
    assertThat(values(items, "Seuils et valeurs"))
        .contains("550 m", "800 m", "15 minutes", "6 NM", "200 ft");
  }

  @Test
  void responsibilitiesAreExtractedAsRoleAndAction() {
    List<Item> items = KeyInfoExtractor.extract("""
        4. Responsabilités
        - Chef de tour : décide du déclenchement et de la levée des LVP, consigne l'heure dans le journal.
        - Contrôleur sol : vérifie que les zones critiques ILS sont dégagées avant chaque approche.
        - Bureau de piste : enregistre les mouvements retardés et informe les compagnies.
        """);
    assertThat(values(items, "Responsabilités")).containsExactly(
        "Chef de tour → décide du déclenchement et de la levée des LVP, consigne l'heure dans le journal.",
        "Contrôleur sol → vérifie que les zones critiques ILS sont dégagées avant chaque approche.",
        "Bureau de piste → enregistre les mouvements retardés et informe les compagnies.");
  }

  @Test
  void obligationsAndProhibitionsAreExtracted() {
    List<Item> items = KeyInfoExtractor.extract("""
        Tout véhicule circulant côté piste doit être muni d'un macaron d'accès.
        L'accès aux zones réservées est subordonné au port visible d'un titre de circulation.
        Les visiteurs sont accompagnés en permanence par un agent habilité.
        Toute prolongation fait l'objet d'un NOTAM.
        La tour est en service.
        """);
    assertThat(values(items, "Obligations et interdictions")).containsExactly(
        "Tout véhicule circulant côté piste doit être muni d'un macaron d'accès.",
        "L'accès aux zones réservées est subordonné au port visible d'un titre de circulation.",
        "Les visiteurs sont accompagnés en permanence par un agent habilité.",
        "Toute prolongation fait l'objet d'un NOTAM.");
  }

  @Test
  void aHeadingWithAColonIsNotTakenForAResponsibility() {
    List<Item> items = KeyInfoExtractor.extract("Période et horaires : du 3 au 28 du mois.\nObjet : travaux.");
    assertThat(values(items, "Responsabilités")).isEmpty();
  }

  @Test
  void nothingIsInventedFromAnOrdinaryText() {
    assertThat(KeyInfoExtractor.extract("Ce document ne contient aucune donnée chiffrée.")).isEmpty();
    assertThat(KeyInfoExtractor.extract(null)).isEmpty();
  }
}
