package com.scaler.catalogmcp;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CatalogMcpServerTests {
    private final String originalBase = CatalogMcpServer.BASE;
    private final AtomicReference<String> pathReceived = new AtomicReference<>();
    private HttpServer fakeCatalog;

    // a tiny fake catalog: answers every request with the given status and body, and remembers the path it was asked for
    private void fakeCatalogAnswers(int status, String body) throws IOException {
        fakeCatalog = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        fakeCatalog.createContext("/", exchange -> {
            pathReceived.set(exchange.getRequestURI().toString());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        fakeCatalog.start();
        CatalogMcpServer.BASE = "http://localhost:" + fakeCatalog.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        CatalogMcpServer.BASE = originalBase;
        if (fakeCatalog != null) {
            fakeCatalog.stop(0);
        }
    }

    // ---------- get_product ----------

    @Test
    void findProduct_withAUuid_asksTheCatalogForThatExactId() throws Exception {
        UUID id = UUID.randomUUID();
        fakeCatalogAnswers(200, "{\"name\":\"Mascara\"}");

        String result = CatalogMcpServer.findProduct(Map.of("id", id.toString()));

        assertThat(pathReceived.get()).isEqualTo("/products/" + id);
        assertThat(result).isEqualTo("{\"name\":\"Mascara\"}");
    }

    @Test
    void findProduct_unknownId_saysNotFound() throws Exception {
        fakeCatalogAnswers(404, "");

        String result = CatalogMcpServer.findProduct(Map.of("id", UUID.randomUUID().toString()));

        assertThat(result).isEqualTo("Not found.");
    }

    @Test
    void findProduct_notAnId_failsWithoutEverCallingTheCatalog() throws Exception {
        fakeCatalogAnswers(200, "{}");

        assertThatThrownBy(() -> CatalogMcpServer.findProduct(Map.of("id", "abc")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(pathReceived.get()).isNull();
    }

    // ---------- search_products ----------

    @Test
    void searchCatalog_showsTheRealIdOfEachProduct() throws Exception {
        UUID id = UUID.randomUUID();
        fakeCatalogAnswers(200, "{\"content\":[{\"id\":\"" + id + "\",\"name\":\"Mascara\",\"price\":9.99,"
                + "\"categoryDto\":{\"name\":\"beauty\"}}],\"page\":{\"number\":0,\"totalElements\":1}}");

        String result = CatalogMcpServer.searchCatalog(Map.of());

        assertThat(result).startsWith("1 products match. Page 0");
        assertThat(result).contains(id.toString());
        assertThat(result).contains("Mascara | $9.99 | beauty");
    }

    @Test
    void searchCatalog_forwardsOnlyWhatTheModelSent() throws Exception {
        fakeCatalogAnswers(200, "{\"content\":[],\"page\":{\"number\":0,\"totalElements\":0}}");

        CatalogMcpServer.searchCatalog(Map.of("minPrice", 10, "sort", "price,desc"));

        assertThat(pathReceived.get()).contains("minPrice=10").contains("sort=price%2Cdesc").doesNotContain("maxPrice");
    }

    @Test
    void searchCatalog_withNoInputAtAll_stillWorks() throws Exception {
        fakeCatalogAnswers(200, "{\"content\":[],\"page\":{\"number\":0,\"totalElements\":0}}");

        String result = CatalogMcpServer.searchCatalog(null);

        assertThat(result).startsWith("0 products match.");
    }

    // ---------- average_price_for_category ----------

    @Test
    void averagePrice_categoryWithASpace_isSentAsPercent20() throws Exception {
        fakeCatalogAnswers(200, "30.0");

        String result = CatalogMcpServer.averagePriceFor(Map.of("category", "home decor"));

        assertThat(pathReceived.get()).isEqualTo("/categories/home%20decor");
        assertThat(result).isEqualTo("Average price in home decor: $30.0");
    }

    @Test
    void averagePrice_unknownCategory_saysSo() throws Exception {
        fakeCatalogAnswers(404, "");

        String result = CatalogMcpServer.averagePriceFor(Map.of("category", "nope"));

        assertThat(result).isEqualTo("No category named nope");
    }

    // ---------- the shared get() ----------

    @Test
    void get_serverError_throwsWithTheStatusInTheMessage() throws Exception {
        fakeCatalogAnswers(500, "boom");

        assertThatThrownBy(() -> CatalogMcpServer.get("/anything"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("500");
    }
}