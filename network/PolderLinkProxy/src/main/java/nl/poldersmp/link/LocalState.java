package nl.poldersmp.link;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class LocalState {
    private LocalState() {}
    static Path networkRoot(Path dataDirectory) {
        // <network>/<service>/plugins/<plugin>
        return dataDirectory.toAbsolutePath().normalize().getParent().getParent().getParent();
    }
    static void put(Path file, String value) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), "pending-", ".tmp");
        try {
            Files.writeString(tmp, value);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    static boolean locked(Path gate) {
        try {
            List<String> matches = Files.readAllLines(gate).stream()
                .filter(line -> line.startsWith("locked:"))
                .map(line -> line.substring(7).split("#", 2)[0].trim()).toList();
            return matches.size() != 1 || !matches.get(0).equalsIgnoreCase("false");
        } catch (IOException e) { return true; }
    }
    static boolean fresh(long written, long now, long limit) {
        return written > 0 && written <= now && now - written <= limit;
    }
}
