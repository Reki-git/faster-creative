package dev.fastercreative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

record ChildWorldRequest(Path directory, int port) {
    static boolean exists(Path control) {
        return Files.isRegularFile(control.resolve("world-request"));
    }

    static void publish(Path control, Path directory, int port, CreativeSettings settings) throws IOException {
        if (exists(control)) throw new IOException("The background process has already been assigned a creative sub-save");
        settings.writeApplied(control);
        Admission.write(control, "world-request", List.of(directory.toAbsolutePath().normalize().toString(), Integer.toString(port)));
    }

    static ChildWorldRequest read(Path control) throws IOException {
        var lines = Files.readAllLines(control.resolve("world-request"));
        if (lines.size() != 2) throw new IOException("Invalid creative sub-save world request");
        try {
            Path world = Path.of(lines.getFirst());
            int port = Integer.parseInt(lines.get(1));
            if (world.isAbsolute() && port >= 0 && port <= 65535) return new ChildWorldRequest(world, port);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid creative sub-save world request", invalid);
        }
        throw new IOException("Invalid world path or port in the creative sub-save world request");
    }
}
