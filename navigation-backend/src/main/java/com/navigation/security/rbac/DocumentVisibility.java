package com.navigation.security.rbac;

import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ValidationDelegationRepository;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Qui voit un document non publié (SPEC §3.5, §6.1).
 *
 * <p>Un document en brouillon, en revue, approuvé mais pas encore publié, rejeté ou archivé n'est
 * pas officiel : seuls ceux qui produisent ou valident les documents ({@code DOCUMENTS:CREATE},
 * {@code UPDATE}, {@code VALIDATE}, {@code ADMIN} ou {@code *}) et le titulaire d'une délégation de
 * validation sur ce document le voient. Un simple lecteur ({@code DOCUMENTS:READ}) ne voit que les
 * documents publiés — la même règle que l'assistant IA, qui ne cherche que dans les documents
 * publiés.
 *
 * <p>Utilisé dans {@code @PreAuthorize} ({@code @docVisibility.canRead(#id, authentication)}) pour
 * la fiche, le téléchargement, le résumé et les informations clés, et par les services pour filtrer
 * la liste et la boîte de réception AIS.
 */
@Component("docVisibility")
@RequiredArgsConstructor
public class DocumentVisibility {

  private static final Set<String> SEES_ALL_STATES = Set.of(
      "DOCUMENTS:CREATE", "DOCUMENTS:UPDATE", "DOCUMENTS:VALIDATE", "DOCUMENTS:ADMIN", "*");

  private final DocumentRepository documents;
  private final ValidationDelegationRepository delegations;

  /**
   * Vrai si l'utilisateur voit les documents dans tous les états. Sans authentification (tâche
   * interne, test unitaire du service), aucun filtre : les requêtes HTTP sont toujours
   * authentifiées et passent par {@code @PreAuthorize}.
   */
  public static boolean seesAllStates(Authentication auth) {
    if (auth == null) {
      return true;
    }
    for (GrantedAuthority ga : auth.getAuthorities()) {
      if (SEES_ALL_STATES.contains(ga.getAuthority().toUpperCase())) {
        return true;
      }
    }
    return false;
  }

  /** Même règle, pour l'utilisateur de la requête en cours. */
  public static boolean seesAllStates() {
    return seesAllStates(SecurityContextHolder.getContext().getAuthentication());
  }

  /** Vrai si le document est visible pour l'utilisateur de la requête en cours (hors délégation). */
  public static boolean isVisible(Document d) {
    return d.getValidationState() == ValidationState.PUBLISHED || seesAllStates();
  }

  /**
   * Règle complète pour un document donné, délégation de validation comprise. Un identifiant
   * inconnu renvoie vrai pour laisser le service répondre « introuvable » (404).
   */
  public boolean canRead(UUID documentId, Authentication auth) {
    if (seesAllStates(auth)) {
      return true;
    }
    return documents.findById(documentId)
        .map(d -> d.getValidationState() == ValidationState.PUBLISHED
            || delegations.hasActiveDelegation(documentId, auth.getName(), LocalDate.now()))
        .orElse(true);
  }
}
