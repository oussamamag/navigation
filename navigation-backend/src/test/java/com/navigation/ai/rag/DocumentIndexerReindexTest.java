package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;

class DocumentIndexerReindexTest {

  @Test
  void aDocumentWhoseFileIsMissingDoesNotStopTheReindexOfTheOthers() {
    VectorStore vectorStore = mock(VectorStore.class);
    DocumentRepository documents = mock(DocumentRepository.class);
    DocumentStorage storage = mock(DocumentStorage.class);
    DocumentIndexer indexer = spy(new DocumentIndexer(vectorStore, documents, storage));

    UUID missing = UUID.randomUUID();
    UUID present = UUID.randomUUID();
    var docMissing = mock(com.navigation.documents.domain.Document.class);
    var docPresent = mock(com.navigation.documents.domain.Document.class);
    when(docMissing.getId()).thenReturn(missing);
    when(docPresent.getId()).thenReturn(present);
    when(documents.findAll()).thenReturn(List.of(docMissing, docPresent));

    // Le fichier du premier document est absent : l'indexation lève une exception.
    doThrow(new IllegalStateException("fichier absent")).when(indexer).index(missing);

    int indexed = indexer.reindexAll();

    assertThat(indexed).isEqualTo(1);
    verify(indexer).index(present);
  }
}
