package edu.nust.seecs.shipsafe.github;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Classifies GitHub Actions runner logs into the Assignment 2 failure vocabulary
 * ({@code kind}, {@code stage}, and {@code knownFlaky}) while ignoring echoed
 * shell script headers so command text alone cannot trigger false positives.
 */
public final class LogClassifier {

    /**
     * Normalized classification output from a log excerpt.
     *
     * @param kind normalized failure kind
     * @param stage normalized pipeline stage
     * @param knownFlaky whether the failure is explicitly marked as known flaky
     * @param evidenceLines relevant runner output lines used for classification
     */
    public record Classification(String kind, String stage, boolean knownFlaky, String evidenceLines) {
    }

    private static final Pattern COMPILE_ERROR_LINE = Pattern.compile(
            "(?im)(?:^\\S+\\.java:\\d+: error:|COMPILATION ERROR|cannot find symbol|incompatible types)");

    private static final Pattern TEST_FAILURE_LINE = Pattern.compile(
            "(?im)(?:AssertionError|AssertionFailedError|Tests run:.*Failures:\\s*[1-9]|FAILURES!!!|Test\\s+\\S+\\s+FAILED)");

    private static final Pattern MISSING_SECRET_LINE = Pattern.compile(
            "(?im)(?:Required deployment secret\\s+\\S+\\s+is missing|missing secret|secret\\s+\\S+\\s+(?:is\\s+)?(?:missing|not set|not found))");

    private static final Pattern PERMISSION_DENIED_LINE = Pattern.compile(
            "(?im)(?:Resource not accessible by integration|Permission denied|403 Forbidden|insufficient permissions)");

    private static final Pattern VULNERABILITY_LINE = Pattern.compile(
            "(?im)(?:CVE-\\d{4}-\\d+|dependency vulnerability|critical severity|high severity advisory)");

    private static final Pattern HEALTH_CHECK_LINE = Pattern.compile(
            "(?im)(?:health\\s*check\\s*failed|/health\\s+returned\\s+5\\d\\d|readiness probe failed)");

    private static final Pattern NETWORK_TIMEOUT_LINE = Pattern.compile(
            "(?im)(?:ConnectTimeoutException|Read timed out|Connection timed out|Connection reset|ETIMEDOUT)");

    private static final Pattern RATE_LIMIT_LINE = Pattern.compile(
            "(?im)(?:API rate limit exceeded|secondary rate limit|429 Too Many Requests)");

    private static final Pattern FORMAT_VIOLATION_LINE = Pattern.compile(
            "(?im)(?:SpotlessCheck|format violation|formatting check failed|import order violation|checkstyle violation)");

    private static final Pattern FLAKY_MARKER_LINE = Pattern.compile(
            "(?im)(?:KNOWN_FLAKY|@Flaky|known flaky test)");

    private LogClassifier() {
    }

    /**
     * Extracts actual runner output by stripping echoed GitHub Actions {@code Run ...}
     * script headers up to and including the {@code shell:} line.
     *
     * @param rawLog raw job or step log
     * @return runner output excluding echoed script lines
     */
    public static String extractRunnerOutput(String rawLog) {
        if (rawLog == null || rawLog.isBlank()) {
            return "";
        }
        String normalized = rawLog.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<String> output = new ArrayList<>();
        boolean inEchoedScript = false;

        for (String line : lines) {
            String trimmed = line.stripLeading();
            if (line.startsWith("Run ")) {
                inEchoedScript = true;
                continue;
            }
            if (inEchoedScript) {
                if (trimmed.startsWith("shell:") || trimmed.startsWith("env:")) {
                    if (trimmed.startsWith("shell:")) {
                        inEchoedScript = false;
                    }
                    continue;
                }
                if (line.startsWith("  ")) {
                    continue;
                }
                inEchoedScript = false;
            }
            output.add(line);
        }
        return String.join("\n", output).strip();
    }

    /**
     * Classifies a job log using both the job name/stage hint and actual runner output.
     *
     * @param jobName workflow job name (used as a stage hint when clear)
     * @param rawLog raw step/job log
     * @return normalized {@link Classification}
     */
    public static Classification classify(String jobName, String rawLog) {
        String runnerOutput = extractRunnerOutput(rawLog);
        String hint = jobName == null ? "" : jobName.toLowerCase(Locale.ROOT);
        String defaultStage = inferStage(hint);

        if (runnerOutput.isBlank()) {
            return new Classification("unknown", defaultStage, false, "");
        }
        if (MISSING_SECRET_LINE.matcher(runnerOutput).find()) {
            return new Classification("missing_secret", "deploy", false, runnerOutput);
        }
        if (VULNERABILITY_LINE.matcher(runnerOutput).find()) {
            return new Classification("dependency_vulnerability", "security", false, runnerOutput);
        }
        if (PERMISSION_DENIED_LINE.matcher(runnerOutput).find()) {
            return new Classification("permission_denied", defaultStage, false, runnerOutput);
        }
        if (HEALTH_CHECK_LINE.matcher(runnerOutput).find()) {
            return new Classification("health_check_failure", "deploy", false, runnerOutput);
        }
        if (NETWORK_TIMEOUT_LINE.matcher(runnerOutput).find()) {
            return new Classification("network_timeout", defaultStage, false, runnerOutput);
        }
        if (RATE_LIMIT_LINE.matcher(runnerOutput).find()) {
            return new Classification("api_rate_limit", defaultStage, false, runnerOutput);
        }
        if (FLAKY_MARKER_LINE.matcher(runnerOutput).find()) {
            return new Classification("flaky_test", "test", true, runnerOutput);
        }
        if (FORMAT_VIOLATION_LINE.matcher(runnerOutput).find()) {
            return new Classification("format_violation", "build", false, runnerOutput);
        }
        if (COMPILE_ERROR_LINE.matcher(runnerOutput).find()) {
            return new Classification("compilation_error", "build", false, runnerOutput);
        }
        if (TEST_FAILURE_LINE.matcher(runnerOutput).find()) {
            return new Classification("test_failure", "test", false, runnerOutput);
        }
        return new Classification("unknown", defaultStage, false, runnerOutput);
    }

    private static String inferStage(String jobHint) {
        if (jobHint.contains("deploy") || jobHint.contains("release")) {
            return "deploy";
        }
        if (jobHint.contains("security") || jobHint.contains("audit") || jobHint.contains("scan")) {
            return "security";
        }
        if (jobHint.contains("test")) {
            return "test";
        }
        return "build";
    }
}
