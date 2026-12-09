package cs321.search;

import java.io.File;

import cs321.common.ParseArgumentException;
import cs321.common.ParseArgumentUtils;

/**
 * Encapsulates, parses, and validates command-line arguments for {@link SSHSearchBTree}.
 */
public class SSHSearchBTreeArguments {

    private final boolean useCache;
    private final int degree;
    private final String btreeFileName;
    private final String queryFileName;
    private final int topFrequency;
    private final int cacheSize;
    private final int debugLevel;

    /**
     * Constructs a new {@code SSHSearchBTreeArguments} instance with validated configuration values.
     *
     * @param useCache      whether caching is enabled
     * @param degree        B-Tree degree ({@code 0} for optimal disk block size, or {@code >= 2})
     * @param btreeFileName path to the serialized B-Tree binary file
     * @param queryFileName path to the file containing search keys
     * @param topFrequency  number of top frequent keys to display ({@code -1} if not specified)
     * @param cacheSize     maximum number of entries in the cache ({@code 0} if caching is disabled)
     * @param debugLevel    verbosity level for debugging ({@code 0} or {@code 1})
     */
    public SSHSearchBTreeArguments(boolean useCache, int degree, String btreeFileName,
                                   String queryFileName, int topFrequency, int cacheSize, int debugLevel) {
        this.useCache = useCache;
        this.degree = degree;
        this.btreeFileName = btreeFileName;
        this.queryFileName = queryFileName;
        this.topFrequency = topFrequency;
        this.cacheSize = cacheSize;
        this.debugLevel = debugLevel;
    }

    /**
     * Parses and validates CLI flags in any order:
     * {@code --cache=<0|1> --degree=<btree-degree> --btree-file=<btree-filename> --query-file=<query-filename> [--top-frequency=<10|25|50>] [--cache-size=<n>] [--debug=<0|1>]}
     *
     * @param args command-line arguments passed to the application
     * @return a populated {@code SSHSearchBTreeArguments} object
     * @throws ParseArgumentException if any required flag is missing, unknown, out of range, or inconsistent
     */
    public static SSHSearchBTreeArguments parseArguments(String[] args) throws ParseArgumentException {
        if (args == null || args.length == 0) {
            throw new ParseArgumentException("No arguments provided.");
        }

        Boolean useCache = null;
        Integer degree = null;
        String btreeFileName = null;
        String queryFileName = null;
        int topFrequency = -1;
        Integer cacheSize = null;
        int debugLevel = 0;

        for (String arg : args) {
            if (arg.startsWith("--cache=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--cache=".length()));
                ParseArgumentUtils.verifyRanges(val, 0, 1);
                useCache = (val == 1);
            } else if (arg.startsWith("--degree=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--degree=".length()));
                if (val != 0 && val < 2) {
                    throw new ParseArgumentException("Degree must be 0 (optimum) or >= 2.");
                }
                degree = val;
            } else if (arg.startsWith("--btree-file=")) {
                btreeFileName = arg.substring("--btree-file=".length()).trim();
                if (btreeFileName.isEmpty()) {
                    throw new ParseArgumentException("--btree-file cannot be empty.");
                }
            } else if (arg.startsWith("--query-file=")) {
                queryFileName = arg.substring("--query-file=".length()).trim();
                if (queryFileName.isEmpty()) {
                    throw new ParseArgumentException("--query-file cannot be empty.");
                }
            } else if (arg.startsWith("--top-frequency=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--top-frequency=".length()));
                if (val != 10 && val != 25 && val != 50) {
                    throw new ParseArgumentException("--top-frequency must be 10, 25, or 50.");
                }
                topFrequency = val;
            } else if (arg.startsWith("--cache-size=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--cache-size=".length()));
                ParseArgumentUtils.verifyRanges(val, 100, 10000);
                cacheSize = val;
            } else if (arg.startsWith("--debug=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--debug=".length()));
                ParseArgumentUtils.verifyRanges(val, 0, 1);
                debugLevel = val;
            } else {
                throw new ParseArgumentException("Unknown argument: " + arg);
            }
        }

        if (useCache == null || degree == null || btreeFileName == null || queryFileName == null) {
            throw new ParseArgumentException("Missing required argument(s).");
        }

        File btreeFile = new File(btreeFileName);
        if (!btreeFile.exists() || !btreeFile.isFile() || !btreeFile.canRead()) {
            throw new ParseArgumentException("BTree file does not exist or is not readable: " + btreeFileName);
        }

        File queryFile = new File(queryFileName);
        if (!queryFile.exists() || !queryFile.isFile() || !queryFile.canRead()) {
            throw new ParseArgumentException("Query file does not exist or is not readable: " + queryFileName);
        }

        if (useCache && cacheSize == null) {
            throw new ParseArgumentException("--cache-size is required when --cache=1.");
        }
        if (!useCache && cacheSize != null) {
            throw new ParseArgumentException("--cache-size cannot be set when --cache=0.");
        }

        int finalCacheSize = (cacheSize != null) ? cacheSize : 0;
        return new SSHSearchBTreeArguments(useCache, degree, btreeFileName, queryFileName, topFrequency, finalCacheSize, debugLevel);
    }

    public boolean isUseCache() {
        return useCache;
    }

    public int getDegree() {
        return degree;
    }

    public String getBtreeFileName() {
        return btreeFileName;
    }

    public String getQueryFileName() {
        return queryFileName;
    }

    public int getTopFrequency() {
        return topFrequency;
    }

    public int getCacheSize() {
        return cacheSize;
    }

    public int getDebugLevel() {
        return debugLevel;
    }

    @Override
    public String toString() {
        return "SSHSearchBTreeArguments{" +
                "useCache=" + useCache +
                ", degree=" + degree +
                ", btreeFileName='" + btreeFileName + '\'' +
                ", queryFileName='" + queryFileName + '\'' +
                ", topFrequency=" + topFrequency +
                ", cacheSize=" + cacheSize +
                ", debugLevel=" + debugLevel +
                '}';
    }
}