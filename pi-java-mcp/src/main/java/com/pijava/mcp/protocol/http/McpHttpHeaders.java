package com.pijava.mcp.protocol.http;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * HTTP headers mirroring stateless MCP requests (pi {@code protocol/http-headers.ts}).
 */
public final class McpHttpHeaders {

    private static final String ANNOTATION = "x-mcp-header";
    private static final int MAX_SCHEMA_DEPTH = 64;
    private static final Pattern BASE64_SENTINEL =
            Pattern.compile("^=\\?base64\\?.*\\?=$", Pattern.DOTALL);
    private static final Pattern HEADER_TOKEN =
            Pattern.compile("[!#$%&'*+\\-.^_`|~0-9A-Za-z]+");
    private static final Set<String> PRIMITIVE_TYPES = Set.of("string", "integer", "boolean");
    private static final Set<String> DATA_KEYWORDS =
            Set.of("const", "default", "enum", "examples");

    private McpHttpHeaders() {
    }

    /** One tool argument mirrored into a header: the properties path and header name. */
    public record ToolHeaderBinding(List<String> path, String header) {
    }

    /** A tool's bindings, or the reason its annotations are invalid. */
    public record ToolHeaderBindings(
            boolean valid, @Nullable String reason, List<ToolHeaderBinding> bindings) {

        private static ToolHeaderBindings valid(List<ToolHeaderBinding> bindings) {
            return new ToolHeaderBindings(true, null, List.copyOf(bindings));
        }

        private static ToolHeaderBindings invalid(String reason) {
            return new ToolHeaderBindings(false, reason, List.of());
        }
    }

