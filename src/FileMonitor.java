import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

public class FileMonitor {

    private static final String HEADER_ALGO = "#ALGO=";
    private static final String HEADER_DIR = "#DIR=";
    private static final String HEADER_CREATED = "#CREATED=";

    // Scans targetDir recursively and writes each file's hash to baselineFile
    public static int createBaseline(Path targetDir, Path baselineFile, String algorithm)
            throws IOException, NoSuchAlgorithmException {
        Path normalizedDir = targetDir.toAbsolutePath().normalize();
        Path normalizedBaseline = baselineFile.toAbsolutePath().normalize();

        if (!Files.exists(normalizedDir) || !Files.isDirectory(normalizedDir)) {
            throw new IllegalArgumentException("Folder does not exist or is not a directory: " + normalizedDir);
        }

        String normalizedAlgo = HashUtil.normalizeAlgorithm(algorithm);

        if (normalizedBaseline.getParent() != null) {
            Files.createDirectories(normalizedBaseline.getParent());
        }

        List<Path> files;
        try (Stream<Path> walk = Files.walk(normalizedDir)) {
            files = walk
                    .filter(Files::isRegularFile)
                    .map(p -> p.toAbsolutePath().normalize())
                    .filter(p -> !p.equals(normalizedBaseline)) // ignore snapshot file itself
                    .sorted()
                    .toList();
        }

        String timestamp = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        List<String> lines = new ArrayList<>();
        lines.add(HEADER_ALGO + normalizedAlgo);
        lines.add(HEADER_DIR + normalizedDir);
        lines.add(HEADER_CREATED + timestamp);

        for (Path file : files) {
            String hash = HashUtil.hashFile(file, normalizedAlgo);
            String relPath = normalizedDir.relativize(file).toString().replace('\\', '/');
            lines.add(hash + "\t" + relPath);
        }

        Files.write(normalizedBaseline, lines, StandardCharsets.UTF_8);
        return files.size();
    }

    // Compares the current folder state against baselineFile and prints a change report
    public static int verifyDirectory(Path baselineFile)
            throws IOException, NoSuchAlgorithmException {
        Path normalizedBaseline = baselineFile.toAbsolutePath().normalize();
        if (!Files.exists(normalizedBaseline) || !Files.isRegularFile(normalizedBaseline)) {
            throw new IllegalArgumentException("Baseline file not found: " + normalizedBaseline);
        }

        List<String> lines = Files.readAllLines(normalizedBaseline, StandardCharsets.UTF_8);
        String algorithm = null;
        String dirPathStr = null;
        String createdAt = "unknown";
        Map<String, String> baselineHashes = new TreeMap<>();

        for (String rawLine : lines) {
            String trimmed = rawLine.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith(HEADER_ALGO)) {
                algorithm = HashUtil.normalizeAlgorithm(trimmed.substring(HEADER_ALGO.length()));
            } else if (trimmed.startsWith(HEADER_DIR)) {
                dirPathStr = trimmed.substring(HEADER_DIR.length()).strip();
            } else if (trimmed.startsWith(HEADER_CREATED)) {
                createdAt = trimmed.substring(HEADER_CREATED.length()).strip();
            } else if (trimmed.startsWith("#")) {
                continue;
            } else {
                String[] parts = rawLine.split("\t", 2);
                if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                    throw new IllegalArgumentException("Corrupted baseline line: " + rawLine);
                }
                String storedHash = parts[0].strip().toLowerCase();
                if (!storedHash.matches("[0-9a-f]+")) {
                    throw new IllegalArgumentException("Invalid hash value in baseline: " + parts[0]);
                }
                baselineHashes.put(parts[1], storedHash);
            }
        }

        if (algorithm == null || dirPathStr == null) {
            throw new IllegalArgumentException(
                    "Baseline file is missing required header (#ALGO or #DIR).");
        }

        Path normalizedDir = Path.of(dirPathStr).toAbsolutePath().normalize();
        if (!Files.exists(normalizedDir) || !Files.isDirectory(normalizedDir)) {
            throw new IllegalArgumentException("Monitored folder no longer exists: " + normalizedDir);
        }

        List<Path> currentFiles;
        try (Stream<Path> walk = Files.walk(normalizedDir)) {
            currentFiles = walk
                    .filter(Files::isRegularFile)
                    .map(p -> p.toAbsolutePath().normalize())
                    .filter(p -> !p.equals(normalizedBaseline))
                    .sorted()
                    .toList();
        }

        Map<String, String> currentHashes = new TreeMap<>();
        for (Path file : currentFiles) {
            String hash = HashUtil.hashFile(file, algorithm);
            String relPath = normalizedDir.relativize(file).toString().replace('\\', '/');
            currentHashes.put(relPath, hash);
        }

        int unchanged = 0;
        List<String> modified = new ArrayList<>();
        List<String> deleted = new ArrayList<>();
        List<String> added = new ArrayList<>();

        for (Map.Entry<String, String> entry : baselineHashes.entrySet()) {
            String path = entry.getKey();
            String oldHash = entry.getValue();
            if (!currentHashes.containsKey(path)) {
                deleted.add(path);
            } else if (currentHashes.get(path).equals(oldHash)) {
                unchanged++;
            } else {
                modified.add(path + "\n    OLD: " + oldHash + "\n    NEW: " + currentHashes.get(path));
            }
        }

        for (String path : currentHashes.keySet()) {
            if (!baselineHashes.containsKey(path)) {
                added.add(path + "  [" + currentHashes.get(path) + "]");
            }
        }

        System.out.println("\n=== File-Change Detection Report ===");
        System.out.println("Folder    : " + normalizedDir);
        System.out.println("Algorithm : " + algorithm);
        System.out.println("Baseline  : " + createdAt);
        System.out.println("------------------------------------");

        if (!modified.isEmpty()) {
            System.out.println("[MODIFIED]");
            for (String item : modified) {
                System.out.println("  ~ " + item);
            }
        }
        if (!added.isEmpty()) {
            System.out.println("[ADDED]");
            for (String item : added) {
                System.out.println("  + " + item);
            }
        }
        if (!deleted.isEmpty()) {
            System.out.println("[DELETED]");
            for (String item : deleted) {
                System.out.println("  - " + item);
            }
        }

        int totalChanges = modified.size() + added.size() + deleted.size();
        System.out.println("------------------------------------");
        System.out.printf("Summary: %d Unchanged | %d Modified | %d Added | %d Deleted%n",
                unchanged, modified.size(), added.size(), deleted.size());
        if (totalChanges == 0) {
            System.out.println("Status : [OK] No changes detected. All files match baseline.");
        } else {
            System.out.println("Status : [ALERT] " + totalChanges + " change(s) detected!");
        }
        return totalChanges;
    }
}