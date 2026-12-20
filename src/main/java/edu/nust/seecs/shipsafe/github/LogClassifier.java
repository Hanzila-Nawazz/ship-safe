package edu.nust.seecs.shipsafe.github;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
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

    private static final Pattern LOG_TIMESTAMP = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?Z ");
    private static final Pattern TERMINAL_ESCAPE = Pattern.compile("\\x1b\\[[0-?]*[ -/]*[@-~]");

    private static final Pattern COMPILE_ERROR_LINE = Pattern.compile(
            "(?im)(?:^\\s*(?:\\d{4}-\\d{2}-\\d{2}T\\S+Z )?\\S+\\.java:\\d+: error:|\\[ERROR\\]\\s+[^\\n]+\\.java:\\[\\d+,\\d+\\]|COMPILATION ERROR|cannot find symbol|incompatible types)");

    private static final Pattern TEST_FAILURE_LINE = Pattern.compile(
            "(?im)(?:AssertionError|AssertionFailedError|Tests run:.*(?:Failures|Errors):\\s*[1-9]|FAILURES!!!|Test\\s+\\S+\\s+FAILED)");

    private static final Pattern MISSING_SECRET_LINE = Pattern.compile(
            "(?im)(?:Required deployment secret\\s+\\S+\\s+is missing|missing secret|secret\\s+\\S+\\s+(?:is\\s+)?(?:missing|not set|not found))");

    private static final Pattern PERMISSION_DENIED_LINE = Pattern.compile(
            "(?im)(?:Resource not accessible by integration|Permission denied|403 Forbidden|insufficient permissions)");

    private static final Pattern VULNERABILITY_LINE = Pattern.compile(
            "(?im)(?:CVE-\\d{4}-\\d+|dependency vulnerability|\\b(?:(\\d+)\\s+)?(?:critical|high) severity\\b)");

    private static final Pattern HEALTH_CHECK_LINE = Pattern.compile(
            "(?im)(?:health\\s*check\\s*failed|/health\\s+returned\\s+5\\d\\d|readiness probe failed)");

    private static final Pattern NETWORK_TIMEOUT_LINE = Pattern.compile(
            "(?im)(?:ConnectTimeoutException|Read timed out|Connection timed out|Connection reset|ETIMEDOUT)");

    private static final Pattern RATE_LIMIT_LINE = Pattern.compile(
            "(?im)(?:API rate limit exceeded|secondary rate limit|429 Too Many Requests)");

    private static final Pattern FORMAT_VIOLATION_LINE = Pattern.compile(
            "(?im)(?:SpotlessCheck[^\\n]*(?:failed|failure)|format violation|formatting check failed|import order violation|checkstyle violation)");

    private static final Pattern FLAKY_MARKER_LINE = Pattern.compile(
            "(?im)(?:KNOWN_FLAKY(?:\\s*=\\s*true\\b|(?=\\s*$))|@Flaky|known flaky test)");

    private LogClassifier() {
    }

    /**
     * Extracts actual runner output by stripping echoed GitHub Actions {@code Run ...}
     * script headers. Raw logs wrap the echoed script, shell, and environment in a
     * GitHub Actions group. Copied excerpts may only include the plain script header.
     *
     * @param rawLog raw job or step log
     * @return runner output excluding echoed script lines
     * @implNote Precondition: none. Postcondition: echoed script headers are excluded; input is unchanged.
     */
    public static String extractRunnerOutput(String rawLog) {
        if (rawLog == null || rawLog.isBlank()) {
            return "";
        }
        String normalized = rawLog.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<String> output = new ArrayList<>();
        boolean inEchoedScript = false;
        boolean inEchoedGroup = false;

        for (String line : lines) {
            String printable = TERMINAL_ESCAPE.matcher(line).replaceAll("");
            String content = LOG_TIMESTAMP.matcher(printable).replaceFirst("");
            if (inEchoedGroup) {
                inEchoedGroup = !content.equals("##[endgroup]");
                continue;
            }
            if (content.startsWith("##[group]Run ")) {
                inEchoedGroup = true;
                inEchoedScript = false;
                continue;
            }
            if (content.startsWith("Run ")) {
                inEchoedScript = true;
                continue;
            }
            if (inEchoedScript) {
                String trimmed = content.stripLeading();
                if (trimmed.startsWith("shell:") || trimmed.startsWith("env:")) {
                    continue;
                }
                if (content.startsWith("  ")) {
                    continue;
                }
                inEchoedScript = false;
            }
            output.add(printable);
        }
        return String.join("\n", output).strip();
    }

    /**
     * Classifies a job log using both the job name/stage hint and actual runner output.
     *
     * @param jobName workflow job name (used as a stage hint when clear)
     * @param rawLog raw step/job log
     * @return normalized {@link Classification}
     * @implNote Precondition: none. Postcondition: returns a normalized classification without external actions.
     */
    public static Classification classify(String jobName, String rawLog) {
        String runnerOutput = extractRunnerOutput(rawLog);
        String hint = jobName == null ? "" : jobName.toLowerCase(Locale.ROOT);
        String defaultStage = inferStage(hint);

        if (runnerOutput.isBlank()) {
            return new Classification("unknown", defaultStage, false, "");
        }
        Matcher match = MISSING_SECRET_LINE.matcher(runnerOutput);
        if (match.find()) {
            return new Classification("missing_secret", "deploy", false, prioritizeEvidence(runnerOutput, match));
        }
        Matcher securityMatch = VULNERABILITY_LINE.matcher(runnerOutput);
        while (securityMatch.find()) {
            if (securityMatch.group(1) == null || !securityMatch.group(1).matches("0+")) {
                return new Classification("dependency_vulnerability", "security", false,
                        prioritizeEvidence(runnerOutput, securityMatch));
            }
        }
        if (match.usePattern(PERMISSION_DENIED_LINE).reset().find()) {
            return new Classification("permission_denied", defaultStage, false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(HEALTH_CHECK_LINE).reset().find()) {
            return new Classification("health_check_failure", "deploy", false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(NETWORK_TIMEOUT_LINE).reset().find()) {
            return new Classification("network_timeout", defaultStage, false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(RATE_LIMIT_LINE).reset().find()) {
            return new Classification("api_rate_limit", defaultStage, false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(FLAKY_MARKER_LINE).reset().find()) {
            return new Classification("flaky_test", "test", true, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(FORMAT_VIOLATION_LINE).reset().find()) {
            return new Classification("format_violation", "build", false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(COMPILE_ERROR_LINE).reset().find()) {
            return new Classification("compilation_error", "build", false, prioritizeEvidence(runnerOutput, match));
        }
        if (match.usePattern(TEST_FAILURE_LINE).reset().find()) {
            return new Classification("test_failure", "test", false, prioritizeEvidence(runnerOutput, match));
        }
        return new Classification("unknown", defaultStage, false, runnerOutput);
    }

    private static String prioritizeEvidence(String runnerOutput, Matcher match) {
        int start = runnerOutput.lastIndexOf('\n', match.start() - 1) + 1;
        if (start == 0) {
            return runnerOutput;
        }
        int end = runnerOutput.indexOf('\n', match.end());
        if (end < 0) {
            end = runnerOutput.length();
        }

        // The excerpt is bounded, so put the diagnostic before any long setup output.
        String diagnostic = runnerOutput.substring(start, end);
        return diagnostic + "\n" + runnerOutput.substring(0, start) + runnerOutput.substring(end);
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
