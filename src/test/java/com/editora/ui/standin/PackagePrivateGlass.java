package com.editora.ui.standin;

/**
 * A stand-in for Glass's {@code MacApplication} as {@code MacAppMenu} meets it: a package-private class in another
 * package with a public {@code getAppleMenu}.
 */
public final class PackagePrivateGlass {

    private PackagePrivateGlass() {}

    public static Object application(Object menu) {
        return new Hidden(menu);
    }

    static final class Hidden {
        private final Object menu;

        Hidden(Object menu) {
            this.menu = menu;
        }

        public Object getAppleMenu() {
            return menu;
        }
    }
}
