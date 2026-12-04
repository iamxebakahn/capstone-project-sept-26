package service;

import dev.zeba.productcatalogservice.dto.ProductDto;
import dev.zeba.productcatalogservice.model.Category;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.service.IProductService;
import dev.zeba.productcatalogservice.service.ProductImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ProductImportServiceTests {
    @Mock private IProductService storageService;   // our own database
    @Mock private IProductService supplierService;  // the outside supplier (dummyjson)

    private ProductImportService importService;

    // built by hand because both mocks have the same type, so @InjectMocks could mix them up
    @BeforeEach
    void setUp() {
        importService = new ProductImportService(storageService, supplierService);
    }

    private Product supplierProduct(String name) {
        Category category = new Category();
        category.setId(UUID.randomUUID());
        category.setName("beauty");
        category.setDescription("Beauty things");

        Product product = new Product();
        product.setId(UUID.randomUUID());          // the supplier's own id
        product.setName(name);
        product.setDescription("A nice " + name);
        product.setPrice(new BigDecimal("9.99"));
        product.setImageUrl("http://img/" + name);
        product.setCategory(category);
        return product;
    }

    @Test
    void importProducts_savesEveryProductAndReturnsTheCount() {
        when(supplierService.getAllProducts())
                .thenReturn(List.of(supplierProduct("Mascara"), supplierProduct("Lipstick")));

        int count = importService.importProducts();

        assertThat(count).isEqualTo(2);
        verify(storageService, times(2)).createProduct(any());
    }

    @Test
    void importProducts_copiesTheFieldsButNeverTheSuppliersIds() {
        when(supplierService.getAllProducts()).thenReturn(List.of(supplierProduct("Mascara")));

        importService.importProducts();

        ArgumentCaptor<ProductDto> saved = ArgumentCaptor.forClass(ProductDto.class);
        verify(storageService).createProduct(saved.capture());
        ProductDto dto = saved.getValue();
        assertThat(dto.getName()).isEqualTo("Mascara");
        assertThat(dto.getDescription()).isEqualTo("A nice Mascara");
        assertThat(dto.getPrice()).isEqualByComparingTo("9.99");
        assertThat(dto.getImageUrl()).isEqualTo("http://img/Mascara");
        assertThat(dto.getCategoryDto().getName()).isEqualTo("beauty");
        assertThat(dto.getCategoryDto().getDescription()).isEqualTo("Beauty things");
        assertThat(dto.getId()).isNull();                       // two primary keys in one row would break hibernate
        assertThat(dto.getCategoryDto().getId()).isNull();
    }

    @Test
    void importProducts_productWithoutACategory_isStillImported() {
        Product noCategory = supplierProduct("Mascara");
        noCategory.setCategory(null);
        when(supplierService.getAllProducts()).thenReturn(List.of(noCategory));

        int count = importService.importProducts();

        ArgumentCaptor<ProductDto> saved = ArgumentCaptor.forClass(ProductDto.class);
        verify(storageService).createProduct(saved.capture());
        assertThat(count).isEqualTo(1);
        assertThat(saved.getValue().getCategoryDto()).isNull();
    }

    @Test
    void importProducts_supplierHasNothing_returnsZeroAndSavesNothing() {
        when(supplierService.getAllProducts()).thenReturn(List.of());

        assertThat(importService.importProducts()).isZero();

        verifyNoInteractions(storageService);
    }

    @Test
    void importProducts_supplierIsDown_throwsAndSavesNothing() {
        when(supplierService.getAllProducts()).thenThrow(new ResourceAccessException("supplier down"));

        assertThatThrownBy(() -> importService.importProducts())
                .isInstanceOf(ResourceAccessException.class);

        verifyNoInteractions(storageService);
    }

    @Test
    void importProducts_databaseFailsOnTheSecondProduct_stopsThereAndTheFirstStaysSaved() {
        when(supplierService.getAllProducts())
                .thenReturn(List.of(supplierProduct("Mascara"), supplierProduct("Lipstick"), supplierProduct("Gloss")));
        when(storageService.createProduct(any()))
                .thenReturn(new Product())
                .thenThrow(new RuntimeException("db error"));

        assertThatThrownBy(() -> importService.importProducts())
                .hasMessage("db error");

        verify(storageService, times(2)).createProduct(any());   // the third was never attempted
    }
}