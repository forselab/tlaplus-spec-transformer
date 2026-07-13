# Handoff

## Current Goal

Research into mutation testing of TLA+ specifications. Infrastructure is now complete
for per-site mutation campaigns: enumerate all operator-swap sites in a spec, run TLC
independently on each mutant, and report kill/survive rates.

## Current State

Branch `transformer-develop`. As of 2026-06-03 (session 3), the following is complete:

- **Per-site mutation campaign** (`--run-campaign`) works end-to-end on TwoPhase.
- **Full mutation architecture**: `Mutation`, `MutationOperator`, `MutationResult`, `MutationEngine`.
- **`LorLandSwapOperator`** — `\lor`↔`\land` (handles `$DisjList`/`$ConjList` AST variants).
- **`GenericOpSwapOperator`** — reusable base for all standard `resetOperator`-style swaps.
  - **Source-module filtering** added: sites in imported standard modules (Integers,
    Sequences, TLC, etc.) are now excluded via `location.source()` == root module name.
  - **Module-context fallback** in `lookupTargetOp(ModuleNode)`: if target not in
    built-in global context, falls back to `rootModule.getContext().getSymbol(...)`.
    This is required for AOR (`+`, `-`, `*`, `\div`, `%`) and SEQ (`Head`, `Tail`)
    operators that are defined in standard modules, not SANY built-ins.
  - Graceful skip: if target operator is not in scope for this spec,
    `enumerate()` returns empty list instead of throwing.
- **`StandardMutationOperators`** factory — produces all standard operator groups:
  - `rorAll()` (11 pairs), `qorAll()` (4), `torAll()` (2), `todAll()` (2), `corAll()` (4),
    `codAll()` (1), `aorAll()` (7: +↔-, *→+, *→\div, \div→*, \div→%, %→\div),
    `seqAll()` (2: Head↔Tail), `sorAll()` (4), `lvrBoolAll()` (2)
  - `all()` → 37 operators total
- **`NumeralOffsetOperator`** — new class for LVR numeric:
  - Uses Java reflection to mutate `NumeralNode.private int value` in-place.
  - Two instances: `increment()` (n→n+1) and `decrement()` (n→n-1, skips 0).
  - Source-module filtering: only mutates literals in the root spec file.
  - Registered as both `MutationOperator` and `SpecTransformer`.
  - Static fields cache the `java.lang.reflect.Field` lookups for performance.
- **`TransformingTLC`** flags: `--ror`, `--qor`, `--tor`, `--tod`, `--cor`, `--cod`,
  `--aor`, `--seq`, `--sor`, `--lvr`, `--lvr-num`, `--all-operators`
  - `--all-operators` now includes 41 operators (37 standard + 2 LVR-num + LorLand if separate)
- **Key trick — TOD / COD via `$Nop`**: `$Nop` (arity 1, level 3) is a transparent
  pass-through in all TLC evaluation contexts. Swapping `[]`/`<>`/`\lnot` to `$Nop`
  effectively drops the operator.
- **Verified `--all-operators` campaign on TwoPhase**:
  - After source-module filtering fix: **47 sites, 32 killed, 15 survived, 68.1% score**
  - Previous (inflated, included standard-module sites): 67 sites, 32 killed, 35 survived, 47.8%
  - The 20-site difference was all "survived" mutations inside imported standard modules.
- **Verified new operators on TestArithSeq** (spec with `EXTENDS Integers, Sequences`):
  - `AOR(+→-)`: 1 site, `AOR(-→+)`: 1 site, `SEQ(Tail→Head)`: 1 site
  - `LVR(n→n+1)`: 10 sites, `LVR(n→n-1)`: 8 sites (skips 0-value literals)
  - All 21 sites killed (100%) — invariant `x >= 0 /\ x <= 5` is tight

**Important**: Run from repo root (not from `tlatools/org.lamport.tlatools/`):
```bash
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar:tlatools/org.lamport.tlatools/class \
  tlc2.tool.TransformingTLC --all-operators --run-campaign \
  -config input/TwoPhase.cfg input/TwoPhase
```

## Important Files

