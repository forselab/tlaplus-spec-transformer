package tlc2.tool.impl;

import tla2sany.modanalyzer.SpecObj;
import tla2sany.semantic.ModuleNode;

/**
 * Interface for transforming a parsed TLA+ specification before model checking.
 * Implementations can modify the semantic tree in-place after SANY parsing
 * but before TLC processes the specification.
 */
public interface SpecTransformer {
    /**
     * Transform the parsed specification.
     * @param specObj the fully parsed specification object
     * @param rootModule the root module of the specification
     */
    void transform(SpecObj specObj, ModuleNode rootModule);
}
