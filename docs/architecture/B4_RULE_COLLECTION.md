# B4 Rule Collection ADT

## Scope

Hanzila's B4 policy portion provides an immutable collection of complete rule values. Aryan owns the separate run-state repository. This work builds on the B2 contracts merged in PR #2 (`d03052d`). It does not parse DSL text or evaluate conditions; those are B5 and B6.

## Representation and meaning

`RuleSet` stores a private `List<PolicyRule>` in source-file order. Each `PolicyRule` stores a name, priority, condition tree, and typed `Action`. The condition tree covers the comparisons used by the submitted Assignment 2 rules: `kind`/`stage` text equality, `attempts` less-than, `knownFlaky` boolean equality, and conjunction. The nested values are immutable.

**Abstraction function (AF):** the private list represents one ordered deployment policy. A rule's list position is its position in the source file. B6 can use that order to break equal-priority ties; B4 does not choose a winner.

**Representation invariant (RI):** the private list exists, is not empty, contains no null rule, and has no repeated rule name. `PolicyRule` construction rejects blank names, negative priorities, and missing condition/action values. Condition constructors reject missing children and invalid comparison values.

The constructor checks input regardless of Java assertion settings, then stores a `List.copyOf` snapshot. `checkRep()` is private and called through `assert checkRep()` after construction and at the entry and exit of each public `RuleSet` operation. A constructor cannot check the representation on entry because its fields do not exist yet. The returned list is unmodifiable, and every nested rule, condition, and action is an immutable value.

## Test evidence and handoff

`RuleSetTest` covers source order, lookup, input-list mutation after construction, attempts to mutate the returned list, duplicate names, null rules, invalid rules, and invalid conditions. A focused white-box test also inspects the private final list and confirms it is unmodifiable. Run from the repository root with assertions enabled:

```powershell
.\mvnw.cmd -DargLine=-ea test
```

On the B4 policy branch, this command passed all nine tests: five B4 tests and four earlier B1/B2 tests. The B4 policy review gate remains open until Hanzila reviews this portion; the overall B4 gate also depends on Aryan's run-state repository.

B5 will turn the original `.dsl` text into `PolicyRule` values and hand them to `RuleSet`. B6 will inspect those values to choose a decision. The ten submitted rules and fifteen examples remain the acceptance fixtures for those later milestones.
