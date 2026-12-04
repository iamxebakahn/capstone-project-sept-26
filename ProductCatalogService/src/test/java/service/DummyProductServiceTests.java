package service;

import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.service.DummyProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

public class DummyProductServiceTests {
    // shaped like the real dummyjson answer, including fields our DTO does not know about (rating, tags, total...)
    private static final String TWO_PRODUCTS = """
            {"products":[
              {"id":1,"title":"Mascara","description":"Lashes","category":"beauty","price":9.99,
               "thumbnail":"http://img/1","rating":4.9,"tags":["a","b"]},
              {"id":2,"title":"Lipstick","description":"Red","category":"beauty","price":12.5,
               "thumbnail":"http://img/2"}
            ],"total":2,"skip":0,"limit":0}
            """;

    private MockRestServiceServer supplier;
    private DummyProductService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        supplier = MockRestServiceServer.bindTo(builder).build();   // the fake supplier, attached to the builder
        service = new DummyProductService(builder);
    }

    // ---------- getAllProducts ----------

    @Test
    void getAllProducts_mapsEveryFieldAndIgnoresTheOnesWeDoNotUse() {
        supplier.expect(requestTo("https://dummyjson.com/products?limit=0"))
                .andRespond(withSuccess(TWO_PRODUCTS, MediaType.APPLICATION_JSON));

        List<Product> products = service.getAllProducts();

        supplier.verify();   // the call really happened, on exactly that URL
        assertThat(products).extracting(Product::getName).containsExactly("Mascara", "Lipstick");
        Product first = products.get(0);
        assertThat(first.getDescription()).isEqualTo("Lashes");
        assertThat(first.getPrice()).isEqualByComparingTo("9.99");
        assertThat(first.getImageUrl()).isEqualTo("http://img/1");
        assertThat(first.getCategory().getName()).isEqualTo("beauty");
    }

    @Test
    void getAllProducts_supplierHasNoProducts_returnsAnEmptyList() {
        supplier.expect(requestTo("https://dummyjson.com/products?limit=0"))
                .andRespond(withSuccess("{\"products\":[]}", MediaType.APPLICATION_JSON));

        assertThat(service.getAllProducts()).isEmpty();
    }

    @Test
    void getAllProducts_supplierIsBroken_throws() {
        supplier.expect(requestTo("https://dummyjson.com/products?limit=0"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> service.getAllProducts())
                .isInstanceOf(HttpServerErrorException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"products\":null}", ""})
    void getAllProducts_supplierAnswersWithoutAProductList_throwsAClearError(String body) {
        supplier.expect(requestTo("https://dummyjson.com/products?limit=0"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.getAllProducts())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no product list");
    }

    // ---------- getProductById ----------

    @Test
    void getProductById_supplierSays404_returnsNull() {
        UUID id = UUID.randomUUID();
        supplier.expect(requestTo("https://dummyjson.com/products/" + id))
                .andRespond(withResourceNotFound());

        assertThat(service.getProductById(id)).isNull();
    }

    @Test
    void getProductById_supplierKnowsIt_returnsTheMappedProduct() {
        UUID id = UUID.randomUUID();
        supplier.expect(requestTo("https://dummyjson.com/products/" + id))
                .andRespond(withSuccess("{\"id\":1,\"title\":\"Mascara\",\"price\":9.99,\"category\":\"beauty\"}",
                        MediaType.APPLICATION_JSON));

        Product product = service.getProductById(id);

        assertThat(product.getName()).isEqualTo("Mascara");
    }
}