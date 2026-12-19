package edu.nust.seecs.shipsafe.github;

import edu.nust.seecs.shipsafe.core.FailureEvent;
import edu.nust.seecs.shipsafe.core.FailureSource;
import edu.nust.seecs.shipsafe.telemetry.LogExcerpt;
import edu.nust.seecs.shipsafe.telemetry.TelemetryNormalizer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Offline {@link FailureSource} that reads saved GitHub Actions log fixtures
 * from disk or an in-memory fixture map for repeatable tests and demos.
 */
public final class SavedLogFailureSource implements FailureSource {

    private final Path fixtureDirectory;
    private final Map<String, String> inlineFixtures;

    /**
     * Creates a fixture source backed by a directory of {@code .log} files.
     *
     * @param fixtureDirectory non-null directory containing saved log files
     * @throws IllegalArgumentException if {@code fixtureDirectory} is null
     * @implNote Precondition: non-null directory path. Postcondition: source reads contained fixture files.
     */
    public SavedLogFailureSource(Path fixtureDirectory) {
        if (fixtureDirectory == null) {
            throw new IllegalArgumentException("fixtureDirectory must not be null");
        }
        this.fixtureDirectory = fixtureDirectory;
        this.inlineFixtures = Map.of();
    }

    /**
     * Creates a fixture source backed by an immutable map of job/fixture name to raw log text.
     *
     * @param inlineFixtures non-null map of {@code jobId -> rawLog}
     * @throws IllegalArgumentException if {@code inlineFixtures} is null
     * @throws NullPointerException if map contains null entries
     * @implNote Precondition: non-null map with non-null entries. Postcondition: fixture map is defensively copied.
     */
    public SavedLogFailureSource(Map<String, String> inlineFixtures) {
        if (inlineFixtures == null) {
            throw new IllegalArgumentException("inlineFixtures must not be null");
        }
        this.fixtureDirectory = null;
        this.inlineFixtures = Map.copyOf(inlineFixtures);
    }

    /** {@inheritDoc} */
    @Override
    public FailureEvent load(String repository, String runId, String jobId) {
        if (repository == null || repository.isBlank()
                || runId == null || runId.isBlank()
                || jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("repository, runId, and jobId must not be blank");
        }

        String rawLog = readFixture(jobId.strip());
        if (rawLog == null) {
            return TelemetryNormalizer.normalize(
                    repository,
                    runId,
                    jobId,
                    "unknown",
                    "build",
                    0,
                    false,
                    "Saved log fixture not found for job " + jobId);
        }

        LogClassifier.Classification classification = LogClassifier.classify(jobId, rawLog);
        String evidenceSource = classification.evidenceLines().isBlank() ? rawLog : classification.evidenceLines();
        LogExcerpt excerpt = LogExcerpt.fromText(jobId, evidenceSource);

        return TelemetryNormalizer.normalize(
                repository,
                runId,
                jobId,
                classification.kind(),
                classification.stage(),
                0,
                classification.knownFlaky(),
                excerpt);
    }

    private String readFixture(String jobId) {
        if (fixtureDirectory != null) {
            Path direct = fixtureDirectory.resolve(jobId);
            Path withExt = fixtureDirectory.resolve(jobId + ".log");
            Path target = Files.isRegularFile(direct) ? direct : withExt;
            if (!Files.isRegularFile(target)) {
                return null;
            }
            try {
                Path realTarget = target.toRealPath();
                if (!realTarget.startsWith(fixtureDirectory.toRealPath())) {
                    return null;
                }
                return Files.readString(realTarget, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                return null;
            }
        }
        return inlineFixtures.get(jobId);
    }
}
