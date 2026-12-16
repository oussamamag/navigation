package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

/** L'assistant IA ne cherche que dans les documents publiés (cahier des charges §16.2). */
class DocumentIndexerSearchFilterTest {

  private final VectorStore vectorStore = mock(VectorStore.class);
  private final DocumentRepository documents = mock(DocumentRepository.class);
  private final DocumentIndexer indexer =
      new DocumentIndexer(vectorStore, documents, mock(DocumentStorage.class));

  @Test
  void theSearchIsRestrictedToPublishedDocuments() {
    UUID published1 = UUID.randomUUID();
    UUID published2 = UUID.randomUUID();
    when(documents.findPublishedIds()).thenReturn(List.of(published1, published2));
    when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

    indexer.search("procédure basse visibilité", 4);

    ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
    verify(vectorStore).similaritySearch(request.capture());
    Filter.Expression filter = request.getValue().getFilterExpression();
    assertThat(filter).isNotNull();
    assertThat(filter.type()).isEqualTo(Filter.ExpressionType.IN);
    assertThat(((Filter.Key) filter.left()).key()).isEqualTo("documentId");
    assertThat((List<Object>) ((Filter.Value) filter.right()).value())
        .containsExactlyInAnyOrder(published1.toString(), published2.toString());
    assertThat(request.getValue().getTopK()).isEqualTo(4);
    // Préfixe de tâche attendu par nomic-embed-text pour une question.
    assertThat(request.getValue().getQuery()).isEqualTo("search_query: procédure basse visibilité");
  }

  @Test
  void thePassageShownToTheModelHasNoEmbeddingPrefix() {
    var chunk = new org.springframework.ai.document.Document(
        "search_document: 2.2 Phase active : RVR inférieure à 550 m.");
    assertThat(DocumentIndexer.passageText(chunk)).isEqualTo("2.2 Phase active : RVR inférieure à 550 m.");
    var legacy = new org.springframework.ai.document.Document("Passage indexé avant les préfixes.");
    assertThat(DocumentIndexer.passageText(legacy)).isEqualTo("Passage indexé avant les préfixes.");
  }

  @Test
  void withNoPublishedDocumentNothingIsSearchedSoTheAssistantRefuses() {
    when(documents.findPublishedIds()).thenReturn(List.of());

    assertThat(indexer.search("procédure basse visibilité", 4)).isEmpty();
    verify(vectorStore, never()).similaritySearch(any(SearchRequest.class));
  }
}
