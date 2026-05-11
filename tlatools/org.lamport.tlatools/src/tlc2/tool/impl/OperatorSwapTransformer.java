package tlc2.tool.impl;

import java.util.Hashtable;

import tla2sany.explorer.ExploreNode;
import tla2sany.explorer.ExplorerVisitor;
import tla2sany.modanalyzer.SpecObj;
import tla2sany.semantic.Context;
import tla2sany.semantic.ModuleNode;
import tla2sany.semantic.OpApplNode;
import tla2sany.semantic.OpDefNode;
import tla2sany.semantic.SymbolNode;
import util.UniqueString;

/**
 * A {@link SpecTransformer} that swaps one built-in operator for another
 * throughout the parsed specification's AST.
 *
 * For example, swapping {@code \lor} for {@code \land} will replace every
 * disjunction with a conjunction in the semantic tree before model checking.
 */
public class OperatorSwapTransformer implements SpecTransformer {

    private final UniqueString sourceOpName;
    private final UniqueString targetOpName;

    /**
     * @param sourceOpName the name of the operator to replace (e.g., {@code ToolGlobals.OP_lor})
     * @param targetOpName the name of the operator to substitute (e.g., {@code ToolGlobals.OP_land})
     */
    public OperatorSwapTransformer(UniqueString sourceOpName, UniqueString targetOpName) {
        this.sourceOpName = sourceOpName;
        this.targetOpName = targetOpName;
    }

    @Override
    public void transform(SpecObj specObj, ModuleNode rootModule) {
        // Look up the target operator's OpDefNode from the global context of built-in operators.
        SymbolNode targetSymbol = Context.getGlobalContext().getSymbol(targetOpName);
        if (targetSymbol == null) {
            throw new IllegalArgumentException(
                    "Target operator '" + targetOpName + "' not found in global context");
        }
        if (!(targetSymbol instanceof OpDefNode)) {
            throw new IllegalArgumentException(
                    "Target operator '" + targetOpName + "' is not an OpDefNode");
        }
        final OpDefNode targetOpDef = (OpDefNode) targetSymbol;

        // Walk the entire semantic tree from the root module, swapping operators.
        rootModule.walkGraph(new Hashtable<>(), new ExplorerVisitor<Void>() {
            @Override
            public void preVisit(ExploreNode node) {
                if (node instanceof OpApplNode) {
                    OpApplNode opAppl = (OpApplNode) node;
                    if (opAppl.getOperator().getName().equals(sourceOpName)) {
                        opAppl.resetOperator(targetOpDef);
                    }
                }
            }
        });
    }
}
