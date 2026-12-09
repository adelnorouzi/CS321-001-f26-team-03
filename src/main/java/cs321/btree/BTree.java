package cs321.btree;

import cs321.cache.Cache;
import java.io.Closeable;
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
 * Disk-based B-Tree storing SSH keys and their occurrence frequencies,
 * with optional LinkedHashMap-backed LRU node caching.
 */
public class BTree implements BTreeInterface, Closeable {

    private static final int DEFAULT_DEGREE = 2;
    private static final int MAX_KEY_LENGTH = 32;
    private static final int METADATA_SIZE = Long.BYTES + Integer.BYTES + Long.BYTES + Long.BYTES + Integer.BYTES; // 32 bytes
    private static final int NODE_HEADER_SIZE = Long.BYTES + Byte.BYTES + Integer.BYTES; // 13 bytes

    private RandomAccessFile file;
    private final int degree;
    private final int nodeByteSize;
    private final Cache<Long, BTreeNode> nodeCache;

    private long rootOffset;
    private long size;
    private long numNodes;
    private int height;
    private BTreeNode root;

    private class BTreeNode {
        long offset;
        boolean isLeaf;
        int numKeys;
        TreeObject[] keys;
        long[] children;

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

    public BTree(String fileName) throws BTreeException {
        this(DEFAULT_DEGREE, fileName, false, 0);
    }

    public BTree(int degree, String fileName) throws BTreeException {
        this(degree, fileName, false, 0);
    }

    public BTree(int degree, String fileName, boolean useCache, int cacheSize) throws BTreeException {
        if (fileName == null || fileName.isEmpty()) {
            throw new BTreeException("BTree file name cannot be null or empty.");
        }
        if (degree < 2) {
            throw new BTreeException("BTree degree must be at least 2.");
        }

        this.degree = degree;
        this.nodeByteSize = NODE_HEADER_SIZE + (2 * degree - 1) * TreeObject.BYTES + (2 * degree) * Long.BYTES;
        this.nodeCache = (useCache && cacheSize > 0) ? new Cache<Long, BTreeNode>(cacheSize) : null;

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

    public BTree(String fileName, boolean readOnly) throws BTreeException {
        this(fileName, readOnly, false, 0);
    }

    public BTree(String fileName, boolean readOnly, boolean useCache, int cacheSize) throws BTreeException {
        if (!readOnly) {
            throw new BTreeException("Use BTree(degree, fileName) to create a new B-Tree.");
        }
        if (fileName == null || fileName.isEmpty()) {
            throw new BTreeException("BTree file name cannot be null or empty.");
        }

        this.nodeCache = (useCache && cacheSize > 0) ? new Cache<Long, BTreeNode>(cacheSize) : null;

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
            this.root = null;
            this.root = diskRead(this.rootOffset);
        } catch (IOException e) {
            throw new BTreeException("Failed to open existing BTree file: " + e.getMessage());
        }
    }

    @Override
    public void close() throws IOException {
        if (this.file != null) {
            this.file.close();
        }
    }

    private BTreeNode allocateNode(boolean isLeaf) {
        long offset = METADATA_SIZE + numNodes * (long) nodeByteSize;
        numNodes++;
        return new BTreeNode(offset, isLeaf);
    }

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

    public void diskWrite(BTreeNode node) throws IOException {
        if (nodeCache != null) {
            nodeCache.put(node.offset, node);
        }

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

    public BTreeNode diskRead(long offset) throws IOException {
        if (root != null && root.offset == offset) {
            return root;
        }

        if (nodeCache != null) {
            BTreeNode cached = nodeCache.get(offset);
            if (cached != null) {
                return cached;
            }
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

        if (nodeCache != null) {
            nodeCache.put(offset, node);
        }

        return node;
    }

    public String getCacheStats() {
        if (nodeCache == null) {
            return "Cache disabled";
        }
        return String.format("Cache stats: references=%d, hits=%d, misses=%d, hitRate=%.2f%%",
                nodeCache.getReferences(), nodeCache.getHits(), nodeCache.getMisses(), nodeCache.getHitRate());
    }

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

    public String[] getSortedKeyArray() throws IOException {
        String[] result = new String[(int) size];
        if (root != null && size > 0) {
            inOrderFill(root, result, 0);
        }
        return result;
    }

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

    @Override
    public TreeObject search(String key) throws IOException {
        if (key == null || root == null) {
            return null;
        }
        return searchNode(root, truncateKey(key));
    }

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

    @Override
    public void dumpToFile(PrintWriter out) throws IOException {
        if (root != null && out != null) {
            inOrderDump(root, out);
            out.flush();
        }
    }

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

    @Override
    public void delete(String key) {
    }
}
