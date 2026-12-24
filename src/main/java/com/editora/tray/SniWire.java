package com.editora.tray;

import java.io.IOException;
import java.util.List;

/**
 * What the Linux tray says on the session bus, written through a {@link BusOut}: the StatusNotifierItem's properties
 * (the KDE specification, which GNOME's AppIndicator extension follows) and the {@code com.canonical.dbusmenu}
 * layout its menu is read through. Pure: {@link LinuxStatusNotifier} hands it a message, a test hands it text.
 */
final class SniWire {

    static final String ITEM_PATH = "/StatusNotifierItem";
    static final String MENU_PATH = "/MenuBar";
    static final String ITEM_INTERFACE = "org.kde.StatusNotifierItem";
    static final String MENU_INTERFACE = "com.canonical.dbusmenu";
    static final String PROPERTIES = "org.freedesktop.DBus.Properties";
    static final String INTROSPECTABLE = "org.freedesktop.DBus.Introspectable";
    static final String WATCHER = "org.kde.StatusNotifierWatcher";
    static final String WATCHER_PATH = "/StatusNotifierWatcher";

    /** dbusmenu's version of the protocol: 3, as libdbusmenu and KDE speak it. */
    static final int MENU_VERSION = 3;

    /** The menu's root, which holds the items. */
    static final int ROOT = 0;

    /** Separators have no id of their own in a {@link TrayView}: on the wire they are this plus their index. */
    static final int SEPARATOR_BASE = 1_000_000;

    /** The icon's sizes on the bus: a panel picks the nearest to its own, at 1x and 2x. */
    static final int[] ICON_SIZES = {16, 22, 24, 32, 48};

    /** The item's properties, in the order {@code GetAll} lists them. */
    static final List<String> ITEM_PROPERTIES = List.of(
            "Category",
            "Id",
            "Title",
            "Status",
            "WindowId",
            "IconName",
            "IconPixmap",
            "OverlayIconName",
            "OverlayIconPixmap",
            "AttentionIconName",
            "AttentionIconPixmap",
            "AttentionMovieName",
            "ToolTip",
            "ItemIsMenu",
            "Menu",
            "IconThemePath");

    /** The menu's own properties. */
    static final List<String> MENU_PROPERTIES = List.of("Version", "TextDirection", "Status", "IconThemePath");

    /** One size of the icon, as the item's pixmaps carry it: ARGB32 in network byte order. */
    record Pixmap(int size, byte[] argb) {}

    /**
     * The item as shown: {@code status} is {@code Active} or {@code NeedsAttention}; {@code icons} one pixmap a size.
     */
    record Item(String status, String tooltip, List<Pixmap> icons) {}

    private SniWire() {}

    /** The status for {@code state}: a session waiting on you asks for attention. Pure. */
    static String status(TrayView.State state) {
        return state == TrayView.State.WAITING ? "NeedsAttention" : "Active";
    }

