package edu.nust.seecs.shipsafe.advice;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static edu.nust.seecs.shipsafe.advice.AdviceJson.JSON;

/** Requests structured incident advice from a local Ollama model. */
public final class OllamaAdviceProvider implements AdviceProvider {
    private static final URI LOCAL_CHAT = URI.create("http://127.0.0.1:11434/api/chat");

    private final HttpClient client;
    private final URI endpoint;
    private final String model;

    /**
     * Configures the local Ollama provider.
     *
     * @param model name of a model installed in local Ollama
     * @throws IllegalArgumentException if the model is missing or names a cloud model
     * @implNote Precondition: model is non-blank. Postcondition: provider sends requests to the local process.
     */
    public OllamaAdviceProvider(String model) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), LOCAL_CHAT, model);
    }

    OllamaAdviceProvider(HttpClient client, URI endpoint, String model) {
        if (model == null || model.isBlank() || model.contains("cloud")) {
            throw new IllegalArgumentException("SHIPSAFE_OLLAMA_MODEL must name an installed local model");
        }
        this.client = client;
        this.endpoint = endpoint;
        this.model = model;
    }

    /** {@inheritDoc} */
    @Override
    public Recommendation recommend(Request request) throws IOException, InterruptedException {
        Objects.requireNonNull(request, "request");
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("stream", false);
        ObjectNode schema = AdviceJson.schema();
        body.set("format", schema);
        body.putObject("options").put("temperature", 0).put("num_predict", 512);
        var messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content",
                AdviceJson.INSTRUCTIONS + "Return one JSON object matching this schema: " + schema);
        AdviceJson.addExample(messages);
        messages.addObject().put("role", "user").put("content", JSON.writeValueAsString(request));

        var httpRequest = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(120))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .build();
        var response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Local advice provider returned HTTP " + response.statusCode());
        }
        JsonNode parsed = JSON.readTree(response.body());
        if (parsed == null || !parsed.path("done").asBoolean()
                || !"stop".equals(parsed.path("done_reason").asText())) {
            throw new IOException("Local advice provider did not complete the response");
        }
        return AdviceJson.parse(parsed.path("message").path("content").asText());
    }
}
