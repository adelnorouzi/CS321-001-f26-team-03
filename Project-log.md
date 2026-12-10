### Project Log
## Team 3

`(Adel Norouzi)`
`(Halil Marmara)`
`(Arshia Jizan)`


# Sprint 1 (November 12th, Thursday 2026 - November 20th, Friday 2026)
1. Closes #4 commit f4e19a3 `(Adel Norouzi)`
2. Closes #5 commit 4a71d86 & d5ceed4 `(Halil Marmara)`
3. Closes #6 commit f249bcb `(Arshia Jizan)`


# Sprint 2 (November 21st, 2026 - December 2nd, 2026)
4. Closes #9 commit 50c7975 `(Adel Norouzi)`
5. Closes #10 commit 28fa0ff `(Halil Marmara)`
6. Closes #11 commit 8b78fce `(Arshia Jizan)`


### How to Build and Test (Checkpoint 2)

#### 1. Build and Run Unit Tests
Compile the project and execute all 16 JUnit tests in `BTreeTest`:
```bash
./gradlew build

2. End-to-End B-Tree Creation, Dump, and SQLite Export
SQLITE_JAR=$(find ~/.gradle -name "sqlite-jdbc-*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" 2>/dev/null | head -n 1)

java -cp "build/libs/CS321_Cybersecurity-1.0.jar:$SQLITE_JAR" cs321.create.SSHCreateBTree \
  --cache=0 --degree=0 --sshFile=SSH_log.txt --type=accepted-time --database=yes --debug=1


3. Query the Generated SQLite Database
java -cp "build/libs/CS321_Cybersecurity-1.0.jar:$SQLITE_JAR" cs321.search.SSHSearchDatabase \
  --database=SSHLogDB.db --type=accepted-time --top-frequency=25
```



# Sprint 3 

8. closes #23 commit 2e1a611 `(Arshia Jizan)`
9. closes #22 commit b8988c0 `(Adel Norouzi)`
10. closes #24 commit 602571e `(Arshia Jizan)`
11. closes #25 commit 71eed60 `(Adel Norouzi)`
12. closes #12 commit 9c20ce0 `(Halil Marmara)`
13. closes #13 commit 9d17ac2 `(Halil Marmara)`






