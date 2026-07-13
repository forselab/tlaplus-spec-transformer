# Decisions

## 2026-05-21: Rename OperatorSwapTransformer → LorLandSwapOperator

**Decision:**
Renamed the operator-swap class from `OperatorSwapTransformer` to `LorLandSwapOperator`
using `git mv`.

**Reason:**
`OperatorSwapTransformer` was too generic — the class is specifically a `\lor`↔`\land`
swap, not an arbitrary operator swap. The new name encodes the specific mutation and
its direction. Future swap operators (e.g., `=`→`#`) will be separate classes with
their own names, keeping each operator narrowly scoped.

**Consequences:**
- Class, file, and all references updated.
- The class now also implements `MutationOperator` in addition to `SpecTransformer`.

---

## 2026-05-21: Per-site mutation via index-stable re-enumeration

**Decision:**
`LorLandSwapMutation` (inner class) identifies its site by a stable integer index into
the list returned by `findMatchingSites(ModuleNode)`. `apply(freshModule)` re-calls
`findMatchingSites` on the fresh AST and picks `sites.get(siteIndex)`.

**Reason:**
Each `Mutation` instance is created during an initial enumeration parse, but `apply()`
is called against a *different*, freshly parsed `ModuleNode` for each TLC run (TLC
modifies the AST during model checking, so the same AST cannot be reused). Storing
a reference to the original `OpApplNode` would point into stale memory. Index-based
re-enumeration is safe because `findMatchingSites` does a deterministic depth-first
AST walk, so the order is stable across independent parses of the same source file.

**Alternatives considered:**
- Store `(line, column)` and re-find by location: works but requires an extra lookup by
  coordinates and is fragile if SANY ever changes location reporting.
- Deep-copy the entire `ModuleNode` per run and reuse the original node reference:
  SANY's AST is not designed for deep copying; this would require significant upstream
  changes.

**Consequences:**
- `LorLandSwapMutation` stores `final int siteIndex` only; no reference to the original
  `OpApplNode` is retained between enumeration and apply.
- `findMatchingSites` must remain deterministic — no HashMap iteration or unordered set
  traversal in the AST walk.

---

## 2026-05-21: TLC output suppression via ToolIO field assignment

**Decision:**
`MutationEngine` suppresses per-site TLC output (in non-verbose mode) by assigning
`ToolIO.out = sink` and `ToolIO.err = sink` directly (public static fields), in
addition to `System.setOut(sink)` / `System.setErr(sink)`.

**Reason:**
TLC routes all user-facing output through `util.ToolIO.out`/`ToolIO.err` rather than
writing to `System.out`/`System.err` directly. Setting only `System.setOut` suppresses
standard Java output but does not silence TLC's own messages. `ToolIO` exposes `out`
and `err` as public static `PrintStream` fields — direct assignment is the correct and
supported way to redirect them; there are no setter methods.

**Consequences:**
Both fields are saved before the run and restored in a `finally` block. The suppress
→ run → restore cycle is not thread-safe (static field), so concurrent campaign runs
on the same JVM would interfere. Single-threaded sequential campaign (current design)
is unaffected.

---

## 2026-05-20: SpecTransformer owns both AST mutation and text rewriting

**Decision:**
Add `collectEdits(ModuleNode, List<String>)` as a default method on `SpecTransformer`
so each transformer is responsible for both its AST mutation (`transform`) and its
corresponding source-text edits (`collectEdits`).

**Reason:**
The original design had `TlaFileRewriter` contain hardcoded knowledge of operator text
forms (`\\lor` → `\\/` etc.), making it necessary to modify `TlaFileRewriter` for every
new mutation type. Moving this knowledge into the transformer keeps the implementation
co-located and makes `TlaFileRewriter` a generic engine that requires no changes.

**Alternatives considered:**
- Keep `TlaFileRewriter` owning the operator map and pass `(sourceOp, targetOp)` strings
  to it: works for operator swaps but cannot generalise to structurally different mutations.
- Separate `FileRewriter` interface implemented optionally by transformers: adds another
  interface but no real benefit over a default method on the existing interface.

**Consequences:**
- `TlaFileRewriter.rewrite()` signature changed from
  `(path, output, sourceOp, targetOp, resolver)` to `(path, output, transformers)`.
- `OperatorSwapTransformer` now owns `OPERATOR_TEXT_FORMS` and the AST-walk for edits.
- New mutation types need only implement `SpecTransformer` — no other files change.

---

## 2026-05-20: Make TLC.checkEnvironment() public

**Decision:**
Changed `TLC.checkEnvironment()` from `private` to `public`.

**Reason:**
`TransformingTLC` (in package `tlc2.tool`) needed to call this method. The original code
used reflection with `setAccessible(true)` as a workaround, which is fragile and bypasses
access control. Making it `public` is the cleaner solution since the method only checks JVM
environment properties and has no security implications.

**Alternatives considered:**
- Move `TransformingTLC` into the `tlc2` package: would allow package-private access but
  changes the class path and entry point.
- Make `TransformingTLC` extend `TLC`: would allow `protected` access but creates an
  inheritance relationship that is conceptually wrong (TransformingTLC is a coordinator,
  not a subtype of TLC).

**Consequences:**
External callers can now call `tlc.checkEnvironment()` directly. The method is benign
(returns true except when the GC is non-ideal, in which case it only prints a warning).

---

## 2026-05-11: Two-phase text+AST strategy for dump-transformed

**Decision:**
`--dump-transformed` rewrites the source file via a separate SANY parse, independent of
the in-memory AST mutation used for model checking. The two paths do not share state.

**Reason:**
The in-memory AST mutation happens after SANY parsing and modifies operator references
directly on `OpApplNode` objects. These changes are not reflected back to the source
text. A second SANY parse on the original file gives clean location information for
text replacement without interfering with the model-checking run.

**Consequences:**
Text output may diverge from the in-memory mutation if `collectEdits` is not kept in
sync with `transform`. Each transformer is responsible for ensuring consistency between
the two methods. Tests should verify both.
