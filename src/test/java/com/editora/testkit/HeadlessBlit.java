package com.editora.testkit;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeModel;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.security.ProtectionDomain;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The test JVMs' agent ({@code -javaagent}, built by the {@code test-agent} jar execution in {@code pom.xml}): makes
 * the Headless Glass platform copy each painted frame a row at a time.
 *
 * <p>JavaFX 27's {@code HeadlessWindow.blit} copies a frame into the platform's screen buffer one pixel at a time and
 * takes a new {@code IntBuffer} view of that buffer for every pixel: a window's worth (up to a million) of small
 * objects each frame. When the JIT turns them into registers the copy is cheap; whether it does depends on what the
 * JVM ran before, and in a CI shard it often did not. Then every frame was some 60 MB of garbage: in one shard's JVM
 * 104 GB, 57 % of all it allocated, and 37 % of the FX thread's time went to the copy. CommandSweepFxTest, which paints
 * after each of its 10,000 commands, took from 60 to 195 s on the same code.
 *
 * <p>Only the method's body changes, to a call of {@link #blit}; which pixels land where, and where an out-of-range
 * window throws, stay as JavaFX has them. When JavaFX's class no longer has that method, nothing changes and
 * {@link #installed} says so: {@code HeadlessBlitFxTest} then fails, to have the agent removed or updated.
 */
public final class HeadlessBlit {

    /** The class whose method is replaced, as the JVM names it. */
    static final String WINDOW = "com/sun/glass/ui/headless/HeadlessWindow";

    private static final String METHOD = "blit";
    private static final String DESCRIPTOR = "(Lcom/sun/glass/ui/Pixels;)V";

    private static volatile boolean installed;
    private static final AtomicLong FRAMES = new AtomicLong();

    private HeadlessBlit() {}

    /** The agent's entry point: rewrites the class as it loads, before the toolkit starts. */
    public static void premain(String args, Instrumentation instrumentation) {
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(
                    ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
                if (!WINDOW.equals(name)) {
                    return null;
                }
                try {
                    return rewrite(bytes);
                } catch (RuntimeException | LinkageError e) {
                    System.err.println("HeadlessBlit: left " + name + " as it is: " + e);
                    return null; // a transformer's exception is dropped silently: say it, and change nothing
                }
            }
        });
    }

    /** {@code bytes} with {@code blit}'s body replaced by a call of {@link #blit}, or null when it has no such method. */
    static byte[] rewrite(byte[] bytes) {
        ClassFile files = ClassFile.of();
        ClassModel model = files.parse(bytes);
        boolean found = model.methods().stream()
                .anyMatch(m -> m.methodName().equalsString(METHOD)
                        && m.methodType().equalsString(DESCRIPTOR)
                        && m.code().isPresent());
        if (!found) {
            return null;
        }
        MethodTypeDesc call =
                MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_Object, ConstantDescs.CD_Object);
        byte[] out = files.transformClass(
                model,
                ClassTransform.transformingMethods(
                        m -> m.methodName().equalsString(METHOD)
                                && m.methodType().equalsString(DESCRIPTOR),
                        (method, element) -> {
                            if (element instanceof CodeModel) {
                                method.withCode(code -> code.aload(0)
                                        .aload(1)
                                        .invokestatic(ClassDesc.of(HeadlessBlit.class.getName()), METHOD, call)
                                        .return_());
                            } else {
                                method.with(element);
                            }
                        }));
        installed = true;
        return out;
    }

    /** Whether the agent replaced the method in this JVM. */
    public static boolean installed() {
        return installed;
    }

    /** How many frames went through {@link #blit} in this JVM. */
    public static long frames() {
        return FRAMES.get();
    }

    /**
     * What {@code HeadlessWindow.blit(pixels)} does, a row at a time: the frame's pixels into the screen buffer at the
     * window's position. FX thread, as the original.
     */
    public static void blit(Object window, Object pixels) {
        Access a = Access.of(window.getClass(), pixels.getClass());
        try {
            int width = (int) a.width.invoke(pixels);
            int height = (int) a.height.invoke(pixels);
            int x = (int) a.x.invoke(window);
            int y = (int) a.y.invoke(window);
            IntBuffer from = (IntBuffer) a.buffer.invoke(pixels);
            IntBuffer to = ((ByteBuffer) a.frameBuffer.get(window)).asIntBuffer();
            int stride = a.stride.getInt(window);
            for (int row = 0; row < height; row++) {
                int at = (y + row) * stride + x;
                int src = row * width;
                if (at >= 0 && at + width <= to.limit() && src + width <= from.limit()) {
                    to.put(at, from, src, width);
                } else {
                    // Past the screen: pixel by pixel, failing where JavaFX does.
                    for (int col = 0; col < width; col++) {
                        to.put(at + col, from.get(src + col));
                    }
                }
            }
            FRAMES.incrementAndGet();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("HeadlessBlit: cannot read the headless window or its pixels", e);
        }
    }

    /** The members {@link #blit} reads, looked up once. */
    private record Access(
            Method width, Method height, Method buffer, Method x, Method y, Field frameBuffer, Field stride) {

        private static volatile Access cached;

        static Access of(Class<?> window, Class<?> pixels) {
            Access a = cached;
            if (a == null) {
                try {
                    Class<?> pixelsType = Class.forName("com.sun.glass.ui.Pixels", false, pixels.getClassLoader());
                    Class<?> windowType = Class.forName("com.sun.glass.ui.Window", false, window.getClassLoader());
                    Class<?> headless = Class.forName(WINDOW.replace('/', '.'), false, window.getClassLoader());
                    a = new Access(
                            pixelsType.getMethod("getWidth"),
                            pixelsType.getMethod("getHeight"),
                            pixelsType.getMethod("getBuffer"),
                            windowType.getMethod("getX"),
                            windowType.getMethod("getY"),
                            accessible(headless.getDeclaredField("frameBuffer")),
                            accessible(headless.getDeclaredField("stride")));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("HeadlessBlit: the headless window is not as expected", e);
                }
                cached = a;
            }
            return a;
        }

        private static Field accessible(Field f) {
            f.setAccessible(true);
            return f;
        }
    }
}
