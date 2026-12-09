package cs321.create;

import cs321.btree.BTree;
import cs321.btree.BTreeException;
import cs321.btree.TreeObject;
import cs321.common.ParseArgumentException;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.PrintWriter;

/**
- Builds a disk-based B-Tree from a wrangled SSH log file and optionally exports
- a debug dump file and a SQLite database table.
 */
public class SSHCreateBTree {

    private static final int DISK_BLOCK_SIZE = 4096;
    private static final int NODE_HEADER_SIZE = Long.BYTES + Byte.BYTES + Integer.BYTES; // 13 bytes
    private static final String DEFAULT_DB_NAME = "SSHLogDB.db";

    /**
- Parses CLI flags, builds the B-Tree from the log file, and writes optional
- dump/database outputs.
     *
- @param args command-line arguments
     */
    public static void main(String[] args) {
        try {
            SSHCreateBTreeArguments myArgs = parseArguments(args);

            // Use the optimal block-aligned degree if --degree=0
            int cliDegree = myArgs.getDegree();
            int actualDegree = (cliDegree == 0) ? calculateOptimumDegree() : cliDegree;

            File inputFile = resolveInputFile(myArgs.getSSHFileName());
            String baseName = inputFile.getName();
            String treeType = myArgs.getTreeType();

            // Create the B-Tree file on disk (with optional LRU cache)
            String btreeFileName = baseName + ".ssh.btree." + treeType + "." + cliDegree;
            try (BTree btree = new BTree(actualDegree, btreeFileName, myArgs.isUseCache(), myArgs.getCacheSize())) {

                populateBTreeFromLog(btree, inputFile, treeType);

                // Write an in-order traversal file when --debug=1
                if (myArgs.getDebugLevel() == 1) {
                    String dumpFileName = "dump-" + treeType + "." + cliDegree + ".txt";
                    try (PrintWriter out = new PrintWriter(dumpFileName)) {
                        btree.dumpToFile(out);
                    }
                    System.err.println(btree.getCacheStats());
                }

                // Export keys and frequencies to SQLite when --database=yes
                if (myArgs.isUseDatabase()) {
                    String tableName = treeType.replace("-", "");
                    btree.dumpToDatabase(DEFAULT_DB_NAME, tableName);
                }
            }

        } catch (ParseArgumentException e) {
            printUsageAndExit(e.getMessage());
        } catch (BTreeException | IOException e) {
            System.err.println("Error creating BTree: " + e.getMessage());
            System.exit(1);
        }
    }

    /**
- Parses and validates command-line arguments.
     *
- @param args command-line arguments
- @return parsed arguments
- @throws ParseArgumentException if any required argument is missing or invalid
     */
    public static SSHCreateBTreeArguments parseArguments(String[] args) throws ParseArgumentException {
        return SSHCreateBTreeArguments.parseArguments(args);
    }

    /**
- Finds the largest B-Tree degree whose node fits inside a 4096-byte disk block.
     *
- @return optimal B-Tree degree
     */
    public static int calculateOptimumDegree() {
        int t = 2;
        while (true) {
            int next = t + 1;
            int nodeBytes = NODE_HEADER_SIZE + (2 * next - 1) * TreeObject.BYTES + (2 * next) * Long.BYTES;
            if (nodeBytes > DISK_BLOCK_SIZE) {
                return t;
            }
            t = next;
        }
    }

    /**
- Finds the SSH log file directly or inside {@code data/SSH_Files/}.
     *
- @param sshFileName log filename or path
- @return resolved {@link File}
- @throws IOException if the file does not exist
     */
    private static File resolveInputFile(String sshFileName) throws IOException {
        File direct = new File(sshFileName);
        if (direct.exists() && direct.isFile()) {
            return direct;
        }
        File fallback = new File("data/SSH_Files", sshFileName);
        if (fallback.exists() && fallback.isFile()) {
            return fallback;
        }
        throw new IOException("SSH log file not found: " + sshFileName);
    }

    /**
- Reads the SSH log line by line and inserts matching keys into the B-Tree.
     *
- @param btree     B-Tree to populate
- @param inputFile wrangled SSH log file
- @param treeType  target B-Tree type
- @throws IOException if reading fails
     */
    private static void populateBTreeFromLog(BTree btree, File inputFile, String treeType) throws IOException {
        try (BufferedReader reader = new BufferedReader(new FileReader(inputFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String key = extractKey(line, treeType);
                if (key != null) {
                    btree.insert(new TreeObject(key));
                }
            }
        }
    }

    /**
- Builds the B-Tree key from a log line ({@code MM/DD HH:MM:SS Event UserOrHost IP}),
- or returns {@code null} if the line does not match {@code treeType}.
     *
- @param line     single line from the wrangled SSH log
- @param treeType target B-Tree type
- @return formatted key string, or {@code null} if not applicable
     */
    private static String extractKey(String line, String treeType) {
        String[] parts = line.split("\\s+");
        if (parts.length < 4) {
            return null;
        }

        String time = parts[1]; // HH:MM:SS
        String hhmm = (time.length() >= 5) ? time.substring(0, 5) : time;
        String event = parts[2];
        boolean isReverseOrAddress = "reverse".equalsIgnoreCase(event) || "Address".equalsIgnoreCase(event);
        String ip = "Address".equalsIgnoreCase(event) ? parts[3] : parts[parts.length - 1];
        String userOrHost = (parts.length >= 5) ? parts[3] : null;

        switch (treeType) {
            case "accepted-ip":
                return "Accepted".equals(event) ? "Accepted-" + ip : null;
            case "accepted-time":
                return "Accepted".equals(event) ? "Accepted-" + hhmm : null;
            case "invalid-ip":
                return "Invalid".equals(event) ? "Invalid-" + ip : null;
            case "invalid-time":
                return "Invalid".equals(event) ? "Invalid-" + hhmm : null;
            case "failed-ip":
                return "Failed".equals(event) ? "Failed-" + ip : null;
            case "failed-time":
                return "Failed".equals(event) ? "Failed-" + hhmm : null;
            case "reverseaddress-ip":
                return isReverseOrAddress ? event + "-" + ip : null;
            case "reverseaddress-time":
                return isReverseOrAddress ? event + "-" + hhmm : null;
            case "user-ip":
                return (!isReverseOrAddress && userOrHost != null) ? userOrHost + "-" + ip : null;
            default:
                return null;
        }
    }

    /**
- Prints an error and CLI usage instructions to {@code stderr}, then exits.
     *
- @param errorMessage reason parsing failed
     */
    private static void printUsageAndExit(String errorMessage) {
        if (errorMessage != null && !errorMessage.isEmpty()) {
            System.err.println("Argument error: " + errorMessage);
        }
        System.err.println("Usage: java -jar build/libs/SSHCreateBTree.jar "
                + "--cache=<0/1> --degree=<btree-degree> --sshFile=<ssh-File> "
                + "--type=<tree-type> [--cache-size=<n>] --database=<yes/no> [--debug=<0|1>]");
        System.exit(1);
    }
}