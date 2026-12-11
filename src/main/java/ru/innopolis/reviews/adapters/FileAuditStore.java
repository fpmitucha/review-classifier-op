package ru.innopolis.reviews.adapters;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import ru.innopolis.reviews.application.AuditRecord;
import ru.innopolis.reviews.application.AuditStore;
import ru.innopolis.reviews.application.DependencyException;

public final class FileAuditStore implements AuditStore {
    private final Path path;

    public FileAuditStore(Path path) throws IOException {
        this.path = path.toAbsolutePath();
        Files.createDirectories(this.path.getParent());
        try (var channel = FileChannel.open(this.path, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            channel.force(true);
        }
    }

    @Override
    public synchronized void append(AuditRecord record) {
        try {
            byte[] line = (Json.MAPPER.writeValueAsString(record) + "\n").getBytes(StandardCharsets.UTF_8);
            try (var channel = FileChannel.open(path, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                var buffer = ByteBuffer.wrap(line);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
        } catch (IOException e) {
            throw new DependencyException("audit_unavailable", e);
        }
    }
}
