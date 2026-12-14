package com.editora.vfs;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.channels.AsynchronousChannelGroup;
import java.nio.channels.AsynchronousServerSocketChannel;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.CompletionHandler;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import org.apache.sshd.common.FactoryManager;
import org.apache.sshd.common.io.IoAcceptor;
import org.apache.sshd.common.io.IoHandler;
import org.apache.sshd.common.io.IoServiceFactory;
import org.apache.sshd.common.io.nio2.Nio2Acceptor;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactory;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.util.threads.CloseableExecutorService;
import org.apache.sshd.server.SshServer;

/**
 * Embedded MINA SSH servers for tests, whose {@code stop(true)} cannot throw "Executor has been shut down" on a JDK
 * thread. Every test that runs its own {@link SshServer} makes it with {@link #create()}.
 *
 * <p><b>The race (Windows only).</b> Closing the listening socket aborts the accept MINA always keeps pending. On
 * Windows, {@code WindowsAsynchronousServerSocketChannelImpl.implClose} waits only until the I/O completion port
 * thread has <i>received</i> the aborted completion. That thread then calls {@code AcceptTask.failed}, which hands the
 * handler to the channel group's executor ({@code Invoker.invokeIndirectly} → {@code executeOnPooledThread}).
 * Meanwhile the closing thread has gone on to {@code Nio2ServiceFactory.doCloseImmediately}, whose
 * {@code group.shutdownNow()} shut MINA's {@code NoCloseExecutor} around that executor. When the completion port
 * thread loses the race, {@code NoCloseExecutor.execute} throws {@code IllegalStateException: Executor has been shut
 * down} on an {@code InnocuousThread}, and {@code UncaughtExceptions} fails whichever test is running. On Linux the
 * pending accept's failure is handed over on the closing thread, inside {@code close()}, so it never loses.
 *
 * <p><b>The fix.</b> The server's acceptor counts its accepts from the call to {@code accept} until their handler has
 * run, which is after the hand-over. Before MINA shuts the group down, the factory unbinds the acceptor and waits
 * (bounded) until none is pending. If one never settles, it says so on stderr and closes anyway, so the exception, if
 * it comes, is still reported and is not swallowed.
 *
 * <p>Only the acceptor is covered: a server session still open at {@code stop} has a pending read whose abort could
 * race the same way. The tests close their clients first, so their server sessions have ended before the server
 * stops.
 */
final class EmbeddedSshServers {

    /** How long a stop waits for the aborted accept's hand-over; it takes microseconds. */
    static final Duration SETTLE = Duration.ofSeconds(10);

    private EmbeddedSshServers() {}

    /** {@link SshServer#setUpDefaultServer()}, with an acceptor that is stopped without the race. */
    static SshServer create() {
        SshServer server = SshServer.setUpDefaultServer();
        server.setIoServiceFactoryFactory(new SettlingFactoryFactory());
        return server;
    }

    /** Makes the factories that wait for their acceptors before they shut their channel group down. */
    private static final class SettlingFactoryFactory extends Nio2ServiceFactoryFactory {
        @Override
        public IoServiceFactory create(FactoryManager manager) {
            return new SettlingServiceFactory(manager, newExecutor(), newExecutor());
        }
    }

    /** A {@link Nio2ServiceFactory} whose acceptors have settled before its channel group is shut down. */
    static final class SettlingServiceFactory extends Nio2ServiceFactory {
        private final List<SettlingAcceptor> acceptors = new CopyOnWriteArrayList<>();
        private volatile int pendingAtShutdown = -1;

        SettlingServiceFactory(
                FactoryManager manager, CloseableExecutorService executor, CloseableExecutorService resumeTasks) {
            super(manager, executor, resumeTasks);
        }

        @Override
        public IoAcceptor createAcceptor(IoHandler handler) {
            SettlingAcceptor acceptor = new SettlingAcceptor(
                    this, getFactoryManager(), handler, privateField("group"), privateField("resuming"));
            acceptors.add(acceptor);
            return autowireCreatedService(acceptor);
        }

        @Override
        protected void doCloseImmediately() {
            try {
                for (SettlingAcceptor acceptor : acceptors) {
                    acceptor.unbind();
                    acceptor.awaitSettled(SETTLE);
                }
                pendingAtShutdown =
                        acceptors.stream().mapToInt(SettlingAcceptor::pending).sum();
            } finally {
                super.doCloseImmediately();
            }
        }

        /** The acceptors this factory made, for the regression test. */
        List<SettlingAcceptor> acceptors() {
            return acceptors;
        }

