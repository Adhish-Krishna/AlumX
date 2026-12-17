package psgtech.cse.linkedindataextractor.processor.voyager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rebuilds an object tree from Voyager's deduplicated normalized+json graph
 * while guarding against cycles and combinatorial blowup.
 */
public final class VoyagerNormalizer {

    static final int MAX_DEPTH = 24;
    static final int MAX_NODES = 200_000;

    private VoyagerNormalizer() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Map<String, Object>> buildIndex(Map<String, Object> payload) {
        Map<String, Map<String, Object>> index = new HashMap<>();
        Object includedObj = payload.get("included");
        if (!(includedObj instanceof List<?> included)) {
            return index;
        }
        for (Object item : included) {
            if (item instanceof Map<?, ?> raw) {
                Object urnObj = raw.get("entityUrn");
                if (urnObj instanceof String urn && !urn.isBlank()) {
                    index.put(urn, (Map<String, Object>) raw);
                }
            }
        }
        return index;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> resolve(Map<String, Object> payload) {
        if (payload == null) {
            return Map.of();
        }
        Object dataObj = payload.get("data");
        if (!(dataObj instanceof Map<?, ?>)) {
            return Map.of();
        }
        Resolver resolver = new Resolver(buildIndex(payload));
        Object resolved = resolver.walk(dataObj, 0, Set.of());
        return resolved instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> entitiesOfType(Map<String, Object> payload, String typeSuffix) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (payload == null) {
            return out;
        }
        Object includedObj = payload.get("included");
        if (!(includedObj instanceof List<?> included)) {
            return out;
        }
        Resolver resolver = new Resolver(buildIndex(payload));
        for (Object item : included) {
            if (!(item instanceof Map<?, ?> raw)) {
                continue;
            }
            Object typeObj = raw.get("$type");
            if (typeObj instanceof String type && type.endsWith(typeSuffix)) {
                Object urnObj = raw.get("entityUrn");
                Set<String> seed = (urnObj instanceof String urn && !urn.isBlank()) ? Set.of(urn) : Set.of();
                Object resolved = resolver.walk(raw, 0, seed);
                if (resolved instanceof Map<?, ?> map) {
                    out.add((Map<String, Object>) map);
                }
            }
        }
        return out;
    }

    private static final class Resolver {
        private final Map<String, Map<String, Object>> index;
        private int budget = MAX_NODES;

        private Resolver(Map<String, Map<String, Object>> index) {
            this.index = index;
        }

        private Object walk(Object node, int depth, Set<String> path) {
            if (depth > MAX_DEPTH || budget <= 0) {
                return node;
            }
            if (node instanceof Map<?, ?> map) {
                budget--;
                return walkMap(map, depth, path);
            }
            if (node instanceof List<?> list) {
                List<Object> out = new ArrayList<>(list.size());
                for (Object item : list) {
                    out.add(walk(item, depth + 1, path));
                }
                return out;
            }
            return node;
        }

        private Map<String, Object> walkMap(Map<?, ?> node, int depth, Set<String> path) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : node.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    continue;
                }
                Object value = entry.getValue();
                if (key.startsWith("*")) {
                    out.put(key.substring(1), expand(value, depth + 1, path));
                } else {
                    out.put(key, walk(value, depth + 1, path));
                }
            }
            return out;
        }

        private Object expand(Object value, int depth, Set<String> path) {
            if (value instanceof String urn) {
                return expandUrn(urn, depth, path);
            }
            if (value instanceof List<?> list) {
                List<Object> out = new ArrayList<>(list.size());
                for (Object item : list) {
                    out.add(expand(item, depth + 1, path));
                }
                return out;
            }
            return walk(value, depth, path);
        }

        private Object expandUrn(String urn, int depth, Set<String> path) {
            if (path.contains(urn)) {
                return Map.of("entityUrn", urn, "$ref_cycle", true);
            }
            Map<String, Object> entity = index.get(urn);
            if (entity == null) {
                return Map.of("entityUrn", urn, "$unresolved", true);
            }
            Set<String> nextPath = new HashSet<>(path);
            nextPath.add(urn);
            return walk(entity, depth, nextPath);
        }
    }
}
