package service;

import dev.zeba.productcatalogservice.clients.EmbeddingClient;
import dev.zeba.productcatalogservice.dto.MeaningHitDto;
import dev.zeba.productcatalogservice.dto.SearchRequestDto;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.model.enums.State;
import dev.zeba.productcatalogservice.repository.ProductRepository;
import dev.zeba.productcatalogservice.service.MeaningSearchService;
import dev.zeba.productcatalogservice.service.SearchService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class MeaningSearchServiceTests {
    private final ProductRepository productRepo = mock(ProductRepository.class);
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final SearchService searchService = mock(SearchService.class);
    private final MeaningSearchService meaningSearchService =
            new MeaningSearchService(productRepo, embeddingClient, searchService);

    private Product product(String name, String embedding) {
        Product product = new Product();
        product.setName(name);
        product.setEmbedding(embedding);
        return product;
    }

    @Test
    void search_returnsTheClosestProductsFirst_andSkipsProductsWithoutNumbers() {
        // tiny 2-number "embeddings": the sentence points east, Apple points east, Kiwi nearly east, Rolex north
        when(embeddingClient.embed(List.of("something to eat"), "RETRIEVAL_QUERY"))
                .thenReturn(List.of(new float[]{1f, 0f}));
        when(productRepo.findAllProducts(State.ACTIVE)).thenReturn(List.of(
                product("Rolex", "0,1"),
                product("Kiwi", "0.9,0.1"),
                product("Apple", "1,0"),
                product("Not embedded yet", null)));

        List<MeaningHitDto> hits = meaningSearchService.search("something to eat", 2);

        assertThat(hits).extracting(MeaningHitDto::name).containsExactly("Apple", "Kiwi");
        assertThat(hits.get(0).score()).isCloseTo(1.0, within(1e-6));   // same direction = 1.0
        verifyNoInteractions(searchService);                          // no fallback needed
    }

    @Test
    void search_whenGeminiIsUnreachable_fallsBackToThePlainSearchWithNoScores() {
        when(embeddingClient.embed(any(), any())).thenThrow(new ResourceAccessException("connection refused"));
        when(searchService.search(any(SearchRequestDto.class)))
                .thenReturn(new PageImpl<>(List.of(product("Essence Mascara", null))));

        List<MeaningHitDto> hits = meaningSearchService.search("mascara", 5);

        assertThat(hits).containsExactly(new MeaningHitDto("Essence Mascara", null));
        verify(searchService).search(argThat(request -> "mascara".equals(request.getQuery()) && request.getSize() == 5));
    }
}