        /** Accepts not yet handed over when the channel group was shut down; -1 before it was. */
        int pendingAtShutdown() {
            return pendingAtShutdown;
        }

        /**
         * The channel group and resume executor that {@code Nio2ServiceFactory} keeps private and passes to the
         * acceptors it makes. An upgrade that renames them fails here, by name, rather than racing again.
         */
        @SuppressWarnings("unchecked")
        private <T> T privateField(String name) {
            try {
                Field field = Nio2ServiceFactory.class.getDeclaredField(name);
                field.setAccessible(true);
                return (T) field.get(this);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(
                        "Nio2ServiceFactory." + name + " is gone: update EmbeddedSshServers for this MINA version", e);
            }
        }
    }

    /** A {@link Nio2Acceptor} that knows how many of its accepts have not been handed to their handler yet. */
    static final class SettlingAcceptor extends Nio2Acceptor {
        private final Object lock = new Object();
        private int pending;

        SettlingAcceptor(
                Nio2ServiceFactory factory,
                FactoryManager manager,
                IoHandler handler,
                AsynchronousChannelGroup group,
                ExecutorService resumeTasks) {
            super(factory, manager, handler, group, resumeTasks);
        }

        @Override
        protected AsynchronousServerSocketChannel openAsynchronousServerSocketChannel(
                SocketAddress address, AsynchronousChannelGroup group) throws IOException {
            return new CountingServerChannel(super.openAsynchronousServerSocketChannel(address, group));
        }

        /** Accepts asked for whose handler has not run yet. */
        int pending() {
            synchronized (lock) {
                return pending;
            }
        }

        /**
         * Waits until every accept's handler has run. Called once the channels are closed, when the last accept has
         * failed or is failing; MINA does not accept again on a closed channel.
         */
        void awaitSettled(Duration timeout) {
            long deadline = System.nanoTime() + timeout.toNanos();
            synchronized (lock) {
                while (pending > 0) {
                    long left = deadline - System.nanoTime();
                    if (left <= 0) {
                        System.err.println("EmbeddedSshServers: " + pending + " accept(s) on " + this
                                + " not handed to their handler after " + timeout
                                + "; shutting the channel group down anyway. An \"Executor has been shut down\" on a JDK"
                                + " thread next is the accept-abort race this class exists to prevent.");
                        return;
                    }
                    try {
                        lock.wait(Math.max(1, left / 1_000_000));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }

        private void began() {
            synchronized (lock) {
                pending++;
            }
        }

        private void ended() {
            synchronized (lock) {
                pending--;
                lock.notifyAll();
            }
        }

        /**
         * The listening channel, unchanged except that each {@code accept} is counted until its handler returns. The
         * count drops after the handler, so an accept the handler starts again is counted before this one ends.
         */
        private final class CountingServerChannel extends AsynchronousServerSocketChannel {
            private final AsynchronousServerSocketChannel channel;

            CountingServerChannel(AsynchronousServerSocketChannel channel) {
                super(channel.provider());
                this.channel = channel;
            }

            @Override
            public <A> void accept(A attachment, CompletionHandler<AsynchronousSocketChannel, ? super A> handler) {
                began();
                try {
                    channel.accept(attachment, new CompletionHandler<AsynchronousSocketChannel, A>() {
                        @Override
                        public void completed(AsynchronousSocketChannel result, A a) {
                            try {
                                handler.completed(result, a);
                            } finally {
                                ended();
                            }
                        }

                        @Override
                        public void failed(Throwable exc, A a) {
                            try {
                                handler.failed(exc, a);
                            } finally {
                                ended();
                            }
                        }
                    });
                } catch (RuntimeException e) {
                    ended(); // refused at once (a pending accept, a shut group): no handler will run
                    throw e;
                }
            }

            @Override
            public Future<AsynchronousSocketChannel> accept() {
                return channel.accept();
            }

            @Override
            public AsynchronousServerSocketChannel bind(SocketAddress local, int backlog) throws IOException {
                channel.bind(local, backlog);
                return this;
            }

            @Override
            public <T> AsynchronousServerSocketChannel setOption(SocketOption<T> name, T value) throws IOException {
                channel.setOption(name, value);
                return this;
            }

            @Override
            public <T> T getOption(SocketOption<T> name) throws IOException {
                return channel.getOption(name);
            }

            @Override
            public Set<SocketOption<?>> supportedOptions() {
                return channel.supportedOptions();
            }

            @Override
            public SocketAddress getLocalAddress() throws IOException {
                return channel.getLocalAddress();
            }

            @Override
            public boolean isOpen() {
                return channel.isOpen();
            }

            @Override
            public void close() throws IOException {
                channel.close();
            }
        }
    }
}
