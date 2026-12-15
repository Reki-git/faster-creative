package dev.fastercreative;

import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public final class Admission {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[a-zA-Z0-9_-]{32}");
    private static final String SUFFIX = ".faster-creative.invalid";

    private Admission() {}

    static String issue(Path directory, GameProfile profile, SocketAddress origin) throws IOException {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String ip = origin instanceof InetSocketAddress socket && socket.getAddress() != null
                ? socket.getAddress().getHostAddress() : "127.0.0.1";
        write(directory, token + ".offer", List.of(profile.getId().toString(), profile.getName(), ip,
                Long.toString(System.currentTimeMillis() + 120_000)));
        return token;
    }

    public static boolean validToken(String token) {
        return token != null && TOKEN.matcher(token).matches();
    }

    public static String handshakeHost(String token) {
        return token + SUFFIX;
    }

    public static String fromHandshake(String host) {
        if (!host.endsWith(SUFFIX)) return null;
        String token = host.substring(0, host.length() - SUFFIX.length());
        return validToken(token) ? token : null;
    }

    static GameProfile claim(Path directory, String token, String name, SocketAddress origin) throws IOException {
        if (!validToken(token) || !(origin instanceof InetSocketAddress socket) || socket.getAddress() == null) {
            return null;
        }
        Path offer = directory.resolve(token + ".offer");
        Path claimed = directory.resolve(token + ".claimed");
        if (Files.exists(claimed) || !Files.isRegularFile(offer)) return null;
        List<String> data;
        try {
            data = Files.readAllLines(offer);
            if (data.size() != 4 || !name.equals(data.get(1)) || !socket.getAddress().getHostAddress().equals(data.get(2))
                    || System.currentTimeMillis() > Long.parseLong(data.get(3))) {
                return null;
            }
            GameProfile profile = new GameProfile(UUID.fromString(data.get(0)), data.get(1));
            // The same atomic claim file also arbitrates cancellation by the parent process.
            Files.createFile(claimed);
            deleteOffer(offer);
            return profile;
        } catch (FileAlreadyExistsException | java.nio.file.NoSuchFileException | IllegalArgumentException invalid) {
            return null;
        }
    }

    static boolean joined(Path directory, String token) {
        return Files.isRegularFile(directory.resolve(token + ".joined"));
    }

    static void acknowledge(Path directory, String token) throws IOException {
        if (validToken(token)) write(directory, token + ".joined", List.of());
    }

    static void revoke(Path directory, String token) throws IOException {
        try {
            Files.createFile(directory.resolve(token + ".claimed"));
        } catch (FileAlreadyExistsException ignored) {
            // The token is already unclaimable.
        } catch (java.nio.file.NoSuchFileException exited) {
            return;
        }
        deleteOffer(directory.resolve(token + ".offer"));
        Files.deleteIfExists(directory.resolve(token + ".joined"));
    }

    private static void deleteOffer(Path offer) throws IOException {
        try {
            Files.deleteIfExists(offer);
        } catch (AccessDeniedException ignored) {
            // Windows may lock a concurrent reader. The claim marker invalidates the offer until cleanup.
        }
    }

    static void write(Path directory, String filename, List<String> lines) throws IOException {
        Path temporary = Files.createTempFile(directory, "writing-", ".tmp");
        try {
            Files.write(temporary, lines);
            Files.move(temporary, directory.resolve(filename), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
