package com.editora.vfs;

import java.io.IOException;
import java.nio.file.LinkOption;

import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpErrorDataHandler;
import org.apache.sshd.sftp.client.SftpVersionSelector;
import org.apache.sshd.sftp.client.fs.SftpFileSystem;
import org.apache.sshd.sftp.client.fs.SftpFileSystemProvider;
import org.apache.sshd.sftp.client.fs.SftpPath;

/**
 * Apache MINA's SFTP provider, made safe for one {@link SftpPath} read from several threads at once.
 *
 * <p>MINA's path caches its attributes for the length of a read, and counts the reads it is inside in a plain
 * field ({@code SftpPathImpl.cacheAttributes}). The editor hands one path to several threads together: a file's
 * load reads its attributes while the looks its tab asks for (may it be written? does a save need the
 * administrator?) read them on threads of their own. Two reads at once could lose a count, and a later read then
 * threw {@code IllegalStateException: SftpPathImpl.cacheAttributes(boolean) not properly nested}, so the file
 * failed to open; a lost count the other way left the path caching for good, answering every later read with old
 * attributes. Every attribute read (the views', {@code Files.readAttributes}, {@code Files.exists}) comes through
 * {@link #readRemoteAttributes}, so it is held on the path here: reads of one path take turns, a nested read on the
 * same thread goes on, and reads of different paths do not wait for each other.
 */
final class SharedPathSftpProvider extends SftpFileSystemProvider {

    private SharedPathSftpProvider(SshClient client) {
        super(client, SftpVersionSelector.CURRENT, SftpErrorDataHandler.EMPTY);
    }

    /**
     * The file system over {@code session}, as {@code SftpClientFactory.instance().createSftpFileSystem(session)}
     * makes it (one provider per file system), with this provider.
     */
    static SftpFileSystem open(ClientSession session) throws IOException {
        return new SharedPathSftpProvider((SshClient) session.getFactoryManager()).newFileSystem(session);
    }

    @Override
    public SftpClient.Attributes readRemoteAttributes(SftpPath path, LinkOption... options) throws IOException {
        synchronized (path) {
            return super.readRemoteAttributes(path, options);
        }
    }
}
