### Team Name
Team 03

## Team Members

| Last Name | First Name | GitHub User Name |
|-----------|------------|------------------|
| Norouzi   | Adel       | adelnorouzi      |
| Jizan     | Arshia     | ArshiaJizan      |
| Marmara   | Halil      | halilmarmara     |


## How to Build and Run

From the project root directory, run the following commands in order.

### Build the project and run unit tests

```bash
./gradlew clean test createJarSSHCreateBTree createJarSSHSearchBTree createJarSSHSearchDatabase
```

### Create output directories

```bash
mkdir -p output/btrees output/dump-files output/btree-search output/db-search
```

### Create B-trees and check dump files

```bash
bash create-btrees.sh
bash check-dump-files.sh
```

### Run B-tree and database searches

```bash
bash search-btrees.sh
bash check-btree-search.sh
bash search-db.sh
bash check-db-search.sh
```

### Clean generated files

```bash
rm -rf output/ diff.log && git checkout -- results/
```


# Test Results


**How many of the dumpfiles matched (using the check-dump-files.sh script)?**
* All **9 / 9** dump files matched (`accepted-ip`, `accepted-time`, `invalid-ip`, `invalid-time`, `failed-ip`, `failed-time`, `reverseaddress-ip`, `reverseaddress-time`, and `user-ip`).

**How many of the btree query files results matched (using the check-btree-search.sh script)?**

* All 18 / 18 B-Tree query results matched (9 / 9 full key query files and 9 / 9 top-25 frequency query files).

**How many of the database query files results matched (using the check-db-search.sh script)?**
* All 9 / 9 SQLite database query results matched.

### Execution Timing Comparison (AWS EC2 `t2.micro`)

| Data Source | B-Tree Search (`real`) | SQLite DB Search (`real`) |
|---|---|---|
| `accepted-ip` | 0.067s | 0.396s |
| `accepted-time` | 0.082s | 0.399s |
| `invalid-ip` | 0.125s | 0.391s |
| `invalid-time` | 0.142s | 0.400s |
| `failed-ip` | 0.151s | 0.396s |
| `failed-time` | 0.160s | 0.384s |
| `reverseaddress-ip` | 0.096s | 0.390s |
| `reverseaddress-time` | 0.163s | 0.379s |
| `user-ip` | 0.241s | 0.388s |

# AWS Notes
<img width="984" height="701" alt="AWS-project" src="https://github.com/user-attachments/assets/d3b06c1c-f313-43f4-b794-8e0734233448" />

Running our code on an AWS EC2  instance demonstrated how disk-backed data structures perform in a real cloud Linux environment compared to local development machines. After launching the instance, connecting via SSH, installing Java/Maven, and cloning our repository, which was much easier this time around given the experience we had then we built the JAR files and executed the full B-Tree creation, dump verification, and search benchmark scripts.

# Reflection

## AI Usage
* **Tools Used:** Gemini / github copiliot (LLM coding and debugging assistants).
* **How They Were Used:** We used AI tools to clarify edge cases in B-Tree node splitting, debug RandomAccessFile byte-offset calculations during disk serialization, troubleshoot shell script directory paths on AWS EC2, and format our documentation. Also used for double checking methods to make sure everything that was needed was implemented.

* **Benefits:** Sped up diagnosing subtle off-by-one errors in binary file offsets and helped verify our understanding of B-Tree degree capacity.

* **Challenges:** AI suggestions occasionally assumed in-memory tree references rather than disk-based so we had to carefully verify every suggested snippet against our project's BTreeNode disk read/write specifications and unit tests.

## Reflection (Team member name: Adel Norouzi)

* **What I learned:** Working on this project taught me how to implement a disk-based B-Tree from scratch and see firsthand why databases use B-Trees for fast indexing. Running our benchmarks on AWS EC2 was also great hands-on experience with Linux servers, SSH, and measuring real-world execution times against SQLite.

* **What I found challenging:** Keeping track of byte offsets when reading and writing nodes to disk—especially during full-node splits was definitely the hardest part to get right. I also ran into a snag on AWS when the B-Tree search script failed because the output/btrees directory hadn't been created yet.

* **How I overcame those challenges:** Using JUnit tests with small tree degrees and comparing our dump files helped me track down and fix the serialization bugs. For AWS, reading through the shell scripts to see where the tree files were expected made it easy to create the right directory, re-run the suite, and pass every test.


## Reflection (Team member name: Arshia Jizan)
* **What I learned:** I learned how to connect Java applications to an embedded SQLite database using JDBC to query, sort, and limit large sets of key-frequency data efficiently. I also gained a deeper understanding of how disk-based B-Trees calculate optimal node degrees around 4096-byte disk blocks and how separate CLI tools fit together into a larger data pipeline.

* **What I found challenging:** Testing `SSHSearchDatabase` early in the project before the B-Tree log ingestion pipeline was finished made it tricky to verify query sorting, tie-breaking, and table-name formatting against real data.

* **How I overcame those challenges:** I built a standalone `CreateTestDatabase` helper populated with sample SSH key-frequency rows and intentional frequency ties, allowing me to verify the SQL ordering (`ORDER BY frequency DESC, key ASC`) and compare the formatted output directly against the provided reference files.



## Reflection (Team member name: Halil Marmara)
* **What I learned:** *I learned how to build robust command-line argument parsers (SSHSearchBtreeArguments and SSHCreateBTreeArguments) that validate file paths, degree bounds, and cache flags before executing core logic. I also gained a solid understanding of 0-based B-Tree insertion, handling duplicate keys by incrementing frequencies, and querying persisted binary B-Tree files in read-only mode via SSHSearchBtree.*
* **What I found challenging:** *Ensuring that SSHSearchBtree formatted its query outputs identically to the expected specifications of the check-btree-search.sh integration script—while also gracefully handling edge cases like missing keys, empty query files, and proper RandomAccessFile cleanup—was particularly tricky. Additionally, catching every invalid CLI flag combination (such as enabling --cache without providing a valid --cache-size) required careful edge-case planning*
* **How I overcame those challenges:** *Discussing the issues with my teammates and brainstorming different approaches together helped me clarify the exact edge cases and figure out the cleanest way to structure the solutions. After aligning on the approach with my group, I wrote targeted unit tests (BTreeTest) to verify the 0-based splitting logic and iteratively ran check-btree-search.sh against empty files and invalid CLI inputs until every acceptance criterion passed*

# Additional Notes
(Team Member: Halil)
Since this project format and workflow were a bit unfamiliar to me at first, having teammates who clearly organized the task distribution and made it easy to see exactly what I needed to work on was a huge help. Whenever I got stuck on a bug or an implementation detail, they were always willing to jump in and support me. Working with such an organized and collaborative group made the whole experience much smoother, and I really appreciate all of their help and hard work throughout the project