| Path | Purpose |
|---|---|
| `TRANSFORM.md` | Build and usage instructions |
| `input/TwoPhase.tla` + `input/TwoPhase.cfg` | Primary test spec (Two-Phase Commit) |
| `input/TCommit.tla` + `input/TCommit.cfg` | Supporting spec imported by TwoPhase |
| `input/TestArithSeq.tla` + `input/TestArithSeq.cfg` | Test spec with arithmetic+sequences |
| `tlatools/.../src/tlc2/tool/impl/SpecTransformer.java` | Core interface; `TextEdit` type; extension point |
| `tlatools/.../src/tlc2/tool/impl/Mutation.java` | Interface for one mutation site |
| `tlatools/.../src/tlc2/tool/impl/MutationOperator.java` | Interface that enumerates `Mutation` sites |
| `tlatools/.../src/tlc2/tool/impl/MutationResult.java` | `KILLED / SURVIVED / ERROR` outcome |
| `tlatools/.../src/tlc2/tool/MutationEngine.java` | Campaign runner |
| `tlatools/.../src/tlc2/tool/impl/LorLandSwapOperator.java` | `\lor`↔`\land` swap |
| `tlatools/.../src/tlc2/tool/impl/GenericOpSwapOperator.java` | Reusable operator-swap base |
| `tlatools/.../src/tlc2/tool/impl/StandardMutationOperators.java` | Factory for 37 standard operators |
| `tlatools/.../src/tlc2/tool/impl/NumeralOffsetOperator.java` | LVR numeric (reflection-based) |
| `tlatools/.../src/tlc2/tool/impl/TlaFileRewriter.java` | File rewriter for `--dump-transformed` |
| `tlatools/.../src/tlc2/tool/TransformingTLC.java` | CLI entry point |
| `tlatools/.../dist/tla2tools.jar` | Built artifact (not committed) |

(prefix `tlatools/org.lamport.tlatools/src` omitted above for brevity)

## Commands That Worked

```bash
# Build — two separate steps required to avoid stale jar on macOS
cd tlatools/org.lamport.tlatools
ant -f customBuild.xml clean compile && ant -f customBuild.xml dist
cd ../..

# Verify original spec passes
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar tlc2.TLC \
  -config input/TwoPhase.cfg input/TwoPhase

# Full --all-operators campaign on TwoPhase (41 operators, 47 sites, 32 killed, 68.1%)
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar:tlatools/org.lamport.tlatools/class \
  tlc2.tool.TransformingTLC --all-operators --run-campaign input/TwoPhase.tla

# New operators on arithmetic+sequence spec (21 sites, 21 killed, 100%)
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar:tlatools/org.lamport.tlatools/class \
  tlc2.tool.TransformingTLC --aor --seq --lvr-num --run-campaign input/TestArithSeq.tla
```

> **Shell quoting**: always use `'\lor'` (single quotes, one backslash). `'\\lor'` (two
> backslashes) produces a zero-site enumeration because it does not match any UniqueString.

> **Build note**: `ant -f customBuild.xml clean compile dist` (single invocation) produces
> a stale jar on macOS (classes missing). Always use two separate `&&`-chained commands.

## Commands That Failed

```bash
# Test compilation — pre-existing upstream failures in test/tlc2/debug/
ant -f customBuild.xml compile-test
```

Does not affect the mutation pipeline.

## Verified Campaign Output (TwoPhase, 2026-05-21)

```
Parsing spec for enumeration: input/TwoPhase
  LorLandSwap(\lor→\land): 8 site(s)
Total: 8 mutation site(s) across 1 operator(s).

[1/8] LorLandSwap \lor→\land at line 41 [index 0]  → SURVIVED  (exit=0)
[2/8] LorLandSwap \lor→\land at line 34 [index 1]  → SURVIVED  (exit=0)
[3/8] LorLandSwap \lor→\land at line 139 [index 2] → KILLED    (exit=2114)
[4/8] LorLandSwap \lor→\land at line 139 [index 3] → KILLED    (exit=2114)
[5/8] LorLandSwap \lor→\land at line 141 [index 4] → KILLED    (exit=2114)
[6/8] LorLandSwap \lor→\land at line 141 [index 5] → SURVIVED  (exit=0)
[7/8] LorLandSwap \lor→\land at line 141 [index 6] → SURVIVED  (exit=0)
[8/8] LorLandSwap \lor→\land at line 141 [index 7] → SURVIVED  (exit=0)

=== Mutation Testing Summary ===
  Total:    8  |  Killed: 3  |  Survived: 5  |  Error: 0  |  Score: 37.5%
```

