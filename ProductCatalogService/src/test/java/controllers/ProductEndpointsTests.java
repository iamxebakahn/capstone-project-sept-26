package controllers;

import dev.zeba.productcatalogservice.ProductCatalogServiceApplication;
import dev.zeba.productcatalogservice.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import dev.zeba.productcatalogservice.controller.ProductController;
import dev.zeba.productcatalogservice.mappers.ProductMapper;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.service.IProductService;
import dev.zeba.productcatalogservice.service.PitchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@ContextConfiguration(classes = ProductCatalogServiceApplication.class)
@EnableWebSecurity
@Import({ProductMapper.class, SecurityConfig.class})
public class ProductEndpointsTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private IProductService productService;
    @MockitoBean private PitchService pitchService;
    @MockitoBean private JwtDecoder jwtDecoder;   // stands in for the auth service's public key

    @BeforeEach
    void knownTokens() {
        TestTokens.teach(jwtDecoder);
    }

    private static final String JSON_BODY = "{\"name\":\"Mascara\",\"price\":9.99}";

    private Product product(UUID id, String name) {
        Product product = new Product();
        product.setId(id);
        product.setName(name);
        product.setPrice(new BigDecimal("9.99"));
        return product;
    }

    // ---------- reading (public) ----------

    @Test
    void getAll_returnsEveryProductAsJson() throws Exception {
        when(productService.getAllProducts())
                .thenReturn(List.of(product(UUID.randomUUID(), "Mascara"), product(UUID.randomUUID(), "Lipstick")));

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Mascara"))
                .andExpect(jsonPath("$[1].name").value("Lipstick"));
    }

    @Test
    void getById_unknownProduct_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.getProductById(id)).thenReturn(null);

        mockMvc.perform(get("/products/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void getById_notAUuid_returns400() throws Exception {
        mockMvc.perform(get("/products/abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    @Test
    void pitch_existingProduct_returnsThePitchText() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = product(id, "Mascara");
        when(productService.getProductById(id)).thenReturn(product);
        when(pitchService.generatePitch(product)).thenReturn("Glow up for $9.99!");

        mockMvc.perform(get("/products/{id}/pitch", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.pitch").value("Glow up for $9.99!"));
    }

    @Test
    void pitch_unknownProduct_returns404AndNeverCallsThePitchService() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.getProductById(id)).thenReturn(null);

        mockMvc.perform(get("/products/{id}/pitch", id))
                .andExpect(status().isNotFound());

        verifyNoInteractions(pitchService);
    }

    @Test
    void healthCheck_returnsOk() throws Exception {
        mockMvc.perform(get("/products/healthcheck"))
                .andExpect(status().isOk())
                .andExpect(content().string("OK"));
    }

    // ---------- search ----------

    @Test
    void search_validRange_returnsAPageWithMetadata() throws Exception {
        Product cheap = product(UUID.randomUUID(), "Mascara");
        when(productService.getProductsInPriceRange(eq(new BigDecimal("5")), eq(new BigDecimal("20")), any()))
                .thenReturn(new PageImpl<>(List.of(cheap), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/products/search").param("minPrice", "5").param("maxPrice", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Mascara"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void search_negativePrice_returns400AndNeverQueries() throws Exception {
        mockMvc.perform(get("/products/search").param("minPrice", "-1"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    @Test
    void search_minGreaterThanMax_returns400AndNeverQueries() throws Exception {
        mockMvc.perform(get("/products/search").param("minPrice", "50").param("maxPrice", "10"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    // ---------- writing (needs a token) ----------

    @Test
    void create_withValidToken_returns201WithTheSavedProduct() throws Exception {
        when(productService.createProduct(any())).thenReturn(product(UUID.randomUUID(), "Mascara"));

        mockMvc.perform(post("/products")
                        .header("Authorization", TestTokens.bearer(TestTokens.USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mascara"));
    }

    @Test
    void put_unknownProduct_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.replaceProduct(eq(id), any())).thenReturn(null);

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", TestTokens.bearer(TestTokens.USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void put_existingProduct_returns200WithTheNewValues() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.replaceProduct(eq(id), any())).thenReturn(product(id, "Mascara"));

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", TestTokens.bearer(TestTokens.USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
    }

    @Test
    void patch_unknownProduct_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.patchProduct(eq(id), any())).thenReturn(null);

        mockMvc.perform(patch("/products/{id}", id)
                        .header("Authorization", TestTokens.bearer(TestTokens.USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\":5}"))
                .andExpect(status().isNotFound());
    }

    // ---------- delete (admin only) ----------

    @Test
    void delete_asAdmin_existingProduct_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.deleteProdcutById(id)).thenReturn(true);

        mockMvc.perform(delete("/products/{id}", id).header("Authorization", TestTokens.bearer(TestTokens.ADMIN)))
                .andExpect(status().isNoContent());
    }

    @Test
    void delete_asAdmin_unknownProduct_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.deleteProdcutById(id)).thenReturn(false);

        mockMvc.perform(delete("/products/{id}", id).header("Authorization", TestTokens.bearer(TestTokens.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void delete_asUser_returns403AndNothingIsDeleted() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/products/{id}", id).header("Authorization", TestTokens.bearer(TestTokens.USER)))
                .andExpect(status().isForbidden());

        verify(productService, never()).deleteProdcutById(any());
    }

    // ---------- token problems ----------

    @Test
    void create_noToken_returns401AndNothingIsSaved() throws Exception {
        mockMvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON).content(JSON_BODY))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).createProduct(any());
    }

    @Test
    void create_tokenWithBadSignature_returns401AndNothingIsSaved() throws Exception {
        mockMvc.perform(post("/products")
                        .header("Authorization", TestTokens.bearer(TestTokens.BAD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_BODY))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).createProduct(any());
    }

    @Test
    void delete_noToken_returns401() throws Exception {
        mockMvc.perform(delete("/products/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).deleteProdcutById(any());
    }
}
