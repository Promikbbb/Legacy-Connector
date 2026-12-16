package legacyconnector.v1_12_2.net.minecraftforge.fml.common.toposort;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Forge 1.12's small dependency sorter, which mods use for their own orderings (Immersive Intelligence orders its particle files with it): a graph
 * of nodes kept in insertion order, and a depth-first sort that puts every node after the nodes it has edges from, failing on a cycle.
 */
public class TopologicalSort {
    public static class DirectedGraph<T> implements Iterable<T> {
        private final Map<T, SortedSet<T>> graph = new HashMap<>();
        private final List<T> orderedNodes = new ArrayList<>();

        public boolean addNode(T node) {
            if (graph.containsKey(node)) return false;
            orderedNodes.add(node);
            // a node's edges are listed in the order the nodes were added, so the sort is stable
            graph.put(node, new TreeSet<>((a, b) -> Integer.compare(orderedNodes.indexOf(a), orderedNodes.indexOf(b))));
            return true;
        }

        public void addEdge(T from, T to) {
            requireBoth(from, to);
            graph.get(from).add(to);
        }

        public void removeEdge(T from, T to) {
            requireBoth(from, to);
            graph.get(from).remove(to);
        }

        public boolean edgeExists(T from, T to) {
            requireBoth(from, to);
            return graph.get(from).contains(to);
        }

        public Set<T> edgesFrom(T from) {
            if (!graph.containsKey(from)) throw new NoSuchElementException("Missing node from graph");
            return Collections.unmodifiableSortedSet(graph.get(from));
        }

        private void requireBoth(T from, T to) {
            if (!graph.containsKey(from) || !graph.containsKey(to)) throw new NoSuchElementException("Missing nodes from graph");
        }

        @Override
        public Iterator<T> iterator() {
            return orderedNodes.iterator();
        }

        public int size() {
            return graph.size();
        }

        public boolean isEmpty() {
            return graph.isEmpty();
        }

        @Override
        public String toString() {
            return graph.toString();
        }
    }

    /** The nodes ordered so that each comes after every node with an edge to it; a cycle throws {@link ModSortingException}. */
    public static <T> List<T> topologicalSort(DirectedGraph<T> graph) {
        DirectedGraph<T> reversed = reverse(graph);
        List<T> sorted = new ArrayList<>();
        Set<T> visited = new HashSet<>();
        Set<T> expanded = new HashSet<>();
        for (T node : reversed) explore(node, reversed, sorted, visited, expanded);
        return sorted;
    }

    public static <T> DirectedGraph<T> reverse(DirectedGraph<T> graph) {
        DirectedGraph<T> result = new DirectedGraph<>();
        for (T node : graph) result.addNode(node);
        for (T from : graph) for (T to : graph.edgesFrom(from)) result.addEdge(to, from);
        return result;
    }

    public static <T> void explore(T node, DirectedGraph<T> graph, List<T> sorted, Set<T> visited, Set<T> expanded) {
        if (visited.contains(node)) {
            if (expanded.contains(node)) return;
            throw new ModSortingException("There was a cycle detected in the input graph, sorting is not possible", node, visited);
        }
        visited.add(node);
        for (T inbound : graph.edgesFrom(node)) explore(inbound, graph, sorted, visited, expanded);
        sorted.add(node);
        expanded.add(node);
    }
}
