package com.editora.tray;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the Linux tray writes on the bus ({@link SniWire}), read back as text with each container's declared contents
 * checked against what was written into it, so a wrong shape fails here and not only on a desktop's panel.
 */
class SniWireTest {

    /** Writes a body as text, checking every container's contents. Top-level signature in {@link #signature}. */
    static final class Text implements BusOut {
        final StringBuilder out = new StringBuilder();
        final StringBuilder signature = new StringBuilder();
        /** Per open container: its declared contents, the signature written into it, and its kind. */
        private final Deque<String[]> open = new ArrayDeque<>();

        private void wrote(String type) {
            if (open.isEmpty()) {
                signature.append(type);
                return;
            }
            String[] top = open.peek();
            if (top[2].equals("a")) {
                assertEquals(top[0], type, "an a" + top[0] + " holds only " + top[0]);
            } else {
                top[1] = top[1] + type;
            }
        }

        @Override
        public void open(char type, String contents) {
            out.append(type).append('<');
            open.push(new String[] {contents, "", String.valueOf(type)});
        }

        @Override
        public void close() {
            String[] top = open.pop();
            if (!top[2].equals("a")) {
                assertEquals(top[0], top[1], "the " + top[2] + " declared " + top[0] + " holds " + top[1]);
            }
            out.append('>');
            String full = switch (top[2]) {
                case "a" -> "a" + top[0];
                case "r" -> "(" + top[0] + ")";
                case "e" -> "{" + top[0] + "}";
                default -> "v";
            };
            wrote(full);
        }

        @Override
        public void string(String value) {
            out.append('"').append(value).append('"');
            wrote("s");
        }

        @Override
        public void objectPath(String value) {
            out.append('@').append(value);
            wrote("o");
        }

        @Override
        public void int32(int value) {
            out.append(value).append(' ');
            wrote("i");
        }

        @Override
        public void uint32(int value) {
            out.append(value).append("u ");
            wrote("u");
        }

        @Override
        public void bool(boolean value) {
            out.append(value).append(' ');
            wrote("b");
        }

        @Override
        public void bytes(byte[] value) {
            out.append('[').append(value.length).append(" bytes]");
            wrote("ay");
        }
    }

    private static final List<TrayView.Item> MENU = List.of(
            TrayView.Item.note(3, "2 sessions wait on you"),
            TrayView.Item.divider(),
            TrayView.Item.action(100, "Fix_the build"),
            TrayView.Item.divider(),
            TrayView.Item.action(1, "Show ADE"),
            TrayView.Item.action(2, "Quit Editora"));

    private static SniWire.Item item() {
        return new SniWire.Item(
                "NeedsAttention",
                "Editora ADE · 2 waiting",
                List.of(new SniWire.Pixmap(16, SniWire.pixmapBytes(new int[16 * 16]))));
    }

    @Test
    void getAllIsADictionaryOfEveryItemProperty() throws Exception {
        Text t = new Text();
        SniWire.itemProperties(t, item());
        assertEquals("a{sv}", t.signature.toString());
        for (String name : SniWire.ITEM_PROPERTIES) {
            assertTrue(t.out.toString().contains('"' + name + '"'), name);
        }
        assertTrue(t.out.toString().contains("\"Status\"v<\"NeedsAttention\">"));
        assertTrue(t.out.toString().contains("\"Menu\"v<@/MenuBar>"));
    }

    @Test
    void eachItemPropertyIsAVariantAndAnUnknownOneIsRefused() throws Exception {
        for (String name : SniWire.ITEM_PROPERTIES) {
            Text t = new Text();
            assertTrue(SniWire.itemProperty(t, name, item()), name);
            assertEquals("v", t.signature.toString(), name);
        }
        Text t = new Text();
        assertFalse(SniWire.itemProperty(t, "Nope", item()));
        assertEquals("", t.out.toString());
    }

