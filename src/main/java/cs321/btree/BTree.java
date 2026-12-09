package cs321.btree;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Disk-based B-Tree storing SSH keys and their occurrence frequencies.
 */
public class BTree implements BTreeInterface {

    private static final int DEFAULT_DEGREE = 2;
    private static final int MAX_KEY_LENGTH = 32;
    private static final int METADATA_SIZE = Long.BYTES + Integer.BYTES + Long.BYTES + Long.BYTES + Integer.BYTES; // 32 bytes
    private static final int NODE_HEADER_SIZE = Long.BYTES + Byte.BYTES + Integer.BYTES; // 13 bytes

    private RandomAccessFile file;
    private final int degree;
    private final int nodeByteSize;

    private long rootOffset;
    private long size;
    private long numNodes;
    private int height;
    private BTreeNode root;

    /**
     * Represents a single B-Tree node stored on disk.
     */
    private class BTreeNode {
        long offset;
        boolean isLeaf;
        int numKeys;
        TreeObject[] keys;
        long[] children;

        /**
         * Constructs an empty B-Tree node at the given disk offset.
         *
         * @param offset byte offset in the backing file
         * @param isLeaf true if the node has no children
         */
        BTreeNode(long offset, boolean isLeaf) {
            this.offset = offset;
            this.isLeaf = isLeaf;
            this.numKeys = 0;
            this.keys = new TreeObject[2 * degree - 1];
            this.children = new long[2 * degree];
            for (int i = 0; i < children.length; i++) {
                this.children[i] = -1L;
            }
        }
    }

    /**
     * Creates an empty B-Tree using the default degree of 2.
     *
     * @param fileName path to the backing B-Tree file
     * @throws BTreeException if the file name is invalid or disk initialization fails
     */
    public BTree(String fileName) throws BTreeException {
        this(DEFAULT_DEGREE, fileName);
    }

    /**
     * Creates an empty B-Tree with the specified minimum degree and initializes its disk file.
     *
     * @param degree   minimum degree (t >= 2)
     * @param fileName path to the backing B-Tree file
     * @throws BTreeException if the degree or file name is invalid, or if I/O fails
     */
    public BTree(int degree, String fileName) throws BTreeException {
        if (fileName == null || fileName.isEmpty()) {
            throw new BTreeException("BTree file name cannot be null or empty.");
        }
        if (degree < 2) {
            throw new BTreeException("BTree degree must be at least 2.");
        }

        this.degree = degree;
        this.nodeByteSize = NODE_HEADER_SIZE + (2 * degree - 1) * TreeObject.BYTES + (2 * degree) * Long.BYTES;

        try {
            this.file = new RandomAccessFile(new File(fileName), "rw");
            this.file.setLength(0);
            this.size = 0;
            this.numNodes = 0;
            this.height = 0;
            this.root = allocateNode(true);
            this.rootOffset = this.root.offset;

            writeMetadata();
            diskWrite(this.root);
        } catch (IOException e) {
            throw new BTreeException("Failed to initialize BTree file: " + e.getMessage());
        }
    }
    /**
     * Opens an existing B-Tree binary file from disk in read-only mode for searching.
     *
     * @param fileName   path to the existing B-Tree binary file
     * @param readOnly   must be true to open without overwriting
     * @throws BTreeException if the file cannot be opened or metadata is invalid
     */
    public BTree(String fileName, boolean readOnly) throws BTreeException {
        if (!readOnly) {
            throw new BTreeException("Use BTree(degree, fileName) to create a new B-Tree.");
        }
        if (fileName == null || fileName.isEmpty()) {
            throw new BTreeException("BTree file name cannot be null or empty.");
        }

        try {
            File btreeFile = new File(fileName);
            if (!btreeFile.exists() || !btreeFile.isFile()) {
                throw new BTreeException("BTree file does not exist: " + fileName);
            }

            this.file = new RandomAccessFile(btreeFile, "r");
            byte[] metaBytes = new byte[METADATA_SIZE];
            this.file.readFully(metaBytes);

            ByteBuffer buffer = ByteBuffer.wrap(metaBytes);
            this.rootOffset = buffer.getLong();
            this.degree = buffer.getInt();
            this.size = buffer.getLong();
            this.numNodes = buffer.getLong();
            this.height = buffer.getInt();

            this.nodeByteSize = NODE_HEADER_SIZE + (2 * degree - 1) * TreeObject.BYTES + (2 * degree) * Long.BYTES;
            this.root = null; // Temporarily null so diskRead loads the root node from disk
            this.root = diskRead(this.rootOffset);
        } catch (IOException e) {
            throw new BTreeException("Failed to open existing BTree file: " + e.getMessage());
        }
    }

