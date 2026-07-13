package tlc2.tool;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import tla2sany.drivers.SANY;
import tla2sany.modanalyzer.SpecObj;
import tla2sany.output.LogLevel;
import tla2sany.output.SimpleSanyOutput;
import tla2sany.semantic.ExternalModuleTable;
import tla2sany.semantic.ModuleNode;
import tlc2.TLC;
import tlc2.tool.impl.Mutation;
import tlc2.tool.impl.MutationOperator;
import tlc2.tool.impl.MutationResult;
import tlc2.tool.impl.MutationResult.Outcome;
import tlc2.tool.impl.SpecTransformer;
import util.FileUtil;
import util.SimpleFilenameToStream;
import util.ToolIO;
import util.UniqueString;

/**
 * Runs a full mutation testing campaign against a TLA+ specification.
 *
 * <p>For each site discovered by the registered {@link MutationOperator}s, the
 * engine:
 * <ol>
 *   <li>Parses the spec once (for enumeration).</li>
 *   <li>For each {@link Mutation}: starts a fresh {@link TLC} instance, applies
 *       the mutation as a {@link SpecTransformer}, and runs model checking.</li>
 *   <li>Records a {@link MutationResult}: {@code KILLED} if TLC found a
 *       violation, {@code SURVIVED} if the spec passed all checks unchanged,
 *       or {@code ERROR} if TLC failed to complete normally.</li>
 * </ol>
 *
 * <p>Survived mutations indicate that the specification's properties are too
 * weak to distinguish correct from mutated behaviour — a potential sign of an
 * under-specified system.
 *
 * <p>TLC output is suppressed during campaign runs to keep progress reporting
 * clean. Pass {@code verbose = true} to the constructor to see per-mutation
 * TLC output.
 */
public class MutationEngine {

    private final String specFile;
    private final String[] tlcArgs;
    private final List<MutationOperator> operators;
    private final boolean verbose;

    /**
     * @param specFile  path to the root {@code .tla} file (used for enumeration)
     * @param tlcArgs   standard TLC arguments (e.g. {@code ["-config", "Spec.cfg", "Spec"]})
     *                  passed verbatim to each per-mutation TLC run
     * @param operators the mutation operators to apply; each enumerates its own sites
     * @param verbose   if {@code true}, TLC output is printed during each mutation run
     */
    public MutationEngine(String specFile, String[] tlcArgs,
                          List<MutationOperator> operators, boolean verbose) {
        this.specFile  = specFile;
        this.tlcArgs   = tlcArgs;
        this.operators = operators;
        this.verbose   = verbose;
    }

    /** Convenience constructor with verbose output disabled. */
    public MutationEngine(String specFile, String[] tlcArgs, List<MutationOperator> operators) {
        this(specFile, tlcArgs, operators, false);
    }

