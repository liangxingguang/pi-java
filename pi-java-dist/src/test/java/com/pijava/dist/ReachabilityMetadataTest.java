package com.pijava.dist;

import java.io.InputStream;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.pijava.ai.Usage;
import com.pijava.coding.agent.core.Settings;
import com.pijava.web.ContextReport;
import com.pijava.web.SessionInsightsReport;
import com.pijava.web.WebProtocol;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B310：守住 native-image 可达性配置不是空壳。
 *
 * <p>只断言「必须登记的动态入口」，不锁 agent 输出顺序或条目全集——
 * Tracing Agent 在不同平台上的输出允许有差异（docs/32 §7）。</p>
 */
class ReachabilityMetadataTest {

    private static final String RESOURCE =
        "/META-INF/native-image/com.pi-java/pi-java-dist/reachability-metadata.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void metadataCoversDynamicEntryPoints() throws Exception {
        JsonNode root;
        try (var in = resource()) {
            root = JSON.readTree(in);
        }
        assertThat(root).as("reachability-metadata.json must be on the classpath").isNotNull();

        var reflection = section(root, "reflection");
        var resources = section(root, "resources");

        assertThat(types(reflection))
            .contains("com.pijava.agent.entry.Entry")
            .contains("com.pijava.agent.record.LaneRecord")
            .contains("com.pijava.session.sqlite.SqliteSessionCreateOptions");
        // native 下 Logback 被降级为 provided，真正生效的 provider 是 slf4j-simple。
        // ServiceLoader 需要无参构造器可达，否则 SLF4J 退化成 NOP。
        assertThat(hasNoArgConstructor(reflection, "org.slf4j.simple.SimpleServiceProvider"))
            .as("slf4j-simple provider must be constructible by ServiceLoader")
            .isTrue();
        // Jackson 读全局 settings 时走 record/POJO 构造器和访问器；native 不能只登记类型。
        // 从 Settings.class 反推期望，新增嵌套块或组件时本测试先红，不必等 native build。
        var nestedSettings = settingsNestedTypes(Settings.class);
        assertThat(nestedSettings).as("Settings nested types").isNotEmpty();
        for (var type : nestedSettings) {
            assertThat(constructorParameterTypes(reflection, type.getName()))
                .as("missing constructor registration for %s", type.getName())
                .containsExactlyElementsOf(expectedParameterTypes(type));
            if (type.isRecord()) {
                assertThat(methodNames(reflection, type.getName()))
                    .as("missing record accessors for %s", type.getName())
                    .containsExactlyInAnyOrderElementsOf(expectedRecordAccessors(type));
            } else {
                assertThat(fieldNames(reflection, type.getName()))
                    .as("missing fields for %s", type.getName())
                    .containsExactlyInAnyOrderElementsOf(expectedFields(type));
            }
        }
        // Web 协议与会话载荷同样走 Jackson record；native 下必须登记构造器与全部访问器，
        // 否则 Ready/Usage 等类型会抛 "Record components not available"。
        var jacksonRecords = records(
            Usage.class, WebProtocol.class, ContextReport.class, SessionInsightsReport.class);
        assertThat(jacksonRecords).as("Web DTO records").isNotEmpty();
        for (var type : jacksonRecords) {
            assertThat(constructorParameterTypes(reflection, type.getName()))
                .as("missing constructor registration for %s", type.getName())
                .containsExactlyElementsOf(expectedParameterTypes(type));
            var accessors = new ArrayList<>(expectedRecordAccessors(type));
            try {
                type.getDeclaredMethod("type");
                accessors.add("type");
            } catch (NoSuchMethodException ignored) {
                // DTO records do not implement the sealed protocol interfaces.
            }
            assertThat(methodNames(reflection, type.getName()))
                .as("missing record accessors for %s", type.getName())
                .containsAll(accessors);
        }
        // Jackson 解析 List/Map 等泛型时会反射创建元素数组；native 下数组类型也要登记，
        // 否则消息体序列化会抛 MissingReflectionRegistrationError。
        assertThat(types(reflection))
            .as("Web DTO array types required by Jackson")
            .containsAll(expectedArrayTypes(jacksonRecords));
        // GraalVM 25 agent 把 JNI 可达性写进 reflection 条目的 jniAccessible，
        // 不再单独产出顶层 jni 段；sqlite-jdbc 的本地库必须被登记。
        assertThat(jniAccessibleTypes(reflection))
            .anyMatch(type -> type.startsWith("org.sqlite"));
        assertThat(globs(resources))
            .contains("sql/*.sql")
            .contains("dev/tamboui/tui/bindings/*.properties")
            .contains("web/index.html")
            .contains("web/assets/*")
            .anyMatch(glob -> glob.contains("META-INF/services/"))
            .anyMatch(glob -> glob.contains("sqlitejdbc"));
    }

    private static List<Class<?>> settingsNestedTypes(Class<?> outer) {
        var result = new ArrayList<Class<?>>();
        for (var nested : outer.getDeclaredClasses()) {
            result.add(nested);
            result.addAll(settingsNestedTypes(nested));
        }
        return result;
    }

    private static List<Class<?>> records(Class<?>... roots) {
        var result = new ArrayList<Class<?>>();
        for (var root : roots) {
            collectRecords(root, result);
        }
        return result;
    }

    private static void collectRecords(Class<?> type, List<Class<?>> out) {
        if (type.isRecord()) {
            out.add(type);
        }
        for (var nested : type.getDeclaredClasses()) {
            collectRecords(nested, out);
        }
    }

    private static Set<String> expectedArrayTypes(List<Class<?>> records) {
        var result = new HashSet<String>();
        for (var record : records) {
            for (var component : record.getRecordComponents()) {
                collectArrayType(component.getGenericType(), result);
            }
        }
        return result;
    }

    private static void collectArrayType(Type type, Set<String> out) {
        if (type instanceof Class<?> clazz) {
            out.add(clazz.getName() + "[]");
        } else if (type instanceof ParameterizedType parameterized) {
            collectArrayType(parameterized.getRawType(), out);
            for (var argument : parameterized.getActualTypeArguments()) {
                collectArrayType(argument, out);
            }
        } else if (type instanceof GenericArrayType array) {
            collectArrayType(array.getGenericComponentType(), out);
        } else if (type instanceof WildcardType wildcard) {
            for (var bound : wildcard.getUpperBounds()) {
                collectArrayType(bound, out);
            }
            for (var bound : wildcard.getLowerBounds()) {
                collectArrayType(bound, out);
            }
        }
    }

    private static List<String> expectedParameterTypes(Class<?> type) throws Exception {
        Class<?>[] parameterTypes;
        if (type.isRecord()) {
            var components = Arrays.stream(type.getRecordComponents())
                .map(component -> component.getType())
                .toArray(Class<?>[]::new);
            parameterTypes = type.getDeclaredConstructor(components).getParameterTypes();
        } else {
            parameterTypes = type.getDeclaredConstructor().getParameterTypes();
        }
        return Arrays.stream(parameterTypes).map(Class::getName).toList();
    }

    private static List<String> expectedRecordAccessors(Class<?> type) {
        return Arrays.stream(type.getRecordComponents())
            .map(component -> component.getName())
            .toList();
    }

    private static List<String> expectedFields(Class<?> type) {
        return Arrays.stream(type.getFields())
            .map(field -> field.getName())
            .toList();
    }

    private static List<String> constructorParameterTypes(JsonNode reflection, String type) {
        var methods = methods(reflection, type);
        if (methods == null) {
            return List.of();
        }
        for (var method : methods) {
            var name = method.get("name");
            var parameterTypes = method.get("parameterTypes");
            if (name != null && "<init>".equals(name.asString())
                    && parameterTypes != null && parameterTypes.isArray()) {
                var result = new ArrayList<String>();
                for (var parameterType : parameterTypes) {
                    result.add(parameterType.asString());
                }
                return result;
            }
        }
        return List.of();
    }

    private static boolean hasNoArgConstructor(JsonNode reflection, String type) {
        var methods = methods(reflection, type);
        if (methods == null) {
            return false;
        }
        for (var method : methods) {
            var name = method.get("name");
            var parameterTypes = method.get("parameterTypes");
            if (name != null && "<init>".equals(name.asString())
                    && parameterTypes != null && parameterTypes.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static List<String> methodNames(JsonNode reflection, String type) {
        var methods = methods(reflection, type);
        if (methods == null) {
            return List.of();
        }
        var result = new ArrayList<String>();
        for (var method : methods) {
            var name = method.get("name");
            var parameterTypes = method.get("parameterTypes");
            if (name != null && parameterTypes != null && parameterTypes.isEmpty()) {
                result.add(name.asString());
            }
        }
        return result;
    }

    private static List<String> fieldNames(JsonNode reflection, String type) {
        var entry = entryForType(reflection, type);
        if (entry == null) {
            return List.of();
        }
        var fields = entry.get("fields");
        if (fields == null || !fields.isArray()) {
            return List.of();
        }
        var result = new ArrayList<String>();
        for (var field : fields) {
            var name = field.get("name");
            if (name != null) {
                result.add(name.asString());
            }
        }
        return result;
    }

    private static JsonNode methods(JsonNode reflection, String type) {
        var entry = entryForType(reflection, type);
        if (entry == null) {
            return null;
        }
        var methods = entry.get("methods");
        return methods != null && methods.isArray() ? methods : null;
    }

    private static JsonNode entryForType(JsonNode reflection, String type) {
        for (var entry : reflection) {
            var entryType = entry.get("type");
            if (entryType != null && type.equals(entryType.asString())) {
                return entry;
            }
        }
        return null;
    }

    private static InputStream resource() {
        var in = ReachabilityMetadataTest.class.getResourceAsStream(RESOURCE);
        assertThat(in).as("missing resource %s", RESOURCE).isNotNull();
        return in;
    }

    private static JsonNode section(JsonNode root, String name) {
        var node = root.get(name);
        assertThat(node).as("missing section %s", name).isNotNull();
        assertThat(node.isArray()).as("section %s must be an array", name).isTrue();
        assertThat(node.isEmpty()).as("section %s must not be empty", name).isFalse();
        return node;
    }

    private static Set<String> types(JsonNode section) {
        var result = new HashSet<String>();
        for (var entry : section) {
            var type = entry.get("type");
            if (type != null && type.isTextual()) {
                result.add(type.asString());
            }
        }
        return result;
    }

    private static Set<String> jniAccessibleTypes(JsonNode reflection) {
        var result = new HashSet<String>();
        for (var entry : reflection) {
            var flag = entry.get("jniAccessible");
            var type = entry.get("type");
            if (flag != null && flag.asBoolean() && type != null && type.isTextual()) {
                result.add(type.asString());
            }
        }
        return result;
    }

    private static Set<String> globs(JsonNode section) {
        var result = new HashSet<String>();
        for (var entry : section) {
            var glob = entry.get("glob");
            if (glob != null && glob.isTextual()) {
                result.add(glob.asString());
            }
        }
        return result;
    }
}