    /**
     * Closes the underlying RandomAccessFile handle.
     *
     * @throws IOException if closing the file fails
     */
    public void close() throws IOException {
        if (this.file != null) {
            this.file.close();
        }
    }

    /**
     * Allocates a new node at the next sequential byte offset and increments the node count.
     *
     * @param isLeaf true if the allocated node is a leaf
     * @return the newly allocated BTreeNode
     */
    private BTreeNode allocateNode(boolean isLeaf) {
        long offset = METADATA_SIZE + numNodes * (long) nodeByteSize;
        numNodes++;
        return new BTreeNode(offset, isLeaf);
    }

    /**
     * Writes tree metadata (root offset, degree, size, node count, height) to the start of the file.
     *
     * @throws IOException if writing to disk fails
     */
    private void writeMetadata() throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(METADATA_SIZE);
        buffer.putLong(rootOffset);
        buffer.putInt(degree);
        buffer.putLong(size);
        buffer.putLong(numNodes);
        buffer.putInt(height);

        file.seek(0);
        file.write(buffer.array());
    }

    /**
     * Serializes a node and writes it to its fixed byte offset on disk.
     *
     * @param node the node to write
     * @throws IOException if writing to disk fails
     */
    public void diskWrite(BTreeNode node) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(nodeByteSize);
        buffer.putLong(node.offset);
        buffer.put((byte) (node.isLeaf ? 1 : 0));
        buffer.putInt(node.numKeys);

        for (int i = 0; i < 2 * degree - 1; i++) {
            if (i < node.numKeys && node.keys[i] != null) {
                String key = truncateKey(node.keys[i].getKey());
                for (int c = 0; c < MAX_KEY_LENGTH; c++) {
                    buffer.putChar(c < key.length() ? key.charAt(c) : '\0');
                }
                buffer.putLong(node.keys[i].getCount());
            } else {
                for (int c = 0; c < MAX_KEY_LENGTH; c++) {
                    buffer.putChar('\0');
                }
                buffer.putLong(0L);
            }
        }

        for (int i = 0; i < 2 * degree; i++) {
            buffer.putLong(node.children[i]);
        }

        file.seek(node.offset);
        file.write(buffer.array());
    }

    /**
     * Reads and deserializes a node from the specified byte offset on disk.
     *
     * @param offset byte offset of the node in the backing file
     * @return the reconstructed BTreeNode
     * @throws IOException if reading from disk fails
     */
    public BTreeNode diskRead(long offset) throws IOException {
        if (root != null && root.offset == offset) {
            return root;
        }

        byte[] bytes = new byte[nodeByteSize];
        file.seek(offset);
        file.readFully(bytes);

        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        BTreeNode node = new BTreeNode(buffer.getLong(), buffer.get() == 1);
        node.numKeys = buffer.getInt();

        for (int i = 0; i < 2 * degree - 1; i++) {
            StringBuilder sb = new StringBuilder(MAX_KEY_LENGTH);
            boolean terminated = false;
            for (int c = 0; c < MAX_KEY_LENGTH; c++) {
                char ch = buffer.getChar();
                if (ch == '\0') {
                    terminated = true;
                } else if (!terminated) {
                    sb.append(ch);
                }
            }
            long count = buffer.getLong();
            if (i < node.numKeys) {
                node.keys[i] = new TreeObject(sb.toString(), count);
            }
        }

        for (int i = 0; i < 2 * degree; i++) {
            node.children[i] = buffer.getLong();
        }

        return node;
    }

    /**
     * Truncates a key to the maximum fixed disk length of 32 characters.
     *
     * @param key input key string
     * @return key truncated to at most 32 characters
     */
    private static String truncateKey(String key) {
        return key.length() > MAX_KEY_LENGTH ? key.substring(0, MAX_KEY_LENGTH) : key;
    }

    @Override
    public long getSize() {
        return size;
    }

    @Override
    public int getDegree() {
        return degree;
    }

    @Override
    public long getNumberOfNodes() {
        return numNodes;
    }

    @Override
    public int getHeight() {
        return height;
    }

    /**
     * Inserts a TreeObject into the B-Tree, or increments its count if the key already exists.
     *
     * @param obj the TreeObject to insert
     * @throws IOException if a disk read or write fails
     */
    @Override
    public void insert(TreeObject obj) throws IOException {
        if (obj == null || obj.getKey() == null) {
            throw new IllegalArgumentException("TreeObject and its key cannot be null.");
        }

        String key = truncateKey(obj.getKey());
        if (incrementIfExists(root, key)) {
            return;
        }

        TreeObject entry = new TreeObject(key, obj.getCount());

        if (root.numKeys == 2 * degree - 1) {
            BTreeNode oldRoot = root;
            BTreeNode newRoot = allocateNode(false);
            root = newRoot;
            rootOffset = newRoot.offset;
            newRoot.children[0] = oldRoot.offset;
            height++;

            splitChild(newRoot, 0, oldRoot);
            insertNonFull(newRoot, entry);
        } else {
            insertNonFull(root, entry);
        }

        writeMetadata();
    }

    /**
     * Searches the subtree at {@code node} for {@code key} and increments its count on disk if found.
     *
     * @param node current subtree root
     * @param key  key to locate
     * @return true if the key existed and was incremented; false otherwise
     * @throws IOException if reading or writing a node fails
     */
    private boolean incrementIfExists(BTreeNode node, String key) throws IOException {
        int i = 0;
        while (i < node.numKeys && key.compareTo(node.keys[i].getKey()) > 0) {
            i++;
        }

        if (i < node.numKeys && key.equals(node.keys[i].getKey())) {
            node.keys[i].incCount();
            diskWrite(node);
            return true;
        }

        if (node.isLeaf) {
            return false;
        }

        return incrementIfExists(diskRead(node.children[i]), key);
    }

    /**
     * Splits a full child node {@code y} at index {@code i} of parent {@code x} and promotes its median key.
     *
     * @param x parent node (guaranteed non-full)
     * @param i child index in {@code x}
     * @param y full child node to split
     * @throws IOException if writing updated nodes to disk fails
     */
    private void splitChild(BTreeNode x, int i, BTreeNode y) throws IOException {
        BTreeNode z = allocateNode(y.isLeaf);
        z.numKeys = degree - 1;

        for (int j = 0; j < degree - 1; j++) {
            z.keys[j] = y.keys[j + degree];
            y.keys[j + degree] = null;
        }

        if (!y.isLeaf) {
            for (int j = 0; j < degree; j++) {
                z.children[j] = y.children[j + degree];
                y.children[j + degree] = -1L;
            }
        }

        y.numKeys = degree - 1;

        for (int j = x.numKeys; j >= i + 1; j--) {
            x.children[j + 1] = x.children[j];
        }
        x.children[i + 1] = z.offset;

        for (int j = x.numKeys - 1; j >= i; j--) {
            x.keys[j + 1] = x.keys[j];
        }
        x.keys[i] = y.keys[degree - 1];
        y.keys[degree - 1] = null;
        x.numKeys++;

        diskWrite(y);
        diskWrite(z);
        diskWrite(x);
    }

    /**
     * Inserts a new, unique entry into a non-full node {@code x}.
     *
     * @param x     non-full node
     * @param entry new TreeObject to insert
     * @throws IOException if reading or writing a node fails
     */
    private void insertNonFull(BTreeNode x, TreeObject entry) throws IOException {
        String key = entry.getKey();
        int i = x.numKeys - 1;

        if (x.isLeaf) {
            while (i >= 0 && key.compareTo(x.keys[i].getKey()) < 0) {
                x.keys[i + 1] = x.keys[i];
                i--;
            }
            x.keys[i + 1] = entry;
            x.numKeys++;
            size++;
            diskWrite(x);
        } else {
            while (i >= 0 && key.compareTo(x.keys[i].getKey()) < 0) {
                i--;
            }
            i++;

            BTreeNode child = diskRead(x.children[i]);
            if (child.numKeys == 2 * degree - 1) {
                splitChild(x, i, child);
                if (key.compareTo(x.keys[i].getKey()) > 0) {
                    i++;
                }
                child = diskRead(x.children[i]);
            }
            insertNonFull(child, entry);
        }
    }

    /**
     * Returns all keys stored in the B-Tree in ascending sorted order.
     *
     * @return sorted array of keys
     * @throws IOException if reading nodes from disk fails
     */
    public String[] getSortedKeyArray() throws IOException {
        String[] result = new String[(int) size];
        if (root != null && size > 0) {
            inOrderFill(root, result, 0);
        }
        return result;
    }

    /**
     * Performs an in-order traversal to populate {@code result} with sorted keys.
     *
     * @param node   current node
     * @param result destination array
     * @param index  next write index in {@code result}
     * @return updated write index after visiting the subtree
     * @throws IOException if reading child nodes from disk fails
     */
    private int inOrderFill(BTreeNode node, String[] result, int index) throws IOException {
        for (int i = 0; i < node.numKeys; i++) {
            if (!node.isLeaf && node.children[i] != -1L) {
                index = inOrderFill(diskRead(node.children[i]), result, index);
            }
            result[index++] = node.keys[i].getKey();
        }
        if (!node.isLeaf && node.children[node.numKeys] != -1L) {
            index = inOrderFill(diskRead(node.children[node.numKeys]), result, index);
        }
        return index;
    }

    /**
     * Searches the B-Tree for the given key.
     *
     * @param key the key to look up
     * @return matching TreeObject, or null if not found
     * @throws IOException if reading nodes from disk fails
     */
    @Override
    public TreeObject search(String key) throws IOException {
        if (key == null || root == null) {
            return null;
        }
        return searchNode(root, truncateKey(key));
    }

    /**
     * Recursively searches the subtree rooted at {@code node} for {@code key}.
     *
     * @param node current node
     * @param key  truncated key to find
     * @return matching TreeObject, or null if absent
     * @throws IOException if reading a child node fails
     */
    private TreeObject searchNode(BTreeNode node, String key) throws IOException {
        int i = 0;
        while (i < node.numKeys && key.compareTo(node.keys[i].getKey()) > 0) {
            i++;
        }

        if (i < node.numKeys && key.equals(node.keys[i].getKey())) {
            return node.keys[i];
        }

        if (node.isLeaf) {
            return null;
        }

        return searchNode(diskRead(node.children[i]), key);
    }

    /**
     * Writes all entries in the B-Tree to {@code out} in sorted in-order sequence.
     *
     * @param out destination PrintWriter
     * @throws IOException if reading nodes from disk fails
     */
    @Override
    public void dumpToFile(PrintWriter out) throws IOException {
        if (root != null && out != null) {
            inOrderDump(root, out);
            out.flush();
        }
    }

    /**
     * Recursively prints subtree entries in ascending key order.
     *
     * @param node current node
     * @param out  destination PrintWriter
     * @throws IOException if reading a child node fails
     */
    private void inOrderDump(BTreeNode node, PrintWriter out) throws IOException {
        for (int i = 0; i < node.numKeys; i++) {
            if (!node.isLeaf && node.children[i] != -1L) {
                inOrderDump(diskRead(node.children[i]), out);
            }
            out.println(node.keys[i].toString());
        }
        if (!node.isLeaf && node.children[node.numKeys] != -1L) {
            inOrderDump(diskRead(node.children[node.numKeys]), out);
        }
    }

    /**
     * Exports all B-Tree entries in sorted order into a SQLite table, replacing it if it exists.
     *
     * @param dbName    path to the SQLite database file
     * @param tableName target table name (hyphens are stripped)
     * @throws IOException if a disk read or SQLite operation fails
     */
    @Override
    public void dumpToDatabase(String dbName, String tableName) throws IOException {
        if (dbName == null || dbName.isEmpty() || tableName == null || tableName.isEmpty()) {
            throw new IllegalArgumentException("Database name and table name cannot be null or empty.");
        }

        String sanitizedTable = tableName.replace("-", "");
        String url = "jdbc:sqlite:" + dbName;

        try (Connection conn = DriverManager.getConnection(url);
             Statement stmt = conn.createStatement()) {
            conn.setAutoCommit(false);
            stmt.executeUpdate("DROP TABLE IF EXISTS " + sanitizedTable);
            stmt.executeUpdate("CREATE TABLE " + sanitizedTable + " (key TEXT PRIMARY KEY, frequency INTEGER)");

            String insertSql = "INSERT INTO " + sanitizedTable + " (key, frequency) VALUES (?, ?)";
            try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
                if (root != null && size > 0) {
                    inOrderInsertDatabase(root, pstmt);
                }
                pstmt.executeBatch();
            }

            conn.commit();
        } catch (SQLException e) {
            throw new IOException("Failed to dump B-Tree to database: " + e.getMessage(), e);
        }
    }

    /**
     * Recursively queues in-order key-frequency pairs onto a batched SQL insert statement.
     *
     * @param node  current node
     * @param pstmt prepared INSERT statement
     * @throws IOException  if reading a child node fails
     * @throws SQLException if batching parameters fails
     */
    private void inOrderInsertDatabase(BTreeNode node, PreparedStatement pstmt) throws IOException, SQLException {
        for (int i = 0; i < node.numKeys; i++) {
            if (!node.isLeaf && node.children[i] != -1L) {
                inOrderInsertDatabase(diskRead(node.children[i]), pstmt);
            }
            pstmt.setString(1, node.keys[i].getKey());
            pstmt.setLong(2, node.keys[i].getCount());
            pstmt.addBatch();
        }
        if (!node.isLeaf && node.children[node.numKeys] != -1L) {
            inOrderInsertDatabase(diskRead(node.children[node.numKeys]), pstmt);
        }
    }

    /**
     * Deletion is not supported in this B-Tree implementation.
     *
     * @param key key to delete
     */
    @Override
    public void delete(String key) {
        
    }
}