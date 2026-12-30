import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

public class HashUtil {

    public static final List<String> SUPPORTED_ALGORITHMS =
            List.of("SHA-256", "SHA-512", "MD5", "SHA-1");

    // Normalizes user input (e.g., "sha256" -> "SHA-256") and rejects unsupported names
    public static String normalizeAlgorithm(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Algorithm name cannot be empty.");
        }
        String clean = input.strip().toUpperCase();
        clean = switch (clean) {
            case "SHA256" -> "SHA-256";
            case "SHA512" -> "SHA-512";
            case "SHA1" -> "SHA-1";
            default -> clean;
        };
        if (!SUPPORTED_ALGORITHMS.contains(clean)) {
            throw new IllegalArgumentException("Unsupported algorithm: " + input);
        }
        return clean;
    }

    // Computes the hex hash of a plain text string (UTF-8)
    public static String hashText(String text, String algorithm)
            throws NoSuchAlgorithmException {
        String normalizedAlgo = normalizeAlgorithm(algorithm);
        MessageDigest digest = MessageDigest.getInstance(normalizedAlgo);
        byte[] hashBytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hashBytes);
    }

    // Computes the hex hash of a file by streaming it in 8 KB chunks
    public static String hashFile(Path filePath, String algorithm)
            throws IOException, NoSuchAlgorithmException {
        if (!Files.exists(filePath)) {
            throw new IllegalArgumentException("File does not exist: " + filePath);
        }
        if (!Files.isRegularFile(filePath)) {
            throw new IllegalArgumentException("Path is not a regular file: " + filePath);
        }

        String normalizedAlgo = normalizeAlgorithm(algorithm);
        MessageDigest digest = MessageDigest.getInstance(normalizedAlgo);
        byte[] buffer = new byte[8192];

        try (InputStream in = Files.newInputStream(filePath)) {
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    // Counts how many individual bits differ between two equal-length hex hashes
    public static int countDifferingBits(String hex1, String hex2) {
        if (hex1 == null || hex2 == null || hex1.length() != hex2.length()) {
            throw new IllegalArgumentException("Hashes must be non-null and equal in length.");
        }
        int differingBits = 0;
        for (int i = 0; i < hex1.length(); i++) {
            int nibble1 = Character.digit(hex1.charAt(i), 16);
            int nibble2 = Character.digit(hex2.charAt(i), 16);
            if (nibble1 == -1 || nibble2 == -1) {
                throw new IllegalArgumentException("Invalid hex character in hash.");
            }
            // XOR highlights differing bits; bitCount counts how many 1s remain
            differingBits += Integer.bitCount(nibble1 ^ nibble2);
        }
        return differingBits;
    }
}