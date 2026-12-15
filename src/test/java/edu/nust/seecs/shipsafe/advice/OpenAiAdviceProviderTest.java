package edu.nust.seecs.shipsafe.advice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import edu.nust.seecs.shipsafe.advice.IncidentAdviser.Status;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpenAiAdviceProviderTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String EVIDENCE = "Expected \"Java 17\" but found Java 11.";

    @Test
    void rejectsMalformedCredentialsWithoutIncludingTheirValueInTheError() {
        for (String key : new String[]{"test-key\nextra", "test-key\u001b", "test-key "}) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> new OpenAiAdviceProvider(key, "test-model"));
            assertEquals("OPENAI_API_KEY must contain only visible ASCII characters without spaces or line breaks",
                    error.getMessage());
        }
    }

    @Test
    void sendsBoundedContextAndDecodesStructuredAdviceOverHttp() throws IOException {
        var recommendation = JSON.createObjectNode()
                .put("possible_cause", "The job selected a different JDK.")
                .put("next_check", "Compare the configured JDK with the job runtime.")
                .put("evidence_quote", EVIDENCE)
                .put("uncertainty", "The runner setup is unknown.");
        var response = JSON.createObjectNode().put("status", "completed");
        var output = response.putArray("output");
        output.addObject().put("type", "reasoning");
        output.addObject().put("type", "message").put("role", "assistant")
                .putArray("content").addObject().put("type", "output_text")
                .put("text", recommendation.toString());

        AtomicReference<CapturedRequest> captured = new AtomicReference<>();
        var decision = IncidentAdviserTest.escalation();
        var result = evaluateAgainst(200, response.toString(), captured);
        assertEquals(Status.AVAILABLE, result.status());
        assertEquals(EVIDENCE, result.recommendation().orElseThrow().evidenceQuote());
        assertEquals(decision, result.decision());
        CapturedRequest request = captured.get();
        assertEquals("POST", request.method());
        assertEquals("Bearer test-key", request.authorization());
        JsonNode payload = JSON.readTree(request.body());
        assertEquals("test-model", payload.path("model").asText());
        assertFalse(payload.path("store").asBoolean(true));
        assertFalse(payload.has("tools"));
        JsonNode format = payload.path("text").path("format");
        assertTrue(format.path("strict").asBoolean());
        assertEquals(4, format.path("schema").path("required").size());
        JsonNode input = JSON.readTree(payload.path("input").asText());
        assertEquals(EVIDENCE, input.path("evidence").asText());
        assertFalse(input.has("repository"));
        assertFalse(input.has("runId"));
    }

    @Test
    void providerErrorsAndRefusalsPreserveEscalation() throws IOException {
        String refusal = """
                {"status":"completed","output":[{"type":"message","role":"assistant",
                "content":[{"type":"refusal","refusal":"Cannot answer"}]}]}
                """;
        for (var result : new IncidentAdviser.Result[]{
                evaluateAgainst(429, "Rate limited", new AtomicReference<>()),
                evaluateAgainst(200, refusal, new AtomicReference<>())}) {
            assertEquals(Status.PROVIDER_UNAVAILABLE, result.status());
            assertTrue(result.recommendation().isEmpty());
        }
    }

    private static IncidentAdviser.Result evaluateAgainst(int statusCode, String responseBody,
            AtomicReference<CapturedRequest> captured) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/responses", exchange -> {
            try (exchange) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                captured.set(new CapturedRequest(exchange.getRequestMethod(),
                        exchange.getRequestHeaders().getFirst("Authorization"), body));
                byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(statusCode, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses");
            var provider = new OpenAiAdviceProvider(HttpClient.newHttpClient(), endpoint, "test-key", "test-model");
            var decision = IncidentAdviserTest.escalation();
            var result = new IncidentAdviser(provider).advise(IncidentAdviserTest.event(EVIDENCE), decision);
            assertSame(decision, result.decision());
            return result;
        } finally {
            server.stop(0);
        }
    }

    private record CapturedRequest(String method, String authorization, String body) { }
}
