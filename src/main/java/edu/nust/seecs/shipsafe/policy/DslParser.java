package edu.nust.seecs.shipsafe.policy;

import edu.nust.seecs.shipsafe.core.Action;
import edu.nust.seecs.shipsafe.policy.antlr.ShipSafeRulesBaseVisitor;
import edu.nust.seecs.shipsafe.policy.antlr.ShipSafeRulesLexer;
import edu.nust.seecs.shipsafe.policy.antlr.ShipSafeRulesParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;

/**
 * Converts deployment DSL text into a complete immutable policy without executing it.
 * A caller can show diagnostics instead of crashing when policy text is malformed.
 */
public final class DslParser {

    /**
     * Parses one UTF-8 policy's text into ordered rules or source diagnostics.
     *
     * @param source non-null DSL text
     * @return complete rule set on success, otherwise line/column diagnostics
     * @throws IllegalArgumentException if source is null
     * @implNote Precondition: source is non-null. Postcondition: no rule action or
     * external operation occurs; a partial policy is never returned.
     */
    public ParseResult parse(String source) {
        if (source == null) {
            throw new IllegalArgumentException("policy text must not be null");
        }
        List<ParseDiagnostic> problems = new ArrayList<>();
        BaseErrorListener errors = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                    int line, int charPositionInLine, String message, RecognitionException cause) {
                if (offendingSymbol instanceof Token token && token.getType() == Token.EOF) {
                    problems.add(endOfContentDiagnostic(source, message));
                } else {
                    problems.add(new ParseDiagnostic(line, charPositionInLine + 1, message));
                }
            }
        };
        ShipSafeRulesLexer lexer = new ShipSafeRulesLexer(CharStreams.fromString(source));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        ShipSafeRulesParser parser = new ShipSafeRulesParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        ShipSafeRulesParser.PolicyContext tree = parser.policy();
        if (!problems.isEmpty()) {
            return new ParseResult(Optional.empty(), problems);
        }

        RuleVisitor visitor = new RuleVisitor();
        List<PolicyRule> rules = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ShipSafeRulesParser.RuleDeclContext declaration : tree.ruleDecl()) {
            try {
                PolicyRule rule = visitor.visitRuleDecl(declaration);
                if (!names.add(rule.name())) {
                    throw new IllegalArgumentException("duplicate rule name: " + rule.name());
                }
                rules.add(rule);
            } catch (IllegalArgumentException problem) {
                problems.add(new ParseDiagnostic(declaration.getStart().getLine(),
                        declaration.getStart().getCharPositionInLine() + 1, problem.getMessage()));
            }
        }
        if (!problems.isEmpty()) {
            return new ParseResult(Optional.empty(), problems);
        }
        return new ParseResult(Optional.of(new RuleSet(rules)), List.of());
    }

    private static final class RuleVisitor extends ShipSafeRulesBaseVisitor<PolicyRule> {
        private final ConditionVisitor conditions = new ConditionVisitor();
        private final ActionVisitor actions = new ActionVisitor();

        @Override
        public PolicyRule visitRuleDecl(ShipSafeRulesParser.RuleDeclContext context) {
            String name = context.NAME().getText();
            int priority = parseNumber(context.INT().getText(), "priority");
            Condition condition = conditions.visit(context.condition());
            Action action = actions.visit(context.action());
            if (action instanceof Action.Retry && !hasAttemptLimit(condition)) {
                throw new IllegalArgumentException("retry needs an attempts < limit condition");
            }
            return new PolicyRule(name, priority, condition, action);
        }

        private boolean hasAttemptLimit(Condition condition) {
            if (condition instanceof Condition.AttemptsLessThan) {
                return true;
            }
            if (condition instanceof Condition.And both) {
                return hasAttemptLimit(both.left()) || hasAttemptLimit(both.right());
            }
            return false;
        }
    }

    private static final class ConditionVisitor extends ShipSafeRulesBaseVisitor<Condition> {
        @Override
        public Condition visitCondition(ShipSafeRulesParser.ConditionContext context) {
            Condition result = visit(context.comparison(0));
            for (int i = 1; i < context.comparison().size(); i++) {
                result = new Condition.And(result, visit(context.comparison(i)));
            }
            return result;
        }

        @Override
        public Condition visitTextComparison(ShipSafeRulesParser.TextComparisonContext context) {
            Condition.TextField field = context.KIND() != null
                    ? Condition.TextField.KIND : Condition.TextField.STAGE;
            return new Condition.TextEquals(field, unquote(context.STRING().getText()));
        }

        @Override
        public Condition visitAttemptsComparison(ShipSafeRulesParser.AttemptsComparisonContext context) {
            int value = parseNumber(context.INT().getText(), "attempt count");
            return context.LT() != null
                    ? new Condition.AttemptsLessThan(value) : new Condition.AttemptsEquals(value);
        }

        @Override
        public Condition visitBooleanComparison(ShipSafeRulesParser.BooleanComparisonContext context) {
            return new Condition.BooleanEquals(context.TRUE() != null);
        }
    }

    private static final class ActionVisitor extends ShipSafeRulesBaseVisitor<Action> {
        @Override
        public Action visitRetryAction(ShipSafeRulesParser.RetryActionContext context) {
            return new Action.Retry(parseNumber(context.INT().getText(), "retry delay"));
        }

        @Override
        public Action visitProposeFixAction(ShipSafeRulesParser.ProposeFixActionContext context) {
            String fixer = unquote(context.STRING().getText());
            if (!fixer.equals("java_format")) {
                throw new IllegalArgumentException("fixer is not allowlisted: " + fixer);
            }
            return new Action.ProposeFix(fixer);
        }

        @Override
        public Action visitSuggestAction(ShipSafeRulesParser.SuggestActionContext context) {
            return new Action.Suggest(unquote(context.STRING().getText()));
        }

        @Override
        public Action visitEscalateAction(ShipSafeRulesParser.EscalateActionContext context) {
            return new Action.Escalate(unquote(context.STRING().getText()));
        }
    }

    private static String unquote(String quoted) {
        return quoted.substring(1, quoted.length() - 1);
    }

    private static int parseNumber(String digits, String label) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException problem) {
            throw new IllegalArgumentException(label + " exceeds the supported integer range", problem);
        }
    }

    private static ParseDiagnostic endOfContentDiagnostic(String source, String message) {
        String content = source.stripTrailing();
        int line = 1;
        int column = 1;
        for (int i = 0; i < content.length(); i++) {
            char current = content.charAt(i);
            if (current == '\n') {
                line++;
                column = 1;
            } else if (current != '\r') {
                column++;
            }
        }
        return new ParseDiagnostic(line, column, message);
    }
}
