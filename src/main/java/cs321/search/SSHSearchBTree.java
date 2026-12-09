package cs321.search;

import cs321.btree.BTree;
import cs321.btree.BTreeException;
import cs321.btree.TreeObject;
import cs321.common.ParseArgumentException;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Comparator;
import java.util.PriorityQueue;

/**
 * Driver class for searching SSH keys in an existing BTree file using a list of queries.
 * Supports printing all matched keys or only the top-K most frequent matches.
 */
public class SSHSearchBTree {

    /**
     * Orders TreeObjects by frequency (descending), breaking ties alphabetically by key (ascending).
     */
    private static final Comparator<TreeObject> FREQUENCY_COMPARATOR = new Comparator<TreeObject>() {
        @Override
        public int compare(TreeObject a, TreeObject b) {
            int freqCompare = Long.compare(b.getCount(), a.getCount());
            return (freqCompare != 0) ? freqCompare : a.getKey().compareTo(b.getKey());
        }
    };

    /**
     * Parses command-line arguments, queries the BTree for each key in the query file,
     * and prints the matching results.
     *
     * @param args command-line arguments specifying BTree settings, file paths, and optional flags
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

        // Open the BTree in read-only mode alongside the query file
        try (BTree btree = new BTree(searchArgs.getBtreeFileName(), true,
                searchArgs.isUseCache(), searchArgs.getCacheSize());
             BufferedReader reader = new BufferedReader(new FileReader(searchArgs.getQueryFileName()))) {

            // Initialize a priority queue only if filtering for top-K frequencies
            int topK = searchArgs.getTopFrequency();
            PriorityQueue<TreeObject> pq = (topK > 0) ? new PriorityQueue<TreeObject>(FREQUENCY_COMPARATOR) : null;

            String line;
            while ((line = reader.readLine()) != null) {
                String queryKey = line.trim();
                if (queryKey.isEmpty()) {
                    continue;
                }

                TreeObject found = btree.search(queryKey);
                if (found != null) {
                    if (pq != null) {
                        pq.add(found);
                    } else {
                        System.out.println(found.getKey() + " " + found.getCount());
                    }
                }
            }

            // Print the top-K highest frequency matches if top-frequency mode is active
            if (pq != null) {
                int printed = 0;
                while (!pq.isEmpty() && printed < topK) {
                    TreeObject obj = pq.poll();
                    System.out.println(obj.getKey() + " " + obj.getCount());
                    printed++;
                }
            }

            if (searchArgs.getDebugLevel() == 1) {
                System.err.println(btree.getCacheStats());
            }

        } catch (BTreeException | IOException e) {
            System.err.println("Error while searching BTree: " + e.getMessage());
            System.exit(1);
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