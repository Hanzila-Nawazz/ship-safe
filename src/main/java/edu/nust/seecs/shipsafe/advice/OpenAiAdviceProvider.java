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

/** Connects the advice service to the OpenAI Responses API. */
public final class OpenAiAdviceProvider implements AdviceProvider {
    private static final URI RESPONSES = URI.create("https://api.openai.com/v1/responses");
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final HttpClient client;
    private final URI endpoint;
    private final String apiKey;
    private final String model;

    /**
     * Configures the provider for a model that supports Structured Outputs.
     *
     * @param apiKey credential supplied by the caller from local configuration
     * @param model model ID enabled for the caller's API project
     * @throws IllegalArgumentException if the key is missing or malformed, or the model is missing
     * @implNote Precondition: API key and model are valid. Postcondition: the configured provider sends requests to its Responses endpoint.
     */
    public OpenAiAdviceProvider(String apiKey, String model) {
        this(HttpClient.newBuilder().connectTimeout(TIMEOUT).build(), RESPONSES, apiKey, model);
    }

    OpenAiAdviceProvider(HttpClient client, URI endpoint, String apiKey, String model) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("OPENAI_API_KEY is missing");
        }
        // Validate before building the header. The JDK can include invalid header values in errors.
        if (!apiKey.chars().allMatch(character -> character >= '!' && character <= '~')) {
            throw new IllegalArgumentException(
                    "OPENAI_API_KEY must contain only visible ASCII characters without spaces or line breaks");
        }
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("SHIPSAFE_OPENAI_MODEL is missing");
        }
        this.client = client;
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.model = model;
    }

    /** {@inheritDoc} */
    @Override
    public Recommendation recommend(Request request) throws IOException, InterruptedException {
        Objects.requireNonNull(request, "request");
        HttpRequest httpRequest = HttpRequest.newBuilder(endpoint)
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(request)))
                .build();
        HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Advice provider returned HTTP " + response.statusCode());
        }
        return parseResponse(response.body());
    }

    private String requestBody(Request request) throws IOException {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("instructions", AdviceJson.INSTRUCTIONS);
        body.put("input", JSON.writeValueAsString(request));
        body.put("store", false);
        body.put("max_output_tokens", 1_000);

        ObjectNode format = body.putObject("text").putObject("format");
        format.put("type", "json_schema");
        format.put("name", "shipsafe_advice");
        format.put("strict", true);
        format.set("schema", AdviceJson.schema());
        return JSON.writeValueAsString(body);
    }

    private static Recommendation parseResponse(String body) throws IOException {
        JsonNode response = JSON.readTree(body);
        if (response == null || !"completed".equals(response.path("status").asText())) {
            throw new IOException("Advice provider did not complete the response");
        }
        for (JsonNode item : response.path("output")) {
            if (!"message".equals(item.path("type").asText()) || !"assistant".equals(item.path("role").asText())) {
                continue;
            }
            for (JsonNode part : item.path("content")) {
                if ("output_text".equals(part.path("type").asText())) {
                    return AdviceJson.parse(part.path("text").asText());
                }
            }
        }
        throw new IOException("Advice provider returned no recommendation");
    }
}
