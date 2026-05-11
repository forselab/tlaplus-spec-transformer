package tlc2.tool;

import java.util.ArrayList;
import java.util.List;

import tlc2.TLC;
import tlc2.tool.impl.OperatorSwapTransformer;
import tlc2.tool.impl.SpecTransformer;
import tlc2.tool.impl.TlaFileRewriter;
import util.SimpleFilenameToStream;
import util.UniqueString;

/**
 * A thin wrapper around {@link TLC} that supports spec transformations
 * before model checking.
 *
 * <p>Additional command-line arguments (before standard TLC args):
 * <ul>
 *   <li>{@code --swap-op \lor \land} - swap one built-in operator for another</li>
 *   <li>{@code --dump-transformed output.tla} - write the transformed spec to a file</li>
 * </ul>
 *
 * <p>Example usage:
 * <pre>
 * java tlc2.tool.TransformingTLC --swap-op \lor \land --dump-transformed mutated.tla MySpec
 * </pre>
 */
public class TransformingTLC {

    public static void main(String[] args) throws Exception {
        List<SpecTransformer> transformers = new ArrayList<>();
        String dumpFile = null;
        String dumpSourceOp = null;
        String dumpTargetOp = null;

        // Parse our custom arguments, collecting everything else for TLC.
        List<String> tlcArgs = new ArrayList<>();
        int i = 0;
        while (i < args.length) {
            if ("--swap-op".equals(args[i]) && i + 2 < args.length) {
                String sourceOp = args[i + 1];
                String targetOp = args[i + 2];
                transformers.add(new OperatorSwapTransformer(
                        UniqueString.uniqueStringOf(sourceOp),
                        UniqueString.uniqueStringOf(targetOp)));
                dumpSourceOp = sourceOp;
                dumpTargetOp = targetOp;
                i += 3;
            } else if ("--dump-transformed".equals(args[i]) && i + 1 < args.length) {
                dumpFile = args[i + 1];
                i += 2;
            } else {
                tlcArgs.add(args[i]);
                i++;
            }
        }

        // If a dump file was requested and we have swap operations, rewrite the file.
        if (dumpFile != null && dumpSourceOp != null) {
            // Find the spec file from the remaining TLC args (last non-flag argument).
            String specFile = findSpecFile(tlcArgs);
            if (specFile != null) {
                System.out.println("Writing transformed spec to: " + dumpFile);
                TlaFileRewriter.rewrite(specFile, dumpFile, dumpSourceOp, dumpTargetOp,
                        new SimpleFilenameToStream());
            }
        }

        if (transformers.isEmpty()) {
            // No transformations: just run TLC normally.
            TLC.main(tlcArgs.toArray(new String[0]));
        } else {
            // Create TLC, set transformers, and run.
            TLC tlc = new TLC();
            tlc.setSpecTransformers(transformers);

            // handleParameters is public.
            if (!tlc.handleParameters(tlcArgs.toArray(new String[0]))) {
                System.exit(1);
            }

            // checkEnvironment is private; use reflection.
            java.lang.reflect.Method checkEnv = TLC.class.getDeclaredMethod("checkEnvironment");
            checkEnv.setAccessible(true);
            if (!(boolean) checkEnv.invoke(tlc)) {
                System.exit(1);
            }

            // Setup resolver.
            String dir = util.FileUtil.parseDirname(tlc.getMainFile());
            if (dir != null && !dir.isEmpty()) {
                tlc.setResolver(new SimpleFilenameToStream(dir));
            } else {
                tlc.setResolver(new SimpleFilenameToStream());
            }

            int result = tlc.process();
            System.exit(result);
        }
    }

    /**
     * Heuristic to find the spec file from TLC arguments.
     * The spec file is typically the last argument that doesn't start with '-'.
     */
    private static String findSpecFile(List<String> args) {
        // Walk backwards to find the first non-flag argument.
        for (int i = args.size() - 1; i >= 0; i--) {
            String arg = args.get(i);
            if (!arg.startsWith("-")) {
                return arg;
            }
        }
        return null;
    }
}
