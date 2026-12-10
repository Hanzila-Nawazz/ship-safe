package edu.nust.seecs.shipsafe;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Minimal command-line entry point used to verify the B1 project build.
 * Incident handling will be added in later milestones.
 */
public final class ShipSafe {
    private ShipSafe() {
        // Utility entry point; no instances.
    }

    /**
     * Reports whether the submitted policy rules are available to the built app.
     *
     * @param args command-line arguments; currently unused
     * @throws IOException if the packaged policy file cannot be read
     * @implNote Precondition: the build has copied the policy resource.
     * Postcondition: prints the number of available policy rules.
     */
    public static void main(String[] args) throws IOException {
        try (InputStream input = ShipSafe.class.getResourceAsStream(
                "/policies/deployment_rules.dsl")) {
            if (input == null) {
                throw new IOException("Missing packaged policy: deployment_rules.dsl");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                long count = reader.lines().filter(line -> line.stripLeading().startsWith("rule ")).count();
                System.out.println("ShipSafe bootstrap ready: " + count + " policy rules available.");
            }
        }
    }
}