    @Test
    void theToolTipIsTitleAndText() throws Exception {
        Text t = new Text();
        SniWire.itemProperty(t, "ToolTip", item());
        assertEquals("v<r<\"\"a<>\"Editora\"\"Editora ADE · 2 waiting\">>", t.out.toString());
    }

    @Test
    void theLayoutIsTheRootWithEveryItem() throws Exception {
        Text t = new Text();
        SniWire.layout(t, 7, MENU, SniWire.ROOT);
        assertEquals("u(ia{sv}av)", t.signature.toString());
        String out = t.out.toString();
        assertTrue(out.startsWith("7u r<0 a<e<\"children-display\"v<\"submenu\">>>"), out);
        assertTrue(out.contains("\"label\"v<\"Fix__the build\">"), "an underscore is no mnemonic: " + out);
        assertTrue(out.contains((SniWire.SEPARATOR_BASE + 1) + " a<e<\"type\"v<\"separator\">>>"), out);
        assertTrue(out.contains("3 a<e<\"label\"v<\"2 sessions wait on you\">>e<\"enabled\"v<false >>>"), out);
    }

    @Test
    void oneItemsLayoutHasNoChildren() throws Exception {
        Text t = new Text();
        SniWire.layout(t, 7, MENU, 1);
        assertEquals("u(ia{sv}av)", t.signature.toString());
        assertTrue(t.out.toString().contains("\"Show ADE\""));
        Text unknown = new Text();
        SniWire.layout(unknown, 7, MENU, 555);
        assertEquals("u(ia{sv}av)", unknown.signature.toString());
    }

    @Test
    void groupPropertiesListTheItemsAsked() throws Exception {
        Text all = new Text();
        SniWire.groupProperties(all, MENU, new int[0]);
        assertEquals("a(ia{sv})", all.signature.toString());
        Text some = new Text();
        SniWire.groupProperties(some, MENU, new int[] {1, 2, 9999});
        assertTrue(
                some.out.toString().contains("Show ADE") && some.out.toString().contains("Quit Editora"));
        assertFalse(some.out.toString().contains("Fix"));
    }

    @Test
    void getPropertyAnswersAnItemsProperties() throws Exception {
        Text t = new Text();
        assertTrue(SniWire.itemPropertyOf(t, MENU, 100, "label"));
        assertEquals("v<\"Fix__the build\">", t.out.toString());
        assertFalse(SniWire.itemPropertyOf(new Text(), MENU, 100, "type"), "an item has no type, a separator has");
        assertTrue(SniWire.itemPropertyOf(new Text(), MENU, SniWire.SEPARATOR_BASE + 1, "type"));
        assertFalse(SniWire.itemPropertyOf(new Text(), MENU, 42, "label"));
    }

    @Test
    void theMenusOwnPropertiesAreVersionThree() throws Exception {
        Text t = new Text();
        SniWire.menuProperties(t);
        assertEquals("a{sv}", t.signature.toString());
        assertTrue(t.out.toString().contains("\"Version\"v<3u >"));
    }

    @Test
    void pixmapsAreArgbInNetworkOrder() {
        assertArrayEquals(new byte[] {(byte) 0x80, 0x11, 0x22, 0x33}, SniWire.pixmapBytes(new int[] {0x80112233}));
    }

    @Test
    void aSessionWaitingAsksForAttention() {
        assertEquals("NeedsAttention", SniWire.status(TrayView.State.WAITING));
        assertEquals("Active", SniWire.status(TrayView.State.WORKING));
        assertEquals("Active", SniWire.status(TrayView.State.IDLE));
    }

    @Test
    void aWaitIsUntilTheBusNeedsProcessing() {
        assertEquals(-1, LinuxStatusNotifier.waitMillis(-1L, 1000));
        assertEquals(0, LinuxStatusNotifier.waitMillis(500, 1000));
        assertEquals(2, LinuxStatusNotifier.waitMillis(2500, 1000), "rounded up, never early");
    }
}