    /** {@code argb} pixels as an SNI pixmap's bytes: each pixel A, R, G, B. Pure. */
    static byte[] pixmapBytes(int[] argb) {
        byte[] out = new byte[argb.length * 4];
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            out[4 * i] = (byte) (p >>> 24);
            out[4 * i + 1] = (byte) (p >>> 16);
            out[4 * i + 2] = (byte) (p >>> 8);
            out[4 * i + 3] = (byte) p;
        }
        return out;
    }

    /** A menu label as dbusmenu reads it: an underscore marks a mnemonic, so a title's own is doubled. Pure. */
    static String label(String text) {
        return text.replace("_", "__");
    }

    /**
     * Writes item property {@code name} as a variant and returns true, or writes nothing and returns false for a
     * property the item does not have.
     */
    static boolean itemProperty(BusOut out, String name, Item item) throws IOException {
        switch (name) {
            case "Category" -> variant(out, "ApplicationStatus");
            case "Id" -> variant(out, "editora");
            case "Title" -> variant(out, "Editora");
            case "Status" -> variant(out, item.status());
            case "WindowId" -> {
                out.open('v', "i");
                out.int32(0);
                out.close();
            }
            case "IconName", "OverlayIconName", "AttentionIconName", "AttentionMovieName", "IconThemePath" ->
                variant(out, "");
            case "IconPixmap", "AttentionIconPixmap" -> {
                out.open('v', "a(iiay)");
                pixmaps(out, item.icons());
                out.close();
            }
            case "OverlayIconPixmap" -> {
                out.open('v', "a(iiay)");
                pixmaps(out, List.of());
                out.close();
            }
            case "ToolTip" -> {
                out.open('v', "(sa(iiay)ss)");
                out.open('r', "sa(iiay)ss");
                out.string("");
                pixmaps(out, List.of());
                out.string("Editora");
                out.string(item.tooltip());
                out.close();
                out.close();
            }
            case "ItemIsMenu" -> {
                out.open('v', "b");
                out.bool(false);
                out.close();
            }
            case "Menu" -> {
                out.open('v', "o");
                out.objectPath(MENU_PATH);
                out.close();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Writes every item property, an {@code a{sv}}. */
    static void itemProperties(BusOut out, Item item) throws IOException {
        out.open('a', "{sv}");
        for (String name : ITEM_PROPERTIES) {
            out.open('e', "sv");
            out.string(name);
            itemProperty(out, name, item);
            out.close();
        }
        out.close();
    }

    /** Writes menu property {@code name} as a variant and returns true; false, writing nothing, for an unknown one. */
    static boolean menuProperty(BusOut out, String name) throws IOException {
        switch (name) {
            case "Version" -> {
                out.open('v', "u");
                out.uint32(MENU_VERSION);
                out.close();
            }
            case "TextDirection" -> variant(out, "ltr");
            case "Status" -> variant(out, "normal");
            case "IconThemePath" -> {
                out.open('v', "as");
                out.open('a', "s");
                out.close();
                out.close();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Writes every menu property, an {@code a{sv}}. */
    static void menuProperties(BusOut out) throws IOException {
        out.open('a', "{sv}");
        for (String name : MENU_PROPERTIES) {
            out.open('e', "sv");
            out.string(name);
            menuProperty(out, name);
            out.close();
        }
        out.close();
    }

    /** The id {@code item}, the {@code index}th of the menu, has on the wire. Pure. */
    static int wireId(TrayView.Item item, int index) {
        return item.separator() ? SEPARATOR_BASE + index : item.id();
    }

    /**
     * Writes {@code GetLayout}'s reply, {@code u(ia{sv}av)}: the revision, then item {@code parent} with its children —
     * the root with every item, or one item alone.
     */
    static void layout(BusOut out, int revision, List<TrayView.Item> items, int parent) throws IOException {
        out.uint32(revision);
        out.open('r', "ia{sv}av");
        if (parent == ROOT) {
            out.int32(ROOT);
            out.open('a', "{sv}");
            entry(out, "children-display", "submenu");
            out.close();
            out.open('a', "v");
            for (int i = 0; i < items.size(); i++) {
                out.open('v', "(ia{sv}av)");
                out.open('r', "ia{sv}av");
                out.int32(wireId(items.get(i), i));
                itemProps(out, items.get(i));
                out.open('a', "v");
                out.close();
                out.close();
                out.close();
            }
            out.close();
        } else {
            int index = indexOf(items, parent);
            out.int32(parent);
            if (index < 0) {
                out.open('a', "{sv}");
                out.close();
            } else {
                itemProps(out, items.get(index));
            }
            out.open('a', "v");
            out.close();
        }
        out.close();
    }

    /** Writes {@code GetGroupProperties}'s reply, {@code a(ia{sv})}, for {@code ids} (every item when empty). */
    static void groupProperties(BusOut out, List<TrayView.Item> items, int[] ids) throws IOException {
        out.open('a', "(ia{sv})");
        if (ids.length == 0) {
            for (int i = 0; i < items.size(); i++) {
                out.open('r', "ia{sv}");
                out.int32(wireId(items.get(i), i));
                itemProps(out, items.get(i));
                out.close();
            }
        } else {
            for (int id : ids) {
                int index = indexOf(items, id);
                if (index >= 0) {
                    out.open('r', "ia{sv}");
                    out.int32(id);
                    itemProps(out, items.get(index));
                    out.close();
                }
            }
        }
        out.close();
    }

    /**
     * Writes item {@code id}'s property {@code name} as a variant ({@code GetProperty}) and returns true; false for an
     * item or property the menu does not have.
     */
    static boolean itemPropertyOf(BusOut out, List<TrayView.Item> items, int id, String name) throws IOException {
        int index = indexOf(items, id);
        if (index < 0) {
            return false;
        }
        TrayView.Item item = items.get(index);
        switch (name) {
            case "type" -> {
                if (!item.separator()) {
                    return false;
                }
                variant(out, "separator");
            }
            case "label" -> variant(out, label(item.label()));
            case "enabled" -> {
                out.open('v', "b");
                out.bool(item.enabled());
                out.close();
            }
            case "visible" -> {
                out.open('v', "b");
                out.bool(true);
                out.close();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** The index of the item with wire id {@code id}, or -1. Pure. */
    static int indexOf(List<TrayView.Item> items, int id) {
        for (int i = 0; i < items.size(); i++) {
            if (wireId(items.get(i), i) == id) {
                return i;
            }
        }
        return -1;
    }

    /** One item's properties, an {@code a{sv}}: a separator's type, or a label and whether it can be chosen. */
    private static void itemProps(BusOut out, TrayView.Item item) throws IOException {
        out.open('a', "{sv}");
        if (item.separator()) {
            entry(out, "type", "separator");
        } else {
            entry(out, "label", label(item.label()));
            out.open('e', "sv");
            out.string("enabled");
            out.open('v', "b");
            out.bool(item.enabled());
            out.close();
            out.close();
        }
        out.close();
    }

    private static void pixmaps(BusOut out, List<Pixmap> icons) throws IOException {
        out.open('a', "(iiay)");
        for (Pixmap p : icons) {
            out.open('r', "iiay");
            out.int32(p.size());
            out.int32(p.size());
            out.bytes(p.argb());
            out.close();
        }
        out.close();
    }

    private static void entry(BusOut out, String key, String value) throws IOException {
        out.open('e', "sv");
        out.string(key);
        variant(out, value);
        out.close();
    }

    private static void variant(BusOut out, String value) throws IOException {
        out.open('v', "s");
        out.string(value);
        out.close();
    }

    /** The item's introspection data, for a host that asks ({@code Introspect}). */
    static final String ITEM_XML = """
            <!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN"
             "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
            <node>
              <interface name="org.kde.StatusNotifierItem">
                <property name="Category" type="s" access="read"/>
                <property name="Id" type="s" access="read"/>
                <property name="Title" type="s" access="read"/>
                <property name="Status" type="s" access="read"/>
                <property name="WindowId" type="i" access="read"/>
                <property name="IconName" type="s" access="read"/>
                <property name="IconPixmap" type="a(iiay)" access="read"/>
                <property name="OverlayIconName" type="s" access="read"/>
                <property name="OverlayIconPixmap" type="a(iiay)" access="read"/>
                <property name="AttentionIconName" type="s" access="read"/>
                <property name="AttentionIconPixmap" type="a(iiay)" access="read"/>
                <property name="AttentionMovieName" type="s" access="read"/>
                <property name="ToolTip" type="(sa(iiay)ss)" access="read"/>
                <property name="ItemIsMenu" type="b" access="read"/>
                <property name="Menu" type="o" access="read"/>
                <property name="IconThemePath" type="s" access="read"/>
                <method name="ContextMenu"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
                <method name="Activate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
                <method name="SecondaryActivate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
                <method name="Scroll"><arg name="delta" type="i" direction="in"/><arg name="orientation" type="s" direction="in"/></method>
                <signal name="NewTitle"/>
                <signal name="NewIcon"/>
                <signal name="NewAttentionIcon"/>
                <signal name="NewOverlayIcon"/>
                <signal name="NewToolTip"/>
                <signal name="NewStatus"><arg name="status" type="s"/></signal>
              </interface>
              <interface name="org.freedesktop.DBus.Properties">
                <method name="Get"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/></method>
                <method name="GetAll"><arg type="s" direction="in"/><arg type="a{sv}" direction="out"/></method>
              </interface>
              <interface name="org.freedesktop.DBus.Introspectable">
                <method name="Introspect"><arg type="s" direction="out"/></method>
              </interface>
            </node>
            """;

    /** The menu's introspection data. */
    static final String MENU_XML = """
            <!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN"
             "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
            <node>
              <interface name="com.canonical.dbusmenu">
                <property name="Version" type="u" access="read"/>
                <property name="TextDirection" type="s" access="read"/>
                <property name="Status" type="s" access="read"/>
                <property name="IconThemePath" type="as" access="read"/>
                <method name="GetLayout">
                  <arg type="i" direction="in"/><arg type="i" direction="in"/><arg type="as" direction="in"/>
                  <arg type="u" direction="out"/><arg type="(ia{sv}av)" direction="out"/>
                </method>
                <method name="GetGroupProperties">
                  <arg type="ai" direction="in"/><arg type="as" direction="in"/><arg type="a(ia{sv})" direction="out"/>
                </method>
                <method name="GetProperty">
                  <arg type="i" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/>
                </method>
                <method name="Event">
                  <arg type="i" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="in"/><arg type="u" direction="in"/>
                </method>
                <method name="EventGroup">
                  <arg type="a(isvu)" direction="in"/><arg type="ai" direction="out"/>
                </method>
                <method name="AboutToShow"><arg type="i" direction="in"/><arg type="b" direction="out"/></method>
                <method name="AboutToShowGroup">
                  <arg type="ai" direction="in"/><arg type="ai" direction="out"/><arg type="ai" direction="out"/>
                </method>
                <signal name="ItemsPropertiesUpdated"><arg type="a(ia{sv})"/><arg type="a(ias)"/></signal>
                <signal name="LayoutUpdated"><arg type="u"/><arg type="i"/></signal>
              </interface>
              <interface name="org.freedesktop.DBus.Properties">
                <method name="Get"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/></method>
                <method name="GetAll"><arg type="s" direction="in"/><arg type="a{sv}" direction="out"/></method>
              </interface>
              <interface name="org.freedesktop.DBus.Introspectable">
                <method name="Introspect"><arg type="s" direction="out"/></method>
              </interface>
            </node>
            """;
}
