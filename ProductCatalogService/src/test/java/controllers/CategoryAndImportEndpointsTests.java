package controllers;

import dev.zeba.productcatalogservice.ProductCatalogServiceApplication;
import dev.zeba.productcatalogservice.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import dev.zeba.productcatalogservice.controller.CategoryController;
import dev.zeba.productcatalogservice.controller.InternalProductController;
import dev.zeba.productcatalogservice.dto.CategorySummaryDto;
import dev.zeba.productcatalogservice.service.ICategoryService;
import dev.zeba.productcatalogservice.service.ProductImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CategoryController.class, InternalProductController.class})
@ContextConfiguration(classes = ProductCatalogServiceApplication.class)
@EnableWebSecurity
@Import(SecurityConfig.class)
public class CategoryAndImportEndpointsTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private ICategoryService categoryService;
    @MockitoBean private ProductImportService productImportService;
    @MockitoBean private JwtDecoder jwtDecoder;   // stands in for the auth service's public key

    @BeforeEach
    void knownTokens() {
        TestTokens.teach(jwtDecoder);
    }

    // ---------- GET /categories/{category} ----------

    @Test
    void averagePrice_knownCategory_returns200WithTheNumber() throws Exception {
        when(categoryService.getAvgPriceForCategory("groceries")).thenReturn(12.5);

        mockMvc.perform(get("/categories/{category}", "groceries"))
                .andExpect(status().isOk())
                .andExpect(content().string("12.5"));
    }

    @Test
    void averagePrice_unknownCategory_returns404() throws Exception {
        when(categoryService.getAvgPriceForCategory("nope")).thenReturn(null);

        mockMvc.perform(get("/categories/{category}", "nope"))
                .andExpect(status().isNotFound());
    }

    @Test
    void averagePrice_nameWithASpace_reachesTheServiceDecoded() throws Exception {
        when(categoryService.getAvgPriceForCategory("home decor")).thenReturn(30.0);

        mockMvc.perform(get("/categories/{category}", "home decor"))
                .andExpect(status().isOk());

        verify(categoryService).getAvgPriceForCategory("home decor");
    }

    // ---------- GET /categories ----------

    @Test
    void listCategories_returnsNameAndCountForEach() throws Exception {
        when(categoryService.getCategorySummaries())
                .thenReturn(List.of(new CategorySummaryDto("groceries", 12L), new CategorySummaryDto("beauty", 3L)));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("groceries"))
                .andExpect(jsonPath("$[0].productCount").value(12))
                .andExpect(jsonPath("$[1].name").value("beauty"));
    }

    @Test
    void listCategories_whenThereAreNone_returnsAnEmptyList() throws Exception {
        when(categoryService.getCategorySummaries()).thenReturn(List.of());

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ---------- POST /internal/products/import ----------

    @Test
    void import_noToken_returns401AndNothingIsImported() throws Exception {
        mockMvc.perform(post("/internal/products/import"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productImportService);
    }

    @Test
    void import_asAdmin_returnsTheCount() throws Exception {
        when(productImportService.importProducts()).thenReturn(3);

        mockMvc.perform(post("/internal/products/import").header("Authorization", TestTokens.bearer(TestTokens.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string("Imported 3 products"));
    }

    @Test
    void import_asPlainUser_returns403AndNothingIsImported() throws Exception {
        mockMvc.perform(post("/internal/products/import").header("Authorization", TestTokens.bearer(TestTokens.USER)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productImportService);
    }
}
