package tlc2.tool.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;

import tla2sany.drivers.SANY;
import tla2sany.explorer.ExploreNode;
import tla2sany.explorer.ExplorerVisitor;
import tla2sany.modanalyzer.SpecObj;
import tla2sany.output.LogLevel;
import tla2sany.output.SimpleSanyOutput;
import tla2sany.semantic.ExternalModuleTable;
import tla2sany.semantic.ModuleNode;
import tla2sany.semantic.OpApplNode;
import tla2sany.st.Location;
import util.FilenameToStream;
import util.SimpleFilenameToStream;
import util.UniqueString;

/**
 * Rewrites a TLA+ source file by finding operator usages in the parsed AST
 * and performing text-level replacements at the corresponding source locations.
 *
 * This produces a new .tla file with the operators textually replaced,
 * useful for inspection and debugging of spec transformations.
 */
public class TlaFileRewriter {

    /**
     * Represents a single text replacement in the source file.
     */
    private static class Replacement implements Comparable<Replacement> {
        final int line;     // 1-based line number
        final int column;   // 0-based column offset within the line
        final String oldText;
        final String newText;

        Replacement(int line, int column, String oldText, String newText) {
            this.line = line;
            this.column = column;
            this.oldText = oldText;
            this.newText = newText;
        }

        @Override
        public int compareTo(Replacement other) {
            if (this.line != other.line) return Integer.compare(other.line, this.line);
            // Process right-to-left within same line so column offsets stay valid
            return Integer.compare(other.column, this.column);
        }
    }

    /**
     * Mapping from canonical operator name to its possible textual representations.
     * For example, \lor can be written as \/ or \lor in TLA+ source.
     */
    private static final Map<String, String[]> OPERATOR_TEXT_FORMS = new java.util.HashMap<>();
    static {
        OPERATOR_TEXT_FORMS.put("\\lor", new String[] { "\\/", "\\lor" });
        OPERATOR_TEXT_FORMS.put("\\land", new String[] { "/\\", "\\land" });
    }

    /**
     * Rewrites a TLA+ file, replacing occurrences of {@code sourceOp} with {@code targetOp}.
     *
     * @param tlaFilePath   path to the original .tla file
     * @param outputPath    path for the rewritten output file
     * @param sourceOpName  canonical name of the operator to replace (e.g., "\\lor")
     * @param targetOpName  canonical name of the replacement operator (e.g., "\\land")
     * @param resolver      filename resolver (may be null for default)
     */
    public static void rewrite(String tlaFilePath, String outputPath,
                               String sourceOpName, String targetOpName,
                               FilenameToStream resolver) throws Exception {
        Path specPath = Paths.get(tlaFilePath).toAbsolutePath();
        String fileName = specPath.getFileName().toString();
        String moduleName = fileName.endsWith(".tla") ? fileName.substring(0, fileName.length() - 4) : fileName;
        String specDir = specPath.getParent().toString();

        resolver = new SimpleFilenameToStream(specDir);

        // Parse the spec with SANY to get the semantic tree.
        SpecObj specObj = new SpecObj(moduleName, resolver);
        SANY.frontEndMain(specObj, moduleName, new SimpleSanyOutput(System.err, LogLevel.WARNING));

        if (!specObj.parseErrors.isSuccess() || !specObj.semanticErrors.isSuccess()) {
            throw new RuntimeException("Failed to parse spec: " + tlaFilePath);
        }

        ExternalModuleTable moduleTbl = specObj.getExternalModuleTable();
        UniqueString rootName = UniqueString.uniqueStringOf(moduleName);
        ModuleNode rootModule = moduleTbl.getModuleNode(rootName);
        if (rootModule == null) {
            throw new RuntimeException("Root module not found for: " + tlaFilePath);
        }

        // TLA+ represents bulleted \/ lists as $DisjList and /\ lists as $ConjList.
        // Match both the infix and bulleted forms when the user specifies \lor or \land.
        final List<UniqueString> sourceNames = new ArrayList<>();
        sourceNames.add(UniqueString.uniqueStringOf(sourceOpName));
        if ("\\lor".equals(sourceOpName))  sourceNames.add(UniqueString.uniqueStringOf("$DisjList"));
        if ("\\land".equals(sourceOpName)) sourceNames.add(UniqueString.uniqueStringOf("$ConjList"));

        // Walk the tree to collect all OpApplNode instances that use the source operator.
        final List<OpApplNode> matches = new ArrayList<>();
        rootModule.walkGraph(new Hashtable<>(), new ExplorerVisitor<Void>() {
            @Override
            public void preVisit(ExploreNode node) {
                if (node instanceof OpApplNode) {
                    OpApplNode opAppl = (OpApplNode) node;
                    if (sourceNames.contains(opAppl.getOperator().getName())) {
                        matches.add(opAppl);
                    }
                }
            }
        });

        // Read the original file.
        Path srcPath = Paths.get(tlaFilePath);
        List<String> lines = Files.readAllLines(srcPath);

        // Determine text forms for source and target operators.
        String[] sourceForms = OPERATOR_TEXT_FORMS.getOrDefault(sourceOpName, new String[] { sourceOpName });
        String[] targetForms = OPERATOR_TEXT_FORMS.getOrDefault(targetOpName, new String[] { targetOpName });
        // Use the first target form as the replacement text.
        // Map each source form to the corresponding target form (by index) or the first target form.
        Map<String, String> formMapping = new java.util.HashMap<>();
        for (int i = 0; i < sourceForms.length; i++) {
            String targetForm = (i < targetForms.length) ? targetForms[i] : targetForms[0];
            formMapping.put(sourceForms[i], targetForm);
        }

        // Build list of replacements.
        List<Replacement> replacements = new ArrayList<>();
        for (OpApplNode match : matches) {
            if (match.getTreeNode() == null) continue;
            Location loc = match.getTreeNode().getLocation();
            if (loc == null) continue;

            int beginLine = loc.beginLine();
            int endLine = loc.endLine();

            // Search within the expression's line range for the operator text.
            for (int lineIdx = beginLine; lineIdx <= endLine && lineIdx <= lines.size(); lineIdx++) {
                String line = lines.get(lineIdx - 1); // 1-based to 0-based
                for (String sourceForm : sourceForms) {
                    int col = line.indexOf(sourceForm);
                    while (col >= 0) {
                        replacements.add(new Replacement(lineIdx, col, sourceForm, formMapping.get(sourceForm)));
                        col = line.indexOf(sourceForm, col + 1);
                    }
                }
            }
        }

        // Sort replacements in reverse order (bottom-right to top-left) so applying
        // them doesn't shift positions of earlier replacements.
        java.util.Collections.sort(replacements);

        // Apply replacements.
        for (Replacement r : replacements) {
            String line = lines.get(r.line - 1);
            String newLine = line.substring(0, r.column) + r.newText + line.substring(r.column + r.oldText.length());
            lines.set(r.line - 1, newLine);
        }

        // Write the output file.
        Files.write(Paths.get(outputPath), lines);
    }
}
