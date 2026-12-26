package service;

import dev.zeba.productcatalogservice.clients.EmbeddingClient;
import dev.zeba.productcatalogservice.model.Category;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.model.enums.State;
import dev.zeba.productcatalogservice.repository.ProductRepository;
import dev.zeba.productcatalogservice.service.ProductEmbedder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public class ProductEmbedderTests {
    private final ProductRepository productRepo = mock(ProductRepository.class);
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final ProductEmbedder embedder = new ProductEmbedder(productRepo, embeddingClient);

    @Test
    void run_embedsOnlyProductsWithoutNumbers_andSavesThemAsText() {
        Category groceries = new Category();
        groceries.setName("groceries");

        Product apple = new Product();                 // no numbers yet: must be embedded
        apple.setName("Apple");
        apple.setDescription("Fresh apples");
        apple.setCategory(groceries);

        Product kiwi = new Product();                  // already has numbers: must be skipped
        kiwi.setName("Kiwi");
        kiwi.setEmbedding("0.5,0.5");

        when(productRepo.findAllProducts(State.ACTIVE)).thenReturn(List.of(apple, kiwi));
        when(embeddingClient.embed(List.of("Apple. Fresh apples Category: groceries"), "RETRIEVAL_DOCUMENT"))
                .thenReturn(List.of(new float[]{0.1f, 0.2f}));

        embedder.run(null);

        assertThat(apple.getEmbedding()).isEqualTo("0.1,0.2");
        verify(productRepo).save(apple);
        verify(productRepo, never()).save(kiwi);
    }
}