package tlc2.tool.impl;

import java.util.List;

import tla2sany.semantic.ModuleNode;

/**
 * A parameterized mutation type that can enumerate all applicable mutation
 * sites in a parsed TLA+ specification.
 *
 * <p>Implementations represent a specific class of mutation (e.g., swapping
 * {@code \lor} for {@code \land}). For each matching site in the AST they
 * return one {@link Mutation} instance, allowing a {@link tlc2.tool.MutationEngine}
 * to run TLC independently per site.
 */
public interface MutationOperator {

    /**
     * Enumerate all sites in {@code rootModule} where this operator applies.
     *
     * <p>The returned list must be deterministic: repeated calls on specs parsed
     * from the same source file must return sites in the same order. This
     * stability is required because each {@link Mutation} is applied against a
     * freshly re-parsed module using its position in the enumeration order.
     *
     * @param rootModule the parsed root module to inspect
     * @return ordered list of single-site mutations; empty if none found
     */
    List<Mutation> enumerate(ModuleNode rootModule);

    /**
     * Returns the human-readable name of this mutation operator, used in
     * progress output and summaries.
     *
     * <p>Example: {@code "LorLandSwap(\\lor→\\land)"}
     */
    String name();
}
