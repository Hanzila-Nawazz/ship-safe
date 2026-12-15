grammar ShipSafeRules;

policy: ruleDecl+ EOF;

ruleDecl: RULE NAME PRIORITY INT WHEN condition THEN action SEMI;

condition: comparison (AND comparison)*;

comparison
    : (KIND | STAGE) EQ STRING                 # textComparison
    | ATTEMPTS (EQ | LT) INT                    # attemptsComparison
    | KNOWN_FLAKY EQ (TRUE | FALSE)             # booleanComparison
    ;

action
    : RETRY LPAREN INT RPAREN                   # retryAction
    | PROPOSE_FIX LPAREN STRING RPAREN          # proposeFixAction
    | SUGGEST LPAREN STRING RPAREN              # suggestAction
    | ESCALATE LPAREN STRING RPAREN             # escalateAction
    ;

RULE: 'rule';
PRIORITY: 'priority';
WHEN: 'when';
THEN: 'then';
AND: 'and';
KIND: 'kind';
STAGE: 'stage';
ATTEMPTS: 'attempts';
KNOWN_FLAKY: 'knownFlaky';
TRUE: 'true';
FALSE: 'false';
RETRY: 'retry';
PROPOSE_FIX: 'propose_fix';
SUGGEST: 'suggest';
ESCALATE: 'escalate';
EQ: '==';
LT: '<';
LPAREN: '(';
RPAREN: ')';
SEMI: ';';
NAME: [A-Z] [A-Z0-9_]*;
INT: [0-9]+;
STRING: '"' ~["\r\n]* '"';
IDENTIFIER: [a-zA-Z_] [a-zA-Z_0-9]*;
LINE_COMMENT: '#' ~[\r\n]* -> skip;
WS: [ \t\r\n]+ -> skip;
