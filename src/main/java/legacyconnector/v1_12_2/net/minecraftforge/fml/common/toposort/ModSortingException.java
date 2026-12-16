package legacyconnector.v1_12_2.net.minecraftforge.fml.common.toposort;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.EnhancedRuntimeException;

/** Thrown by {@link TopologicalSort} on a cycle; it names the node where the cycle closed and the nodes visited until then. */
public class ModSortingException extends EnhancedRuntimeException {
    private static final long serialVersionUID = 1L;

    public class SortingExceptionData<T> {
        private final T firstBadNode;
        private final Set<T> visitedNodes;

        public SortingExceptionData(T firstBadNode, Set<T> visitedNodes) {
            this.firstBadNode = firstBadNode;
            this.visitedNodes = visitedNodes;
        }

        public T getFirstBadNode() {
            return firstBadNode;
        }

        public Set<T> getVisitedNodes() {
            return visitedNodes;
        }
    }

    private final SortingExceptionData<?> sortingExceptionData;

    public <T> ModSortingException(String string, T node, Set<T> visitedNodes) {
        super(string);
        this.sortingExceptionData = new SortingExceptionData<>(node, visitedNodes);
    }

    @SuppressWarnings("unchecked")
    public <T> SortingExceptionData<T> getExceptionData() {
        return (SortingExceptionData<T>) sortingExceptionData;
    }

    @Override
    protected void printStackTrace(WrappedPrintStream stream) {
        stream.println("A dependency cycle was detected in the input graph:");
        stream.println("First bad node: " + sortingExceptionData.getFirstBadNode());
        stream.println("Visited nodes: " + sortingExceptionData.getVisitedNodes());
    }
}