    /** Encode a header value; plain visible ASCII stays as-is. */
    public static String encodeHeaderValue(String value) {
        var plain = value.equals(value.trim()) && !BASE64_SENTINEL.matcher(value).matches();
        for (var i = 0; plain && i < value.length(); i++) {
            var code = value.charAt(i);
            plain = code >= 0x20 && code <= 0x7e;
        }
        return plain ? value
                : "=?base64?" + Base64.getEncoder().encodeToString(
                        value.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    /** {@code Mcp-Method} plus {@code Mcp-Name} for named methods. */
    public static Map<String, String> standardRequestHeaders(String method, @Nullable Object params) {
        var headers = new LinkedHashMap<String, String>();
        headers.put("Mcp-Method", method);
        Object name = switch (method) {
            case "resources/read" -> params instanceof Map<?, ?> map ? map.get("uri") : null;
            case "tools/call", "prompts/get" ->
                    params instanceof Map<?, ?> map ? map.get("name") : null;
            default -> null;
        };
        if (name instanceof String text && !text.isEmpty()) {
            headers.put("Mcp-Name", encodeHeaderValue(text));
        }
        return headers;
    }

    /** Validate a tool's {@code x-mcp-header} annotations and collect their bindings. */
    public static ToolHeaderBindings toolHeaderBindings(Map<String, ?> inputSchema) {
        var bindings = new ArrayList<ToolHeaderBinding>();
        var seen = new HashSet<String>();
        var problem = new AtomicReference<String>();
        if (inputSchema.get("properties") instanceof Map<?, ?> properties) {
            visitProperties(properties, List.of(), 1, bindings, seen, problem);
        }
        for (var entry : inputSchema.entrySet()) {
            var key = entry.getKey();
            if (key.equals(ANNOTATION)) {
                if (problem.get() == null) {
                    problem.set(ANNOTATION + " on the schema root");
                }
            } else if (!key.equals("properties") && !DATA_KEYWORDS.contains(key)) {
                visit(entry.getValue(), null, 1, bindings, seen, problem);
            }
        }
        return problem.get() == null
                ? ToolHeaderBindings.valid(bindings) : ToolHeaderBindings.invalid(problem.get());
    }

    /** {@code Mcp-Param-*} headers for the primitive arguments a tool marks. */
    public static Map<String, String> toolParamHeaders(
            List<ToolHeaderBinding> bindings, @Nullable Map<String, ?> args) {
        var headers = new LinkedHashMap<String, String>();
        for (var binding : bindings) {
            Object value = args;
            for (var key : binding.path()) {
                value = value instanceof Map<?, ?> map ? map.get(key) : null;
            }
            var encoded = paramHeaderValue(value);
            if (encoded != null) {
                headers.put("Mcp-Param-" + binding.header(), encoded);
            }
        }
        return headers;
    }

    private static void visitProperties(
            Map<?, ?> properties, List<String> parent, int depth,
            List<ToolHeaderBinding> bindings, Set<String> seen, AtomicReference<String> problem) {
        for (var entry : properties.entrySet()) {
            if (entry.getKey() instanceof String name) {
                var path = new ArrayList<String>(parent);
                path.add(name);
                visit(entry.getValue(), List.copyOf(path), depth, bindings, seen, problem);
            }
        }
    }

    private static void visit(
            @Nullable Object schema, @Nullable List<String> path, int depth,
            List<ToolHeaderBinding> bindings, Set<String> seen, AtomicReference<String> problem) {
        if (problem.get() != null || depth > MAX_SCHEMA_DEPTH) {
            return;
        }
        if (schema instanceof List<?> items) {
            for (var item : items) {
                visit(item, null, depth + 1, bindings, seen, problem);
            }
            return;
        }
        if (!(schema instanceof Map<?, ?> map)) {
            return;
        }
        if (map.containsKey(ANNOTATION)) {
            if (path == null) {
                problem.set(ANNOTATION + " outside of nested properties");
                return;
            }
            String header;
            try {
                header = readAnnotation(map, seen);
            } catch (InvalidHeaderAnnotation invalid) {
                problem.set(invalid.getMessage());
                return;
            }
            seen.add(header.toLowerCase(Locale.ROOT));
            bindings.add(new ToolHeaderBinding(path, header));
        }
        for (var entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                continue;
            }
            if (key.equals("properties") && path != null
                    && entry.getValue() instanceof Map<?, ?> nested) {
                visitProperties(nested, path, depth + 1, bindings, seen, problem);
            } else if (!key.equals(ANNOTATION) && !DATA_KEYWORDS.contains(key)) {
                visit(entry.getValue(), null, depth + 1, bindings, seen, problem);
            }
        }
    }

    /** Valid header name, or {@code null} after recording the validation problem. */
    private static @Nullable String readAnnotation(Map<?, ?> schema, Set<String> seen) {
        if (!(schema.get(ANNOTATION) instanceof String header) || header.isEmpty()) {
            return problem(ANNOTATION + " must be a non-empty string");
        }
        if (!HEADER_TOKEN.matcher(header).matches()) {
            return problem(ANNOTATION + " \"" + header + "\" is not a valid header name");
        }
        if (seen.contains(header.toLowerCase(Locale.ROOT))) {
            return problem(ANNOTATION + " \"" + header + "\" is not unique");
        }
        var types = new ArrayList<String>();
        if (schema.get("type") instanceof List<?> many) {
            for (var type : many) {
                if (!"null".equals(type)) {
                    types.add(type instanceof String text ? text : "");
                }
            }
        } else if (schema.get("type") instanceof String text) {
            types.add(text);
        }
        if (types.size() != 1 || !PRIMITIVE_TYPES.contains(types.get(0))) {
            return problem(ANNOTATION + " \"" + header
                    + "\" must be on a string, integer, or boolean property");
        }
        return header;
    }

    private static @Nullable String problem(String reason) {
        throw new InvalidHeaderAnnotation(reason);
    }

    /**
     * Thrown inside the schema walk to stop at the first invalid annotation;
     * {@link #toolHeaderBindings} translates it into an invalid result.
     */
    private static final class InvalidHeaderAnnotation extends RuntimeException {

        private InvalidHeaderAnnotation(String message) {
            super(message);
        }
    }

    private static @Nullable String paramHeaderValue(@Nullable Object value) {
        if (value instanceof String text) {
            return encodeHeaderValue(text);
        }
        if (value instanceof Boolean flag) {
            return flag.toString();
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof BigInteger) {
            return value.toString();
        }
        return null;
    }
}
