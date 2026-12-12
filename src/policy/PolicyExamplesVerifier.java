import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small, dependency-free checker for the Assignment 2 rule file and examples.
 * The semester project will replace this limited parser with ANTLR.
 */
class PolicyExamplesVerifier {
    private static final Pattern RULE = Pattern.compile(
            "^rule ([A-Z][A-Z0-9_]*) priority ([0-9]+) when (.+) then "
                    + "(retry\\([0-9]+\\)|(?:propose_fix|suggest|escalate)\\(\"[^\"]*\"\\));$");
    private static final Pattern CONDITION = Pattern.compile(
            "^(kind|stage|attempts|knownFlaky) (==|<) (\"[^\"]*\"|[0-9]+|true|false)$");
    private static final Set<String> STAGES = Set.of("build", "test", "security", "deploy");

    private record Event(String kind, String stage, int attempts, boolean knownFlaky) {}
    private record Condition(String field, String operator, String literal) {
        boolean matches(Event event) {
            return switch (field) {
                case "kind" -> event.kind().equals(unquote(literal));
                case "stage" -> event.stage().equals(unquote(literal));
                case "knownFlaky" -> event.knownFlaky() == Boolean.parseBoolean(literal);
                case "attempts" -> operator.equals("<")
                        ? event.attempts() < Integer.parseInt(literal)
                        : event.attempts() == Integer.parseInt(literal);
                default -> throw new IllegalStateException("Unexpected field: " + field);
            };
        }
    }
    private record Rule(String name, int priority, List<Condition> conditions, String action) {
        boolean matches(Event event) {
            return conditions.stream().allMatch(condition -> condition.matches(event));
        }
        String actionName() {
            return action.substring(0, action.indexOf('('));
        }
    }
    private record Decision(String ruleName, String actionName) {}

    /**
     * Validates the rule file and checks every supplied example.
     *
     * @param args optional paths to the DSL file and TSV examples, in that order
     * @throws IOException if a source file cannot be read
     * @throws IllegalArgumentException if a rule or example is invalid
     * @implNote Precondition: supplied paths refer to readable UTF-8 files.
     * Postcondition: prints a pass summary only when all examples match.
     */
    public static void main(String[] args) throws IOException {
        if (args.length > 2) {
            throw new IllegalArgumentException("Usage: java PolicyExamplesVerifier.java [rules.dsl] [examples.tsv]");
        }
        Path rulesPath = Path.of(args.length > 0 ? args[0] : "deployment_rules.dsl");
        Path examplesPath = Path.of(args.length > 1 ? args[1] : "policy_examples.tsv");
        List<Rule> rules = readRules(rulesPath);
        int exampleCount = checkExamples(examplesPath, rules);
        System.out.println("PASS: " + rules.size() + " valid rules; " + exampleCount + " matching examples.");
    }

    private static List<Rule> readRules(Path path) throws IOException {
        List<Rule> rules = new ArrayList<>();
        Set<String> names = new HashSet<>();
        int lineNumber = 0;
        for (String rawLine : Files.readAllLines(path)) {
            lineNumber++;
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Matcher match = RULE.matcher(line);
            if (!match.matches()) {
                throw new IllegalArgumentException(path + ":" + lineNumber + ": invalid rule syntax");
            }
            String name = match.group(1);
            if (!names.add(name)) {
                throw new IllegalArgumentException(path + ":" + lineNumber + ": duplicate rule " + name);
            }
            int priority = Integer.parseInt(match.group(2));
            List<Condition> conditions = new ArrayList<>();
            for (String expression : match.group(3).split(" and ")) {
                Matcher condition = CONDITION.matcher(expression);
                if (!condition.matches()) {
                    throw new IllegalArgumentException(path + ":" + lineNumber + ": invalid condition " + expression);
                }
                String field = condition.group(1);
                String operator = condition.group(2);
                String literal = condition.group(3);
                requireValidType(path, lineNumber, field, operator, literal);
                conditions.add(new Condition(field, operator, literal));
            }
            String action = match.group(4);
            if (action.startsWith("retry(")
                    && conditions.stream().noneMatch(c -> c.field().equals("attempts") && c.operator().equals("<"))) {
                throw new IllegalArgumentException(path + ":" + lineNumber + ": retry needs an attempts limit");
            }
            if (action.startsWith("retry(")
                    && Integer.parseInt(action.substring(6, action.length() - 1)) == 0) {
                throw new IllegalArgumentException(path + ":" + lineNumber + ": retry delay must be positive");
            }
            if (action.startsWith("propose_fix(") && !action.equals("propose_fix(\"java_format\")")) {
                throw new IllegalArgumentException(path + ":" + lineNumber + ": fixer is not allowlisted");
            }
            rules.add(new Rule(name, priority, List.copyOf(conditions), action));
        }
        if (rules.size() < 10) {
            throw new IllegalArgumentException("Assignment 2 needs at least 10 rules; found " + rules.size());
        }
        // Java's stable sort preserves source order when priorities are equal.
        rules.sort(Comparator.comparingInt(Rule::priority).reversed());
        return rules;
    }

    private static void requireValidType(Path path, int lineNumber, String field, String operator, String literal) {
        boolean quoted = literal.startsWith("\"") && literal.endsWith("\"");
        boolean valid = switch (field) {
            case "kind", "stage" -> operator.equals("==") && quoted;
            case "knownFlaky" -> operator.equals("==") && (literal.equals("true") || literal.equals("false"));
            case "attempts" -> !quoted && literal.matches("[0-9]+");
            default -> false;
        };
        if (!valid) {
            throw new IllegalArgumentException(path + ":" + lineNumber + ": type/operator mismatch for " + field);
        }
    }

    private static int checkExamples(Path path, List<Rule> rules) throws IOException {
        List<String> lines = Files.readAllLines(path);
        String header = "case\tkind\tstage\tattempts\tknownFlaky\texpectedRule\texpectedAction";
        if (lines.isEmpty() || !lines.get(0).equals(header)) {
            throw new IllegalArgumentException(path + ": invalid TSV header");
        }
        int checked = 0;
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank() || lines.get(i).startsWith("#")) {
                continue;
            }
            String[] cells = lines.get(i).split("\t", -1);
            if (cells.length != 7 || !STAGES.contains(cells[2])
                    || !cells[3].matches("[0-9]+")
                    || !(cells[4].equals("true") || cells[4].equals("false"))) {
                throw new IllegalArgumentException(path + ":" + (i + 1) + ": invalid example");
            }
            Event event = new Event(cells[1], cells[2], Integer.parseInt(cells[3]),
                    Boolean.parseBoolean(cells[4]));
            Rule matched = rules.stream().filter(rule -> rule.matches(event)).findFirst().orElse(null);
            Decision actual = matched == null
                    ? new Decision("DEFAULT", "escalate")
                    : new Decision(matched.name(), matched.actionName());
            if (!actual.ruleName().equals(cells[5]) || !actual.actionName().equals(cells[6])) {
                throw new IllegalArgumentException(path + ":" + (i + 1) + ": " + cells[0]
                        + " expected " + cells[5] + "/" + cells[6]
                        + " but got " + actual.ruleName() + "/" + actual.actionName());
            }
            System.out.println("PASS " + cells[0] + " -> " + actual.ruleName() + " / " + actual.actionName());
            checked++;
        }
        if (checked < 11) {
            throw new IllegalArgumentException("Need 10 rule examples and an unknown-failure example");
        }
        return checked;
    }

    private static String unquote(String value) {
        return value.substring(1, value.length() - 1);
    }
}
