package cs321.search;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import cs321.btree.BTree;
import cs321.btree.BTreeException;
import cs321.btree.TreeObject;
import cs321.common.ParseArgumentException;

/**
 * Searches for SSH log keys in a serialized disk-based B-Tree binary file
 * and prints matching keys along with their occurrence frequencies.
 * Supports optional filtering for the top N most frequent keys.
 */
public class SSHSearchBTree {

    /**
     * Entry point for searching a B-Tree file using keys specified in a query file.
     *
     * @param args command-line arguments specifying cache configuration, B-Tree degree,
     *             input B-Tree file, query file, and optional top-frequency or debug flags
     */
    public static void main(String[] args) {
        SSHSearchBTreeArguments searchArgs = null;
        try {
            searchArgs = SSHSearchBTreeArguments.parseArguments(args);
        } catch (ParseArgumentException e) {
            System.err.println(e.getMessage());
            printUsage();
            System.exit(1);
        }

        BTree btree = null;
        try {
            // Open the existing B-Tree binary file in read-only mode to prevent overwriting
            btree = new BTree(searchArgs.getBtreeFileName(), true);

            List<TreeObject> results = new ArrayList<>();

            // Read query keys line by line and search for each key in the B-Tree
            try (BufferedReader reader = new BufferedReader(new FileReader(searchArgs.getQueryFileName()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String queryKey = line.trim();
                    if (queryKey.isEmpty()) {
                        continue;
                    }

                    TreeObject found = btree.search(queryKey);
                    if (found != null) {
                        results.add(found);
                    }
                }
            }

            // If --top-frequency is set, sort by frequency descending (tie-break by key ascending) and keep top N
            if (searchArgs.getTopFrequency() > 0) {
                results.sort((a, b) -> {
                    int freqCompare = Long.compare(b.getCount(), a.getCount());
                    return (freqCompare != 0) ? freqCompare : a.getKey().compareTo(b.getKey());
                });
                int limit = Math.min(searchArgs.getTopFrequency(), results.size());
                results = results.subList(0, limit);
            }

            // Print each matching key and its frequency
            for (TreeObject obj : results) {
                System.out.println(obj.getKey() + " " + obj.getCount());
            }

        } catch (BTreeException | IOException e) {
            System.err.println("Error while searching BTree: " + e.getMessage());
            System.exit(1);
        } finally {
            if (btree != null) {
                try {
                    btree.close();
                } catch (IOException ignored) {
                    // Ignore errors while closing the read-only file handle
                }
            }
        }
    }

    /**
     * Prints the expected command-line usage format to standard error.
     */
    private static void printUsage() {
        System.err.println("Usage: java SSHSearchBTree --cache=<0|1> --degree=<btree-degree> " +
                "--btree-file=<btree-filename> --query-file=<query-filename> " +
                "[--top-frequency=<10|25|50>] [--cache-size=<n>] [--debug=<0|1>]");
    }
}