Lines 34 and 41 are from `TCommit.tla` (via `INSTANCE`); their mutations survive because
the refinement theorem is stated but not model-checked by TLC. Lines 139–141 are `TPNext`
disjunctions; mutations that create impossible conjunctions cause deadlock → KILLED.
The 5 survivors reflect that `TwoPhase.cfg` checks only `TPTypeOK` (type-correctness),
with no liveness or consistency invariants.

## Architecture of the Mutation Pipeline

```
TransformingTLC.main()
  │
  ├─ --swap-op  → LorLandSwapOperator added to both transformers[] and operators[]
  ├─ --dump-transformed → TlaFileRewriter.rewrite(specFile, dumpFile, transformers)
  │       └─ fresh SANY parse; collectEdits() per transformer; TextEdit in reverse order
  │
  ├─ --run-campaign → MutationEngine(specFile, tlcArgs, operators, verbose).run()
  │       └─ parse once for enumeration
  │          for each Mutation in each MutationOperator.enumerate():
  │            create fresh TLC; wrap Mutation as SpecTransformer adapter; run
  │            record MutationResult(KILLED/SURVIVED/ERROR)
  │          print summary; list survivors
  │
  └─ (default) TLC.setSpecTransformers(transformers)
       └─ SpecProcessor: transformer.transform() after SANY parse → model-check mutated AST
```

## How to Add a New Mutation Operator

1. Create `MyOperator implements MutationOperator` (and optionally `SpecTransformer`):
   - `enumerate(ModuleNode)` → `List<Mutation>`, one per site, stable index-based identity
   - `name()` → e.g. `"NegatePredicates"`
   - Inner class `MyMutation implements Mutation`:
     - `apply(ModuleNode)` — re-enumerate on fresh AST, pick by index, mutate in-place
     - `describe()` — `"MyOp at line 42 [index 3]"`
2. Register in `TransformingTLC.main()`: add to `operators` list (and `transformers` for
   backward-compat single-run mode if desired).
3. No other files change.

## Open Issues

- No automated tests for any mutation class.
- `TlaFileRewriter` / `collectEdits` uses `indexOf` line-range scan — can false-match in
  comments or string literals. Fix: use exact column from SANY `Location`.
- **Overlapping sites in compound mutants** (deferred): applying two `Mutation.apply()`
  calls to the same fresh AST where sites overlap produces unintended double mutations.
- Lines 34 and 41 (TCommit.tla via INSTANCE) survive because `THEOREM TPSpec => TC!TCSpec`
  is not checked by TLC. Adding `PROPERTY TC!TCSpec` to the config would kill them.
- `output/` directory must be created manually before `--dump-transformed`.

## Next Steps

1. **Strengthen TwoPhase.cfg** — add `INVARIANT TPConsistent` and/or `PROPERTY TC!TCSpec`
   to raise the mutation score and validate that stronger specs kill more mutants.
2. **Medium-complexity operators** (deferred) — need new-node creation or parent tracking:
   - COI (`\lnot` insert): wrap expression in new `OpApplNode(\lnot, [expr])`
   - BBR (replace boolean expr with TRUE/FALSE): needs new-node creation
   - CBE (`$IfThenElse` branch extraction): arity change from 3→1
   - QGW (quantifier guard weakening): needs guard expression access
3. **Fix `collectEdits` column matching** — use SANY `Location.beginColumn()` instead
   of `indexOf` to eliminate false-match risk.
4. **Write unit tests** — at minimum for `GenericOpSwapOperator.enumerate()` and
   `GenericMutation.apply()`.
5. **Compound mutations** — apply two mutations to the same AST; detect/skip overlapping
   sites.

## Last Updated

2026-06-03 (session 3) — branch `transformer-develop`
