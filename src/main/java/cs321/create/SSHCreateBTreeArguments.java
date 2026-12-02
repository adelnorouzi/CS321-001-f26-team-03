package cs321.create;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import cs321.common.ParseArgumentException;
import cs321.common.ParseArgumentUtils;

/**
 * Encapsulates, parses, and validates command-line arguments for {@link SSHCreateBTree}.
 */
public class SSHCreateBTreeArguments {

    private static final Set<String> VALID_TYPES = new HashSet<>(Arrays.asList(
            "accepted-ip",
            "accepted-time",
            "invalid-ip",
            "invalid-time",
            "failed-ip",
            "failed-time",
            "reverseaddress-ip",
            "reverseaddress-time",
            "user-ip"
    ));

    private final boolean useCache;
    private final int degree;
    private final String SSHFileName;
    private final String treeType;
    private final int cacheSize;
    private final boolean useDatabase;
    private final int debugLevel;

    /**
     * Constructs a new {@code SSHCreateBTreeArguments} instance with validated configuration values.
     *
     * @param useCache    whether caching is enabled
     * @param degree      B-Tree degree ({@code 0} for optimal disk block size, or {@code >= 2})
     * @param SSHFileName path to the input SSH log file
     * @param treeType    type of SSH log entry to index
     * @param cacheSize   maximum number of entries in the cache ({@code 0} if caching is disabled)
     * @param useDatabase whether to export B-Tree data to a SQL database
     * @param debugLevel  verbosity level for debugging ({@code 0} or {@code 1})
     */
    public SSHCreateBTreeArguments(boolean useCache, int degree, String SSHFileName,
                                   String treeType, int cacheSize, boolean useDatabase, int debugLevel) {
        this.useCache = useCache;
        this.degree = degree;
        this.SSHFileName = SSHFileName;
        this.treeType = treeType;
        this.cacheSize = cacheSize;
        this.useDatabase = useDatabase;
        this.debugLevel = debugLevel;
    }

    /**
     * Parses and validates CLI flags in any order:
     * {@code --cache=<0|1> --degree=<btree-degree> --sshFile=<ssh-File> --type=<tree-type> [--cache-size=<n>] --database=<yes|no> [--debug=<0|1>]}
     *
     * @param args command-line arguments passed to the application
     * @return a populated {@code SSHCreateBTreeArguments} object
     * @throws ParseArgumentException if any required flag is missing, unknown, out of range, or inconsistent
     */
    public static SSHCreateBTreeArguments parseArguments(String[] args) throws ParseArgumentException {
        if (args == null || args.length == 0) {
            throw new ParseArgumentException("No arguments provided.");
        }

        Boolean useCache = null;
        Integer degree = null;
        String sshFileName = null;
        String treeType = null;
        Integer cacheSize = null;
        Boolean useDatabase = null;
        int debugLevel = 0;

        for (String arg : args) {
            if (arg.startsWith("--cache=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--cache=".length()));
                ParseArgumentUtils.verifyRanges(val, 0, 1);
                useCache = (val == 1);
            } else if (arg.startsWith("--degree=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--degree=".length()));
                // 0 indicates that the optimal degree should be calculated based on disk block size
                if (val != 0 && val < 2) {
                    throw new ParseArgumentException("Degree must be 0 (optimum) or >= 2.");
                }
                degree = val;
            } else if (arg.startsWith("--sshFile=")) {
                sshFileName = arg.substring("--sshFile=".length()).trim();
                if (sshFileName.isEmpty()) {
                    throw new ParseArgumentException("--sshFile cannot be empty.");
                }
            } else if (arg.startsWith("--type=")) {
                treeType = arg.substring("--type=".length()).trim();
                if (!VALID_TYPES.contains(treeType)) {
                    throw new ParseArgumentException("Invalid --type: " + treeType);
                }
            } else if (arg.startsWith("--cache-size=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--cache-size=".length()));
                ParseArgumentUtils.verifyRanges(val, 100, 10000);
                cacheSize = val;
            } else if (arg.startsWith("--database=")) {
                String val = arg.substring("--database=".length()).trim().toLowerCase();
                if ("yes".equals(val)) {
                    useDatabase = true;
                } else if ("no".equals(val)) {
                    useDatabase = false;
                } else {
                    throw new ParseArgumentException("--database must be 'yes' or 'no'.");
                }
            } else if (arg.startsWith("--debug=")) {
                int val = ParseArgumentUtils.convertStringToInt(arg.substring("--debug=".length()));
                ParseArgumentUtils.verifyRanges(val, 0, 1);
                debugLevel = val;
            } else {
                throw new ParseArgumentException("Unknown argument: " + arg);
            }
        }

        if (useCache == null || degree == null || sshFileName == null || treeType == null || useDatabase == null) {
            throw new ParseArgumentException("Missing required argument(s).");
        }

        // Enforce consistency between --cache and --cache-size flags
        if (useCache && cacheSize == null) {
            throw new ParseArgumentException("--cache-size is required when --cache=1.");
        }
        if (!useCache && cacheSize != null) {
            throw new ParseArgumentException("--cache-size cannot be set when --cache=0.");
        }

        int finalCacheSize = (cacheSize != null) ? cacheSize : 0;
        return new SSHCreateBTreeArguments(useCache, degree, sshFileName, treeType, finalCacheSize, useDatabase, debugLevel);
    }

    public boolean isUseCache() {
        return useCache;
    }

    public int getDegree() {
        return degree;
    }

    public String getSSHFileName() {
        return SSHFileName;
    }

    public String getTreeType() {
        return treeType;
    }

    public int getCacheSize() {
        return cacheSize;
    }

    public boolean isUseDatabase() {
        return useDatabase;
    }

    public int getDebugLevel() {
        return debugLevel;
    }

    @Override
    public String toString() {
        return "SSHCreateBTreeArguments{" +
                "useCache=" + useCache +
                ", degree=" + degree +
                ", SSH_Log_File='" + SSHFileName + '\'' +
                ", TreeType=" + treeType +
                ", cacheSize=" + cacheSize +
                ", useDatabase=" + useDatabase +
                ", debugLevel=" + debugLevel +
                '}';
    }
}