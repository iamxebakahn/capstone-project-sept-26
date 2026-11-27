package service;

import dev.zeba.productcatalogservice.clients.GroqClient;
import dev.zeba.productcatalogservice.dto.Choice;
import dev.zeba.productcatalogservice.dto.GroqPitchResponseDto;
import dev.zeba.productcatalogservice.dto.Message;
import dev.zeba.productcatalogservice.model.Category;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.service.PitchService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
public class PitchServiceTests {
    @Mock // object/mock without any code
    private GroqClient groqClient;

    @InjectMocks
    private PitchService pitchService;

    private GroqPitchResponseDto replyWith(String text) {
        GroqPitchResponseDto response = new GroqPitchResponseDto();
        List<Choice> choices = new ArrayList<>();

        Message message = new Message();
        message.setContent(text);
        choices.add(new Choice(message));
        response.setChoices(choices);
        return response;
    }
    private Product mascara() {
        Category category = new Category();
        category.setName("beauty");
        Product product = new Product();
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        product.setCategory(category);
        return product;
    }



    @Test
    void generatePitch_groqAnswers_returnsTheTrimmedText() {
        when(groqClient.chat(anyMap()))
                .thenReturn(replyWith("  Glow up for $9.99!  \n"));

        String pitch = pitchService.generatePitch(mascara());

        assertThat(pitch).isEqualTo("Glow up for $9.99!");
    }


    // Test 2 - Assume grok is down
    // if groq is down, expect a fallback response

    @Test
    void generatePitch_groqFails_returnsTheTemplateSentence() {
        when(groqClient.chat(anyMap())).thenThrow(new RuntimeException("Groq is down"));

        String pitch = pitchService.generatePitch(mascara());

        assertThat(pitch).isEqualTo("New arrival: Mascara for just $9.99. Check it out!");
    }

    @Test
    void generatePitch_twoChoices_usesTheFirstOne() {
        GroqPitchResponseDto response = replyWith("First pitch");
        Message second = new Message();
        second.setContent("Second pitch");
        response.getChoices().add(new Choice(second));
        when(groqClient.chat(anyMap())).thenReturn(response);

        String pitch = pitchService.generatePitch(mascara());

        assertThat(pitch).isEqualTo("First pitch");
    }

    @Test
    @SuppressWarnings("unchecked")
    void generatePitch_validProduct_sendsNamePriceAndCategoryToGroq() {
        when(groqClient.chat(anyMap())).thenReturn(replyWith("Glow up!"));

        pitchService.generatePitch(mascara());

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(groqClient).chat(captor.capture());
        List<Map<String, Object>> messages = (List<Map<String, Object>>) captor.getValue().get("messages");
        String userPrompt = (String) messages.get(1).get("content");
        assertThat(userPrompt).contains("Mascara", "beauty", "9.99");
    }

    private static final String FALLBACK = "New arrival: Mascara for just $9.99. Check it out!";

    @Test
    void generatePitch_groqReturnsNull_returnsTheTemplateSentence() {
        when(groqClient.chat(anyMap())).thenReturn(null);
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_choicesIsNull_returnsTheTemplateSentence() {
        GroqPitchResponseDto response = new GroqPitchResponseDto();
        response.setChoices(null);
        when(groqClient.chat(anyMap())).thenReturn(response);
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_choicesIsEmpty_returnsTheTemplateSentence() {
        GroqPitchResponseDto response = new GroqPitchResponseDto();
        response.setChoices(new ArrayList<>());
        when(groqClient.chat(anyMap())).thenReturn(response);
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_firstChoiceHasNoMessage_returnsTheTemplateSentence() {
        GroqPitchResponseDto response = new GroqPitchResponseDto();
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice(null));
        response.setChoices(choices);
        when(groqClient.chat(anyMap())).thenReturn(response);
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_contentIsNull_returnsTheTemplateSentence() {
        when(groqClient.chat(anyMap())).thenReturn(replyWith(null));
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_contentIsBlank_returnsTheTemplateSentence() {
        when(groqClient.chat(anyMap())).thenReturn(replyWith("   \n "));
        assertThat(pitchService.generatePitch(mascara())).isEqualTo(FALLBACK);
    }

    @Test
    void generatePitch_productHasNoCategory_returnsTheTemplateSentenceWithoutCallingGroq() {
        Product product = mascara();
        product.setCategory(null);
        // no stub on purpose: the prompt fails before Groq is ever called,
        // and a stub here would trigger UnnecessaryStubbingException

        assertThat(pitchService.generatePitch(product)).isEqualTo(FALLBACK);
        verify(groqClient, never()).chat(anyMap());
    }

    @Test
    void generatePitch_nullProduct_failsFastWithAClearMessageAndNeverCallsGroq() {
        assertThatThrownBy(() -> pitchService.generatePitch(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("product must not be null");

        verify(groqClient, never()).chat(anyMap());
    }
}
