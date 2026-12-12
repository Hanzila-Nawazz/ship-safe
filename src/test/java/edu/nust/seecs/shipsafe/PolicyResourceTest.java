package edu.nust.seecs.shipsafe;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class PolicyResourceTest {
    @Test
    void submittedPolicyIsPackagedForTheFutureAgent() throws IOException {
        try (InputStream input = ShipSafe.class.getResourceAsStream(
                "/policies/deployment_rules.dsl")) {
            assertNotNull(input, "The build must package the Assignment 2 policy file");
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                List<String> rules = reader.lines()
                        .filter(line -> line.stripLeading().startsWith("rule "))
                        .toList();
                assertTrue(rules.size() >= 10, "The policy must retain at least ten submitted rules");
                assertTrue(rules.stream().anyMatch(line -> line.contains("NETWORK_TIMEOUT")),
                        "The baseline network-timeout rule must remain available");
            }
        }
    }
}