    /**
     * Run the full campaign: enumerate all mutation sites, run TLC per site,
     * print a summary, and return all results.
     *
     * @return ordered list of results, one per mutation site
     * @throws Exception if the initial spec parse or enumeration fails
     */
    public List<MutationResult> run() throws Exception {
        // --- Enumerate mutation sites ---
        System.out.println("Parsing spec for enumeration: " + specFile);
        ModuleNode rootModule = parseSpec();

        List<Mutation> allMutations = new ArrayList<>();
        for (MutationOperator op : operators) {
            List<Mutation> sites = op.enumerate(rootModule);
            System.out.printf("  %s: %d site(s)%n", op.name(), sites.size());
            allMutations.addAll(sites);
        }

        if (allMutations.isEmpty()) {
            System.out.println("No mutation sites found. Aborting campaign.");
            return new ArrayList<>();
        }
        System.out.printf("Total: %d mutation site(s) across %d operator(s).%n%n",
                allMutations.size(), operators.size());

        // --- Run TLC per mutation ---
        List<MutationResult> results = new ArrayList<>();
        for (int i = 0; i < allMutations.size(); i++) {
            Mutation mutation = allMutations.get(i);
            System.out.printf("[%d/%d] %s%n", i + 1, allMutations.size(), mutation.describe());
            MutationResult result = runTLC(mutation);
            results.add(result);
            System.out.printf("       -> %s  (%s)%n", result.outcome, result.details);
        }

        // --- Summary ---
        long killed   = results.stream().filter(r -> r.outcome == Outcome.KILLED).count();
        long survived = results.stream().filter(r -> r.outcome == Outcome.SURVIVED).count();
        long error    = results.stream().filter(r -> r.outcome == Outcome.ERROR).count();
        int  total    = results.size();

        System.out.println();
        System.out.println("=== Mutation Testing Summary ===");
        System.out.printf("  Total:    %d%n", total);
        System.out.printf("  Killed:   %d%n", killed);
        System.out.printf("  Survived: %d%s%n", survived,
                survived > 0 ? "  <-- potential weak specification" : "");
        System.out.printf("  Error:    %d%n", error);
        if (total > 0) {
            System.out.printf(Locale.ROOT, "  Score:    %.1f%%%n", 100.0 * killed / total);
        }

        if (survived > 0) {
            System.out.println();
            System.out.println("Survived mutations (specification may be too weak to detect these):");
            for (MutationResult r : results) {
                if (r.outcome == Outcome.SURVIVED) {
                    System.out.println("  " + r.mutation.describe());
                }
            }
        }

        return results;
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    /**
     * Parse the spec with SANY and return the root module for enumeration.
     * Output is suppressed unless {@link #verbose} is set.
     */
    private ModuleNode parseSpec() throws Exception {
        Path specPath = Paths.get(specFile).toAbsolutePath();
        String fileName  = specPath.getFileName().toString();
        String moduleName = fileName.endsWith(".tla")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
        String specDir = specPath.getParent().toString();

        SimpleFilenameToStream resolver = new SimpleFilenameToStream(specDir);
        SpecObj specObj = new SpecObj(moduleName, resolver);

        PrintStream sanyOut = verbose ? System.err
                : new PrintStream(OutputStream.nullOutputStream());
        SANY.frontEndMain(specObj, moduleName, new SimpleSanyOutput(sanyOut, LogLevel.WARNING));

        if (!specObj.parseErrors.isSuccess() || !specObj.semanticErrors.isSuccess()) {
            throw new RuntimeException("Failed to parse spec for enumeration: " + specFile);
        }

        ExternalModuleTable moduleTbl = specObj.getExternalModuleTable();
        ModuleNode rootModule = moduleTbl.getModuleNode(UniqueString.uniqueStringOf(moduleName));
        if (rootModule == null) {
            throw new RuntimeException("Root module not found: " + moduleName);
        }
        return rootModule;
    }

    /**
     * Run a single TLC instance with this mutation applied as a
     * {@link SpecTransformer}. Returns a {@link MutationResult} based on the
     * TLC exit code:
     * <ul>
     *   <li>0 → {@code SURVIVED} (no violation found)</li>
     *   <li>non-zero → {@code KILLED} (TLC detected a violation or stopped early)</li>
     *   <li>exception → {@code ERROR}</li>
     * </ul>
     */
    private MutationResult runTLC(Mutation mutation) {
        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        if (!verbose) {
            PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
            System.setOut(sink);
            System.setErr(sink);
            ToolIO.out = sink;
            ToolIO.err = sink;
        }
        try {
            TLC tlc = new TLC();

            // Wrap the Mutation as a SpecTransformer for the TLC pipeline.
            tlc.setSpecTransformers(java.util.Collections.singletonList(
                    new SpecTransformer() {
                        @Override
                        public void transform(SpecObj specObj, ModuleNode rootModule) {
                            mutation.apply(rootModule);
                        }
                        @Override
                        public List<SpecTransformer.TextEdit> collectEdits(
                                ModuleNode rootModule, List<String> lines) {
                            return mutation.collectEdits(rootModule, lines);
                        }
                    }));

            if (!tlc.handleParameters(tlcArgs)) {
                return new MutationResult(mutation, Outcome.ERROR, "parameter error");
            }
            if (!tlc.checkEnvironment()) {
                return new MutationResult(mutation, Outcome.ERROR, "environment check failed");
            }

            String dir = FileUtil.parseDirname(tlc.getMainFile());
            tlc.setResolver(dir != null && !dir.isEmpty()
                    ? new SimpleFilenameToStream(dir)
                    : new SimpleFilenameToStream());

            int exitCode = tlc.process();
            return new MutationResult(mutation,
                    exitCode == 0 ? Outcome.SURVIVED : Outcome.KILLED,
                    "exit=" + exitCode);

        } catch (Exception e) {
            return new MutationResult(mutation, Outcome.ERROR,
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            if (!verbose) {
                System.setOut(origOut);
                System.setErr(origErr);
                ToolIO.out = origOut;
                ToolIO.err = origErr;
            }
        }
    }
}
