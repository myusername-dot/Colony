package io.github.colony.organism.tree;

/** Нарушение инварианта дерева. extends ISE — обратная совместимость. */
public class TreeInvariantException extends IllegalStateException {
    public TreeInvariantException(String message) { super(message); }
}
