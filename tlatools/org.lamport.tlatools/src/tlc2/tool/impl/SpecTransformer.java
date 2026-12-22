package tlc2.tool.impl;

import java.util.Collections;
import java.util.List;

import tla2sany.modanalyzer.SpecObj;
import tla2sany.semantic.ModuleNode;

/**
 * Interface for transforming a parsed TLA+ specification before model checking.
 * Implementations can modify the semantic tree in-place after SANY parsing
 * but before TLC processes the specification.
 *
 * <p>Optionally, implementations may also implement {@link #collectEdits} to
 * describe how the transformation should appear in a dumped output file.
 * This keeps AST mutation and text-level file rewriting co-located in the
 * same class, so adding a new mutation type requires no changes to
 * {@link TlaFileRewriter} or {@link tlc2.tool.TransformingTLC}.
 */
public interface SpecTransformer {

    /**
     * A text-level edit to apply to one line of a source file.
     * Edits sort in reverse document order (bottom-right first) so they can
     * be applied sequentially without invalidating earlier column offsets.
     */
    class TextEdit implements Comparable<TextEdit> {
        public final int line;    // 1-based line number
        public final int column;  // 0-based column offset within the line
        public final String oldText;
        public final String newText;

        public TextEdit(int line, int column, String oldText, String newText) {
            this.line = line;
            this.column = column;
            this.oldText = oldText;
            this.newText = newText;
        }

        /** Reverse document order: later positions sort first. */
        @Override
        public int compareTo(TextEdit other) {
            if (this.line != other.line) return Integer.compare(other.line, this.line);
            return Integer.compare(other.column, this.column);
        }
    }

    /**
     * Transform the parsed specification AST in-place before model checking.
     *
     * @param specObj    the fully parsed specification object
     * @param rootModule the root module of the specification
     */
    void transform(SpecObj specObj, ModuleNode rootModule);

    /**
     * Collect text-level edits needed to write a transformed copy of the source
     * file (used by {@code --dump-transformed}).
     *
     * <p>The default implementation returns no edits, which is correct for
     * transformations that have no meaningful text-level representation.
     *
     * @param rootModule the parsed root module (same instance as in {@link #transform})
     * @param lines      mutable copy of source lines (index 0 = line 1)
     * @return list of edits; never null
     */
    default List<TextEdit> collectEdits(ModuleNode rootModule, List<String> lines) {
        return Collections.emptyList();
    }
}
