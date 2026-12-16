package legacyconnector.v1_12_2.net.minecraftforge.fml.common.toposort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class TopologicalSortTest {
    @Test
    void nodesComeAfterTheNodesWithEdgesToThem() {
        var g = new TopologicalSort.DirectedGraph<String>();
        assertTrue(g.addNode("c"));
        assertTrue(g.addNode("a"));
        assertTrue(g.addNode("b"));
        assertFalse(g.addNode("a"));
        g.addEdge("a", "b");
        g.addEdge("b", "c");
        assertTrue(g.edgeExists("a", "b"));
        assertEquals(List.of("a", "b", "c"), TopologicalSort.topologicalSort(g));
    }

    @Test
    void unconnectedNodesKeepInsertionOrder() {
        var g = new TopologicalSort.DirectedGraph<Integer>();
        for (int i = 0; i < 5; i++) g.addNode(i);
        assertEquals(List.of(0, 1, 2, 3, 4), TopologicalSort.topologicalSort(g));
    }

    @Test
    void cycleThrowsWithTheNodeWhereItClosed() {
        var g = new TopologicalSort.DirectedGraph<String>();
        g.addNode("x");
        g.addNode("y");
        g.addEdge("x", "y");
        g.addEdge("y", "x");
        var e = assertThrows(ModSortingException.class, () -> TopologicalSort.topologicalSort(g));
        assertSame("x", e.getExceptionData().getFirstBadNode());
    }

    @Test
    void edgesNeedBothNodes() {
        var g = new TopologicalSort.DirectedGraph<String>();
        g.addNode("x");
        assertThrows(NoSuchElementException.class, () -> g.addEdge("x", "missing"));
    }
}
