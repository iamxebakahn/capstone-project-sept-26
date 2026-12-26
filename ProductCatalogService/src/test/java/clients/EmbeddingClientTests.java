package clients;

import dev.zeba.productcatalogservice.clients.EmbeddingClient;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class EmbeddingClientTests {

    @Test
    void numbersSurviveTheRoundTripThroughTheDatabaseText() {
        float[] numbers = {0.12f, -0.03f, 0.51f};

        String text = EmbeddingClient.toText(numbers);

        assertThat(text).isEqualTo("0.12,-0.03,0.51");
        assertThat(EmbeddingClient.toNumbers(text)).containsExactly(numbers);
    }
}