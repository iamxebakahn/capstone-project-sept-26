package service;

import dev.zeba.productcatalogservice.dto.CategorySummaryDto;
import dev.zeba.productcatalogservice.model.enums.State;
import dev.zeba.productcatalogservice.repository.CategoryRepository;
import dev.zeba.productcatalogservice.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CategoryServiceTests {
    @Mock private CategoryRepository categoryRepository;
    @InjectMocks private CategoryService categoryService;

    @Test
    void getAvgPrice_returnsTheRepositoryNumberForThatExactName() {
        when(categoryRepository.findAvgPriceForCategory("groceries")).thenReturn(12.5);

        assertThat(categoryService.getAvgPriceForCategory("groceries")).isEqualTo(12.5);
    }

    @Test
    void getAvgPrice_unknownCategory_returnsNullSoTheControllerCanSay404() {
        when(categoryRepository.findAvgPriceForCategory("nope")).thenReturn(null);

        assertThat(categoryService.getAvgPriceForCategory("nope")).isNull();
    }

    @Test
    void getCategorySummaries_countsOnlyActiveProducts() {
        List<CategorySummaryDto> summaries = List.of(new CategorySummaryDto("groceries", 12L));
        when(categoryRepository.findCategorySummaries(State.ACTIVE)).thenReturn(summaries);

        assertThat(categoryService.getCategorySummaries()).isEqualTo(summaries);

        verify(categoryRepository).findCategorySummaries(State.ACTIVE);
    }
}