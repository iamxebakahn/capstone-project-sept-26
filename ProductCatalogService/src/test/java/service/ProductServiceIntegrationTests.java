package service;

import dev.zeba.productcatalogservice.ProductCatalogServiceApplication;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.model.enums.State;
import dev.zeba.productcatalogservice.repository.ProductRepository;
import dev.zeba.productcatalogservice.service.StorageProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ProductCatalogServiceApplication.class) //need to spin entire spring boot context, fro db connections, beans etc : not to be used eeverywhere, solws the test otherwise
@ActiveProfiles("test")
public class ProductServiceIntegrationTests {
    @Autowired
    private StorageProductService service;

    @Autowired
    private ProductRepository productRepo;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @BeforeEach //runs before every test, enters fresh data; new products b4 every test case: coz data can get updated during test
    void emptyTheTestSchema() {
        assertThat(databaseUrl).as("this test deletes every product, so it must use the test schema").contains("_test");
        productRepo.deleteAll();
        productRepo.save(productWithPrice("Pen", "50.00"));
        productRepo.save(productWithPrice("Lamp", "150.00"));
        productRepo.save(productWithPrice("Chair", "250.00"));
    }

    private Product productWithPrice(String name, String price) {
        Product product = new Product();
        product.setName(name);
        product.setPrice(new BigDecimal(price));
        product.setState(State.ACTIVE);
        product.setCreatedAt(new Date());
        product.setLastUpdatedAt(new Date());
        return product;
    }

    @Test
    void searchProducts_onlyMinPrice_returnsTheProductsFromThatPriceUp() {
        Page<Product> page = service.getProductsInPriceRange(new BigDecimal("100"), null, PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(Product::getName).containsExactlyInAnyOrder("Lamp", "Chair");
    }

    @Test
    void getAllProducts_skipsInactiveProducts() {
        // the @BeforeEach already saved Pen, Lamp and Chair as ACTIVE; add one soft-deleted product
        Product inactive = productWithPrice("Old Radio", "20.00");
        inactive.setState(State.INACTIVE);
        productRepo.save(inactive);

        List<Product> all = service.getAllProducts();

        assertThat(all).extracting(Product::getName)
                .containsExactlyInAnyOrder("Pen", "Lamp", "Chair");
    }
}
