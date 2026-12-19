package edu.nust.seecs.shipsafe.advice;

import edu.nust.seecs.shipsafe.github.StubHttpClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdviceJsonRegressionTest {
    private static final String BASE = "https://api.example.invalid";

    @Test
    void rejectsAdviceWithTrailingJsonObject() throws Exception {
        String malformedAdvice = """
                {"possible_cause":"cause","next_check":"check","evidence_quote":"error","uncertainty":"uncertain"}
                {"unexpected":true}
                """;
        var response = new ObjectMapper().createObjectNode().put("status", "completed");
        response.putArray("output").addObject().put("type", "message").put("role", "assistant")
                .putArray("content").addObject().put("type", "output_text").put("text", malformedAdvice);
        var transport = new StubHttpClient(request -> new StubHttpClient.Reply(200, response.toString()));
        var constructor = OpenAiAdviceProvider.class.getDeclaredConstructor(
                HttpClient.class, URI.class, String.class, String.class);
        constructor.setAccessible(true);
        var provider = constructor.newInstance(transport, URI.create(BASE), "synthetic", "model");
        assertThrows(IOException.class, () -> provider.recommend(
                new AdviceProvider.Request("build", "unknown", "build", "investigate", "error")));
    }
}
