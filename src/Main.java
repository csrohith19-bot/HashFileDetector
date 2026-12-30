import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.Scanner;

public class Main {

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        boolean running = true;

        System.out.println("==========================================");
        System.out.println("  Hash Calculator & File-Change Detector");
        System.out.println("==========================================");

        while (running) {
            printMenu();
            String choice = scanner.nextLine().trim();

            try {
                switch (choice) {
                    case "1" -> handleHashText(scanner);
                    case "2" -> handleHashFile(scanner);
                    case "3" -> handleVerifySingleFile(scanner);
                    case "4" -> handleAvalancheDemo(scanner);
                    case "5" -> handleCreateBaseline(scanner);
                    case "6" -> handleDetectChanges(scanner);
                    case "0" -> {
                        running = false;
                        System.out.println("Exiting. Goodbye!");
                    }
                    default -> System.out.println("[ERROR] Invalid menu option. Enter 0 to 6.");
                }
            } catch (IllegalArgumentException e) {
                System.out.println("[ERROR] " + e.getMessage());
            } catch (IOException e) {
                System.out.println("[I/O ERROR] Could not read/write file: " + e.getMessage());
            } catch (NoSuchAlgorithmException e) {
                System.out.println("[ERROR] Algorithm unavailable in this JDK: " + e.getMessage());
            }
        }
        scanner.close();
    }

    private static void printMenu() {
        System.out.println("\nChoose an option:");
        System.out.println("  1. Hash Text (compare SHA-256, SHA-512, MD5, SHA-1)");
        System.out.println("  2. Hash a Single File");
        System.out.println("  3. Verify Single File Against Expected Hash");
        System.out.println("  4. Avalanche Effect Demo (compare two texts)");
        System.out.println("  5. Create Baseline Snapshot for a Folder");
        System.out.println("  6. Detect File Changes Using Baseline");
        System.out.println("  0. Exit");
        System.out.print("Enter choice: ");
    }

    private static void handleHashText(Scanner scanner) throws NoSuchAlgorithmException {
        System.out.print("Enter text to hash (press Enter for empty string): ");
        String text = scanner.nextLine(); // do not trim; spaces change the hash

        System.out.println("\n--- Hash Comparison ---");
        for (String algo : HashUtil.SUPPORTED_ALGORITHMS) {
            String hash = HashUtil.hashText(text, algo);
            System.out.printf("%-8s (%3d bits): %s%n", algo, hash.length() * 4, hash);
        }
        System.out.println("Note: MD5 and SHA-1 are shown for comparison only; use SHA-256/SHA-512 for security.");
    }

    private static void handleHashFile(Scanner scanner)
            throws IOException, NoSuchAlgorithmException {
        Path filePath = promptExistingFile(scanner, "Enter file path: ");
        String algo = chooseAlgorithm(scanner);

        String hash = HashUtil.hashFile(filePath, algo);
        long sizeBytes = Files.size(filePath);

        System.out.println("\nFile      : " + filePath.toAbsolutePath().normalize());
        System.out.println("Size      : " + sizeBytes + " bytes");
        System.out.println("Algorithm : " + algo);
        System.out.println("Hash      : " + hash);
    }

    private static void handleVerifySingleFile(Scanner scanner)
            throws IOException, NoSuchAlgorithmException {
        Path filePath = promptExistingFile(scanner, "Enter file path to verify: ");
        String algo = chooseAlgorithm(scanner);

        System.out.print("Paste expected hex hash: ");
        String expected = scanner.nextLine().strip().toLowerCase();
        if (expected.isEmpty()) {
            throw new IllegalArgumentException("Expected hash cannot be empty.");
        }

        String actual = HashUtil.hashFile(filePath, algo);
        System.out.println("\nExpected : " + expected);
        System.out.println("Actual   : " + actual);
        if (expected.equalsIgnoreCase(actual)) {
            System.out.println("Result   : [MATCH] File integrity verified.");
        } else {
            System.out.println("Result   : [MISMATCH] WARNING - File was modified or hash is wrong!");
        }
    }

    private static void handleAvalancheDemo(Scanner scanner) throws NoSuchAlgorithmException {
        System.out.print("Enter first text : ");
        String text1 = scanner.nextLine();
        System.out.print("Enter second text: ");
        String text2 = scanner.nextLine();
        String algo = chooseAlgorithm(scanner);

        String hash1 = HashUtil.hashText(text1, algo);
        String hash2 = HashUtil.hashText(text2, algo);
        int diffBits = HashUtil.countDifferingBits(hash1, hash2);
        int totalBits = hash1.length() * 4;
        double percent = (diffBits * 100.0) / totalBits;

        System.out.println("\n--- Avalanche Effect (" + algo + ") ---");
        System.out.println("Hash 1 : " + hash1);
        System.out.println("Hash 2 : " + hash2);
        System.out.printf("Differing bits: %d / %d (%.2f%%)%n", diffBits, totalBits, percent);
        System.out.println("A strong hash flips roughly 50% of bits even for a 1-character change.");
    }

    private static void handleCreateBaseline(Scanner scanner)
            throws IOException, NoSuchAlgorithmException {
        System.out.print("Enter folder path [press Enter for test_folder]: ");
        String dirInput = scanner.nextLine().trim();
        Path folder = dirInput.isEmpty() ? Path.of("test_folder") : cleanPath(dirInput);

        System.out.print("Enter baseline filename [press Enter for baseline.txt]: ");
        String baseInput = scanner.nextLine().trim();
        Path baseline = baseInput.isEmpty() ? Path.of("baseline.txt") : cleanPath(baseInput);

        String algo = chooseAlgorithm(scanner);
        int count = FileMonitor.createBaseline(folder, baseline, algo);

        System.out.println("\n[OK] Baseline created for " + count + " file(s).");
        System.out.println("Saved to: " + baseline.toAbsolutePath().normalize());
    }

    private static void handleDetectChanges(Scanner scanner)
            throws IOException, NoSuchAlgorithmException {
        System.out.print("Enter baseline filename [press Enter for baseline.txt]: ");
        String baseInput = scanner.nextLine().trim();
        Path baseline = baseInput.isEmpty() ? Path.of("baseline.txt") : cleanPath(baseInput);

        FileMonitor.verifyDirectory(baseline);
    }

    private static String chooseAlgorithm(Scanner scanner) {
        System.out.println("Select algorithm:");
        System.out.println("  1. SHA-256 (Recommended)");
        System.out.println("  2. SHA-512");
        System.out.println("  3. MD5     (Legacy - insecure, comparison only)");
        System.out.println("  4. SHA-1   (Legacy - insecure, comparison only)");
        System.out.print("Choice [press Enter for 1]: ");
        String choice = scanner.nextLine().trim();

        return switch (choice) {
            case "", "1" -> "SHA-256";
            case "2" -> "SHA-512";
            case "3" -> "MD5";
            case "4" -> "SHA-1";
            default -> throw new IllegalArgumentException("Invalid algorithm choice: " + choice);
        };
    }

    private static Path promptExistingFile(Scanner scanner, String prompt) {
        System.out.print(prompt);
        String input = scanner.nextLine().trim();
        if (input.isEmpty()) {
            throw new IllegalArgumentException("File path cannot be empty.");
        }
        Path path = cleanPath(input);
        if (!Files.exists(path)) {
            throw new IllegalArgumentException("File not found: " + path);
        }
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("That path is a folder, not a file: " + path);
        }
        return path;
    }

    // Strips surrounding quotes if a user drags a file into the terminal
    private static Path cleanPath(String raw) {
        String trimmed = raw.trim();
        if (trimmed.length() >= 2
                && ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                || (trimmed.startsWith("'") && trimmed.endsWith("'")))) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return Path.of(trimmed);
    }
}