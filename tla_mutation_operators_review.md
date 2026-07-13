# TLA+ Mutation Operators for Mutation Testing

## Review in Light of MutDafny (Amaral et al., ICSE 2026)

Based on the TLA+ language constructs documented at [learntla.com](https://learntla.com/) and reviewed against the MutDafny paper (arXiv:2511.15403), which systematically identifies 40 mutation operators for the Dafny verification-aware language and evaluates them on 794 programs / 118,458 mutants.

---

## Key Takeaways from the Paper

MutDafny systematically identifies **40 mutation operators** (30 from established tools + 10 synthesized from Dafny bugfix commits) and evaluates them on 794 programs / 118,458 mutants. Their critical finding: **the operators that found the most real specification weaknesses were EVR (15), VER (14), ROR (7), BBR (7), and COR (6)** — not necessarily those with the highest survival rates, but those generating the most mutants overall.

The paper also establishes a standardized naming taxonomy (AOR, ROR, COR, LVR, etc.) that we align with for comparability with the broader mutation testing literature.

---

## Initial TLA+ Operator Selection (from learntla.com)

### 1. Logical / Boolean Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| AND↔OR | `/\` | `\/` |
| Negate | `P` | `~P` |
| Remove negation | `~P` | `P` |
| Constant swap | `TRUE` | `FALSE` |
| Implication weaken | `P => Q` | `P \/ Q` |
| Implication strengthen | `P => Q` | `P /\ Q` |
| Biconditional→Implication | `P <=> Q` | `P => Q` |

### 2. Relational Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Equals↔Not-equals | `=` | `#` |
| Relational boundary | `<` | `<=` |
| Relational direction | `<` | `>` |
| Relational swap | `<=` | `>=` |
| Membership negate | `\in` | `\notin` |
| Subset weaken | `\subseteq` | `\in` |

### 3. Arithmetic Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Add↔Subtract | `+` | `-` |
| Multiply↔Divide | `*` | `\div` |
| Off-by-one (increment) | `x + 1` | `x + 2` or `x` |
| Off-by-one (boundary) | `1..Len(seq)` | `1..Len(seq)+1` or `0..Len(seq)` |
| Modulo swap | `x % n` | `x \div n` |

### 4. Set Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Union↔Intersect | `\union` | `\intersect` |
| Union→Difference | `\union` | `\` |
| Intersect→Difference | `\intersect` | `\` |
| Empty set | `S` | `{}` |
| SUBSET removal | `SUBSET S` | `S` |
| Cross-product arity | `S \X S \X S` | `S \X S` |

### 5. Quantifier Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Forall↔Exists | `\A` | `\E` |
| Domain shrink | `\A x \in S:` | `\A x \in S \ {e}:` |
| Predicate drop | `\A i,j: i # j => P` | `\A i,j: P` (drops the guard) |

### 6. Temporal Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Always↔Eventually | `[]P` | `<>P` |
| Persistence swap | `<>[]P` | `[]<>P` |
| Remove temporal op | `[]P` | `P` |

### 7. Sequence Operator Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Head↔Tail | `Head(s)` | `Tail(s)` |
| Append drop | `Append(s, x)` | `s` |
| Concat→Append | `s \o t` | `Append(s, t)` |
| Index off-by-one | `seq[i]` | `seq[i+1]` |
| Length off-by-one | `Len(seq)` | `Len(seq) - 1` |

### 9. Initialization / Assignment Mutations

| Mutation | Original | Mutant |
|---|---|---|
| Determinize init | `x \in S` | `x = CHOOSE s \in S: TRUE` |
| Shrink init domain | `x \in 1..10` | `x \in 1..5` |
| Change initial value | `x = 0` | `x = 1` |
| Identity assignment | `x := x + 1` | `x := x` (stutter) |
| Swap assignment RHS | `x := a; y := b;` | `x := b; y := a;` |

### 10. Function / Structure Mutations

| Mutation | Original | Mutant |
|---|---|---|
| EXCEPT value | `[f EXCEPT ![k] = v]` | `[f EXCEPT ![k] = v+1]` |
| EXCEPT key | `[f EXCEPT ![k1] = v]` | `[f EXCEPT ![k2] = v]` |
| Domain swap | `[x \in S \|-> E]` | `[x \in T \|-> E]` |

### 11. CHOOSE / CASE Mutations

| Mutation | Original | Mutant |
|---|---|---|
| CHOOSE predicate | `CHOOSE x \in S: P(x)` | `CHOOSE x \in S: TRUE` |
| CHOOSE domain | `CHOOSE x \in S: P(x)` | `CHOOSE x \in T: P(x)` |
| CASE branch removal | `CASE c1 -> e1 [] c2 -> e2` | `CASE c1 -> e1` |
| CASE default swap | `[] OTHER -> e` | remove `OTHER` branch |

---

## Alignment with MutDafny's Framework

### What Aligns Well (Keep As-Is)

| Initial Category | Paper Equivalent | Verdict |
|---|---|---|
| **1. Logical/Boolean** (`/\`↔`\/`, `~` insert/delete, `TRUE`↔`FALSE`) | **COR** + **COI/COD** + **LVR** (boolean) | Well-aligned. COR is extended in MutDafny for Dafny's `==>`, `<==`, `<==>` — our treatment of TLA+'s `=>` and `<=>` mirrors this exactly. |
| **2. Relational** (`=`↔`#`, `<`↔`<=`, `\in`↔`\notin`) | **ROR** | Good coverage. ROR is among the top weakness-finders (7 mutants). The `\in`/`\notin`/`\subseteq` mutations are TLA+-specific extensions not in the paper. |
| **3. Arithmetic** (`+`↔`-`, `*`↔`\div`, off-by-one) | **AOR** + **LVR** (numeric) | Solid. The paper notes `/` and `%` form a restricted group in Dafny; similarly `\div` and `%` should form a restricted group in TLA+ (division by zero). |
| **6. Temporal** (`[]`↔`<>`, `<>[]`↔`[]<>`) | **No equivalent** | Completely novel to TLA+ — no analog in Dafny or any tool in the paper. **These are the most important TLA+-specific operators.** Keep. Fairness mutations and `~>` weakening are out of scope for now. |
| **5. Quantifier** (`\A`↔`\E`, domain shrink, guard drop) | **No direct equivalent** | Dafny has `forall`/`exists` but MutDafny doesn't explicitly target quantifier mutations. This is a critical TLA+-specific category. Keep. |

### What Needs Revision

**1. Missing: Expression Value Replacement (EVR)**

The paper's #1 weakness-finder. Some cases were implicitly covered (e.g., "Identity assignment" `x := x`) but there was no systematic EVR category. For TLA+:

| Operator | Example |
|---|---|
| Replace expression with default | `x + y` → `0`, `set \union {e}` → `set`, `seq \o s2` → `seq` |
| Replace boolean expression with `TRUE`/`FALSE` | `x \in S /\ y > 0` → `TRUE` |

This subsumes parts of the initial categories 4 (Set: "Empty set"), 7 (Sequence: "Append drop"), and 9 (Init: "Identity assignment").

**2. Missing: Variable Expression Replacement (VER)**

The paper's #2 weakness-finder and a novel operator. Partially covered by "Swap assignment RHS" but should be formalized:

| Operator | Example |
|---|---|
| Replace variable with same-type in-scope variable | `x := a + 1` → `x := b + 1` |
| Replace function argument variable | `f[i]` → `f[j]` where `j` is same type |

> **Implementation note**: TLA+ is untyped at the language level. Type compatibility will be determined by running TLC on the original spec to collect per-variable type information from the explored state space before enumeration. VER enumeration therefore depends on a prior TLC run and cannot be done from the AST alone.

**3. Missing: Boolean-Binary Expression Replacement (BBR)**

Replace any binary boolean expression with `TRUE` or `FALSE`. The paper found this is the 4th most effective weakness-finder (7 mutants). For TLA+:

| Operator | Example |
|---|---|
| Binary expression → TRUE/FALSE | `x < y` → `TRUE`, `a \in S` → `FALSE`, `P /\ Q` → `TRUE` |

**4. Missing: Collection Initialization Replacement (CIR)**

The paper's CIR replaces collection initialization with empty defaults. The initial set had "Empty set" (`S` → `{}`) but should generalize:

| Operator | Example |
|---|---|
| Set → empty | `{1,2,3}` → `{}` |
| Sequence → empty | `<<1,2,3>>` → `<<>>` |
| Function → identity/default | `[x \in S \|-> expr]` → `[x \in S \|-> x]` |

**5. Missing: Argument Swapping (SAR)**

Novel operator in MutDafny, empirically validated (923 mutants, 49.6% killed):

| Operator | Example |
|---|---|
| Swap operator/function arguments | `SubSeq(s, a, b)` → `SubSeq(s, b, a)` |
| Swap quantifier-bound variables | `\A i, j \in S: i < j => P(i,j)` → `\A i, j \in S: i < j => P(j,i)` |

**6. Missing: Conditional Block Extraction (CBE)**

Novel operator, 67.6% kill rate:

| Operator | Example |
|---|---|
| Extract one branch of IF | `IF c THEN a ELSE b` → `a` (remove the conditional entirely, keep one branch) |

The initial set had "Branch swap" (THEN↔ELSE) but not extraction.

### What to Remove or Deprioritize

Based on the paper's empirical data, some operators had zero or near-zero applicability:

| Initial Operator | Paper Evidence | Action |
|---|---|---|
| **CHOOSE domain swap** | No equivalent tested; niche | **Deprioritize** — CHOOSE is rarely used in large specs |
| **Cross-product arity** (`S \X S \X S` → `S \X S`) | No equivalent; would almost always produce an invalid mutant (type mismatch) | **Remove** — high invalid rate expected |
| **Merge order** (`f @@ g` → `g @@ f`) | No equivalent; `@@` is rare | **Deprioritize** |

---

## Revised Operator Set (Aligned with MutDafny Taxonomy)

Using the paper's naming conventions where applicable, and adding TLA+-specific categories:

| # | Operator ID | Name | TLA+ Scope | Paper Analog | Priority |
|---|---|---|---|---|---|
| 1 | **AOR** | Arithmetic Op Replacement | `+`↔`-`, `*`↔`\div`, `\div`↔`%` | AOR | High |
| 2 | **AOI** | Arithmetic Op Insertion | Insert unary `-` | AOI | Medium |
| 3 | **ROR** | Relational Op Replacement | `=`↔`#`, `<`↔`<=`↔`>`↔`>=`, `\in`↔`\notin`, `\subseteq`↔`\in` | ROR | **Critical** |
| 4 | **COR** | Conditional Op Replacement | `/\`↔`\/`, `=>`↔`/\`, `=>`↔`\/`, `<=>`↔`=>` | COR (extended) | **Critical** |
| 5 | **COI** | Conditional Op Insertion | Insert `~` before boolean expr | COI | High |
| 6 | **COD** | Conditional Op Deletion | Remove `~` | COD | High |
| 7 | **LVR** | Literal Value Replacement | `TRUE`↔`FALSE`, `0`→`1`, `n`→`n±1` | LVR | High |
| 8 | **BBR** | Boolean-Binary Expr Replacement | Replace `x < y`, `P /\ Q` etc. with `TRUE`/`FALSE` | BBR | **Critical** |
| 9 | **EVR** | Expression Value Replacement | Replace expressions with defaults (`0`, `{}`, `<<>>`, `TRUE`) | EVR | **Critical** |
| 10 | **VER** | Variable Expression Replacement | Replace variable with same-type in-scope variable | VER (novel) | **Critical** |
| 13 | **CIR** | Collection Init Replacement | `{1,2}` → `{}`, `<<1,2>>` → `<<>>` | CIR | Medium |
| 14 | **SAR** | Argument Swapping | Swap arguments of same type | SAR (novel) | Low |
| 16 | **SOR-set** | Set Op Replacement | `\union`↔`\intersect`↔`\` | TLA+-specific | High |
| 17 | **QOR** | Quantifier Op Replacement | `\A`↔`\E` | TLA+-specific | **Critical** |
| 18 | **QGW** | Quantifier Guard Weakening | Replace guard with a weaker predicate: `\A i,j: i#j => P` → `\A i,j: i<j => P` | TLA+-specific | High |
| 19 | **TOR** | Temporal Op Replacement | `[]`↔`<>`, `<>[]`↔`[]<>` | TLA+-specific | **Critical** |
| 20 | **TOD** | Temporal Op Deletion | `[]P` → `P`, `<>P` → `P` | TLA+-specific | **Critical** |
| 27 | **SEQ** | Sequence Op Replacement | `Head`↔`Tail`, `Len(s)`→`Len(s)±1`, `seq[i]`→`seq[i±1]` | TLA+-specific | Medium |
| 29 | **IVR** | Init Value Replacement | `x = 0` → `x = 1`, `x \in S` → `x = CHOOSE s \in S: TRUE` | Maps to LVR | Medium |
| 30 | **EXR** | EXCEPT Replacement | `[f EXCEPT ![k] = v]` → `[f EXCEPT ![k] = v±1]` | TLA+-specific | Medium |
| 31 | **CBE** | Conditional Block Extraction | `IF c THEN a ELSE b` → `a` or `b` (drop conditional, keep one branch) | CBE (novel) | Medium |

> **Index gaps** (11, 12, 15, 21–25): intentionally removed operators from a prior revision; numbering preserved for traceability.

---

## Summary of Changes from Initial to Revised Set

- **Added** 5 operators from the paper's most effective categories: **EVR**, **VER**, **BBR**, **CIR**, **CBE**
- **Added** 1 novel operator validated by the paper: **SAR**
- **Removed** 2 operators likely to produce mostly invalid mutants (cross-product arity, merge order)
- **Removed** EBD (26), LCR (28), and SDL — PlusCal-only; out of scope for TLA+-level mutation
- **Renamed** all operators to follow the established mutation testing taxonomy (AOR/ROR/COR/LVR/etc.)
- **Renamed** QGD → **QGW** (Quantifier Guard Weakening): mutation direction changed from deletion to weakening (replace guard with a weaker predicate) to keep kill/survive semantics uniform with all other operators
- **Grouped** TLA+-specific operators (temporal, quantifier, set) with distinct IDs since they have no analogs in the paper's framework
- **Marked priorities** based on the paper's empirical finding that high-volume generators (EVR, VER, ROR) find the most weaknesses, combined with TLA+-specific relevance (temporal/quantifier operators are unique and critical)
- **VER implementation strategy**: TLC-inferred types from state-space exploration; enumeration depends on a prior TLC run
- **Fairness mutations** and `~>` weakening: out of scope for now

The paper's core lesson — **mutate implementations to assess specification strength, where surviving mutants hint at underspecification** — maps directly to TLA+: if a mutated spec still satisfies an invariant or temporal property, that property may be too weak.

---

## References

- Hillel Wayne, *Learn TLA+*, https://learntla.com/
- Isabel Amaral, Alexandra Mendes, José Campos, *MutDafny: A Mutation-Based Approach to Assess Dafny Specifications*, ICSE 2026, arXiv:2511.15403
