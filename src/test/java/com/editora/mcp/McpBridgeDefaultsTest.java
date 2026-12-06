package com.editora.mcp;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every default of {@link McpBridge}, for a bridge that does not provide the feature, answers (a refusal, an empty
 * answer or nothing) or refuses with an {@link IllegalStateException} that says what is not available, which the
 * server reports as the tool's error. Nothing else: a tool a window has not wired must not break the server's reply.
 */
class McpBridgeDefaultsTest {

    private static Object blank(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        // one return per type: a ternary of mixed numbers would promote them all to long
        if (type == int.class) {
            return Integer.valueOf(0);
        }
        if (type == long.class) {
            return Long.valueOf(0);
        }
        if (type == short.class) {
            return Short.valueOf((short) 0);
        }
        if (type == byte.class) {
            return Byte.valueOf((byte) 0);
        }
        if (type == double.class) {
            return Double.valueOf(0);
        }
        if (type == float.class) {
            return Float.valueOf(0);
        }
        if (type == char.class) {
            return ' ';
        }
        if (type == String.class) {
            return "";
        }
        if (type == List.class) {
            return List.of();
        }
        if (type == Map.class) {
            return Map.of();
        }
        if (type == Set.class) {
            return Set.of();
        }
        if (type == Optional.class) {
            return Optional.empty();
        }
        return null;
    }

    @Test
    void everyDefaultAnswersOrSaysWhatIsNotAvailable() throws Exception {
        InvocationHandler handler = (proxy, method, args) -> method.isDefault()
                ? InvocationHandler.invokeDefault(proxy, method, args)
                : blank(method.getReturnType());
        McpBridge bridge = (McpBridge)
                Proxy.newProxyInstance(McpBridge.class.getClassLoader(), new Class<?>[] {McpBridge.class}, handler);
        List<String> failed = new ArrayList<>();
        int called = 0;
        for (Method m : McpBridge.class.getMethods()) {
            if (!m.isDefault() || Modifier.isStatic(m.getModifiers())) {
                continue;
            }
            Object[] args = new Object[m.getParameterCount()];
            for (int i = 0; i < args.length; i++) {
                args[i] = blank(m.getParameterTypes()[i]);
            }
            try {
                m.invoke(bridge, args);
                called++;
            } catch (java.lang.reflect.InvocationTargetException e) {
                // A refusal is an IllegalStateException with words for the agent ("The debugger is not available."),
                // which the server turns into the tool's error; anything else is a bug.
                Throwable cause = e.getCause();
                if (cause instanceof IllegalStateException refusal
                        && refusal.getMessage() != null
                        && !refusal.getMessage().isBlank()) {
                    called++;
                } else {
                    failed.add(m.getName() + ": " + cause);
                }
            }
        }
        assertEquals(List.of(), failed, "a default must not fail");
        assertTrue(called > 20, "the defaults were called: " + called);
    }
}
