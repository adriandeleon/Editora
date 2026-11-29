package com.editora.editor.debug;

import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Function headers that end in neither {@code {} nor {@code :} (Ruby's {@code def work(n)}, Elixir's {@code def f(x)
 * do}, Lua's {@code function f(x)}): each is a scope of its own. Before, every method was top-level code, so a stop in
 * one painted its values on the other methods' lines and headers.
 */
class InlineValueScopeHeadersTest {

    private static IntFunction<String> lines(String text) {
        String[] all = text.split("\n", -1);
        return i -> i >= 0 && i < all.length ? all[i] : "";
    }

    @Test
    void rubyMethodsAreScopesOfTheirOwn() {
        IntFunction<String> ruby = lines("""
                class Shop
                  def work(n)
                    total = n * 2
                    total
                  end

                  def other(x)
                    n = x + 1
                  end
                end
                """);
        assertTrue(InlineValueScope.sameScope(ruby, 2, 3), "work's own lines");
        assertFalse(InlineValueScope.sameScope(ruby, 2, 7), "other's n is not work's");
        assertFalse(InlineValueScope.sameScope(ruby, 2, 6), "nor its header");
    }

    @Test
    void luaAndElixirFunctionsToo() {
        IntFunction<String> lua = lines("""
                function f(x)
                  local y = x
                end
                function g(y)
                  return y
                end
                """);
        assertFalse(InlineValueScope.sameScope(lua, 1, 4));
        IntFunction<String> elixir = lines("""
                defmodule M do
                  def f(x) do
                    x + 1
                  end
                  def g(x) do
                    x * 2
                  end
                end
                """);
        assertFalse(InlineValueScope.sameScope(elixir, 2, 5));
        assertTrue(InlineValueScope.sameScope(elixir, 2, 2));
    }
}
