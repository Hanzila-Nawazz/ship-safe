package edu.nust.seecs.shipsafe.advice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import edu.nust.seecs.shipsafe.advice.IncidentAdviser.Status;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class OllamaAdviceProviderTest {
    private static final String EVIDENCE = "The build requires Java 17. The runner reported Java 11.";

    @Test
    void requestsStructuredAdviceFromLocalHttpWithoutAnApiKey() throws IOException {
        var captured = new AtomicReference<JsonNode>();
        var authorization = new AtomicReference<String>();
        var response = AdviceJson.JSON.createObjectNode().put("done", true).put("done_reason", "stop");
        var advice = AdviceJson.JSON.createObjectNode().put("possible_cause", "The wrong JDK was selected.")
                .put("next_check", "Check java -version in the job.")
                .put("evidence_quote", EVIDENCE)
                .put("uncertainty", "The runner setup is unknown.");
        response.putObject("message").put("role", "assistant").put("content", advice.toString());

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try (exchange) {
                captured.set(AdviceJson.JSON.readTree(exchange.getRequestBody()));
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] bytes = response.toString().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/chat");
            var provider = new OllamaAdviceProvider(HttpClient.newHttpClient(), endpoint, "demo-model");
            assertEquals(EVIDENCE, advise(provider).evidenceQuote());
            JsonNode payload = captured.get();
            assertEquals("demo-model", payload.path("model").asText());
            assertTrue(payload.path("stream").isBoolean());
            assertEquals(false, payload.path("stream").asBoolean());
            assertEquals(4, payload.path("format").path("required").size());
            JsonNode messages = payload.path("messages");
            JsonNode incident = messages.get(messages.size() - 1);
            assertEquals("user", incident.path("role").asText());
            assertEquals(EVIDENCE, AdviceJson.JSON.readTree(
                    incident.path("content").asText()).path("evidence").asText());
            assertNull(authorization.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SHIPSAFE_RUN_OLLAMA_ADVICE", matches = "true")
    void requestsAdviceFromInstalledOllama() {
        var advice = advise(new OllamaAdviceProvider(System.getenv("SHIPSAFE_OLLAMA_MODEL")));
        System.out.println("Decision: DEFAULT / escalate");
        System.out.println("Possible cause: " + advice.possibleCause());
        System.out.println("Next check: " + advice.nextCheck());
        System.out.println("Evidence: " + advice.evidenceQuote());
        System.out.println("Uncertainty: " + advice.uncertainty());
    }

    private static AdviceProvider.Recommendation advise(AdviceProvider provider) {
        var decision = IncidentAdviserTest.escalation();
        var result = new IncidentAdviser(provider).advise(IncidentAdviserTest.event(EVIDENCE), decision);
        assertSame(decision, result.decision());
        assertEquals(Status.AVAILABLE, result.status());
        return result.recommendation().orElseThrow();
    }
}
