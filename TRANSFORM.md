# TLA+ Spec Transformer

Transforms a TLA+ spec by swapping logical operators, then writes the result to a new file.

All commands are run from `tlaplus/`.

## Build

```bash
cd tlatools/org.lamport.tlatools
ant -f customBuild.xml info compile compile-test dist
cd ../..
```

## Transform a spec

Swap `\/` (OR) with `/\` (AND):

```bash
mkdir -p output
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar tlc2.tool.TransformingTLC \
  --swap-op '\lor' '\land' \
  --dump-transformed output/TwoPhase_mutated.tla \
  input/TwoPhase.tla
```

The `output/` directory must exist before running — it is not created automatically.

- `--swap-op '\lor' '\land'` — replace every OR with AND (swap `'\land'` and `'\lor'` to go the other direction)
- `--dump-transformed <output>` — path to write the transformed spec

## Model check a spec

```bash
java -cp tlatools/org.lamport.tlatools/dist/tla2tools.jar tlc2.TLC input/TwoPhase.tla
```

A `.cfg` file with the same base name must exist alongside the `.tla` file (e.g. `input/TwoPhase.cfg`).
