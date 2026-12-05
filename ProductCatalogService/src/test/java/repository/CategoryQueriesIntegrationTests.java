package repository;

import dev.zeba.productcatalogservice.ProductCatalogServiceApplication;
import dev.zeba.productcatalogservice.dto.CategoryDto;
import dev.zeba.productcatalogservice.dto.CategorySummaryDto;
import dev.zeba.productcatalogservice.dto.ProductDto;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.repository.CategoryRepository;
import dev.zeba.productcatalogservice.repository.ProductRepository;
import dev.zeba.productcatalogservice.service.CategoryService;
import dev.zeba.productcatalogservice.service.StorageProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

@SpringBootTest(classes = ProductCatalogServiceApplication.class)
@ActiveProfiles("test")
public class CategoryQueriesIntegrationTests {
    @Autowired private StorageProductService productService;
    @Autowired private CategoryService categoryService;
    @Autowired private CategoryRepository categoryRepo;
    @Autowired private ProductRepository productRepo;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @BeforeEach
    void emptyTheTestSchema() {
        assertThat(databaseUrl).as("this test deletes everything, so it must use the test schema").contains("_test");
        productRepo.deleteAllInBatch();    // products first: they point at categories
        categoryRepo.deleteAllInBatch();
    }

    // creates a product (and its category if new) the same way the real app does
    private Product add(String category, String name, String price) {
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName(category);
        ProductDto dto = new ProductDto();
        dto.setName(name);
        dto.setPrice(new BigDecimal(price));
        dto.setCategoryDto(categoryDto);
        return productService.createProduct(dto);
    }

    // ---------- average price ----------

    @Test
    void averagePrice_isTheAverageOfTheCategorysProducts() {
        add("groceries", "Rice", "10.00");
        add("groceries", "Oil", "20.00");
        add("beauty", "Mascara", "500.00");   // another category must not leak in

        assertThat(categoryService.getAvgPriceForCategory("groceries")).isCloseTo(15.0, within(0.001));
    }

    @Test
    void averagePrice_unknownCategory_isNull() {
        assertThat(categoryService.getAvgPriceForCategory("nope")).isNull();
    }

    @Test
    void averagePrice_ignoresSoftDeletedProducts() {
        add("groceries", "Rice", "10.00");
        add("groceries", "Oil", "20.00");
        Product discontinued = add("groceries", "Caviar", "90.00");
        productService.deleteProdcutById(discontinued.getId());

        assertThat(categoryService.getAvgPriceForCategory("groceries")).isCloseTo(15.0, within(0.001));
    }

    // ---------- category summaries ----------

    @Test
    void summaries_listEachCategoryWithItsProductCount_sortedByName() {
        add("groceries", "Rice", "10.00");
        add("groceries", "Oil", "20.00");
        add("beauty", "Mascara", "5.00");

        assertThat(categoryService.getCategorySummaries())
                .extracting(CategorySummaryDto::name, CategorySummaryDto::productCount)
                .containsExactly(tuple("beauty", 1L), tuple("groceries", 2L));
    }

    @Test
    void summaries_doNotCountSoftDeletedProducts() {
        add("groceries", "Rice", "10.00");
        Product discontinued = add("groceries", "Caviar", "90.00");
        productService.deleteProdcutById(discontinued.getId());

        assertThat(categoryService.getCategorySummaries())
                .extracting(CategorySummaryDto::name, CategorySummaryDto::productCount)
                .containsExactly(tuple("groceries", 1L));
    }

    @Test
    void summaries_aCategoryWhoseProductsWereAllDeleted_isStillListedWithZero() {
        Product only = add("beauty", "Mascara", "5.00");
        productService.deleteProdcutById(only.getId());

        assertThat(categoryService.getCategorySummaries())
                .extracting(CategorySummaryDto::name, CategorySummaryDto::productCount)
                .containsExactly(tuple("beauty", 0L));
    }
}