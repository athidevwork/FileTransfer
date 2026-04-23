# Integration Test Setup: Bank Priority File Transfer

This project includes integration tests to verify that files for multiple banks are transferred correctly based on priority settings. Here is a simple explanation of how the test is set up and what it checks:

## What the Test Does
- **Simulates 10 banks**: The test creates 10 different banks, each with its own source and destination folders.
- **Creates configurations**: For each bank, the test sets up several file transfer rules (called "route configs") with different priorities and file patterns.
- **Places files**: For each rule, a test file is created in the bank's source folder.
- **Runs the file watcher**: The system's file watcher is started, which should move files from the source to the destination folder according to the rules and priorities.
- **Checks results**: The test checks that all expected files have been moved to the correct destination folders for each bank.

## Step-by-Step Breakdown
1. **Clean Up**: The test clears any old data from the database and deletes old files from the test folders.
2. **Create Banks**: It creates 10 bank entries in the database, named BANK1 to BANK10.
3. **Set Up Rules**: For each bank, it creates 3 file transfer rules (for files like `file_1.txt`, `file_2.txt`, `file_3.txt`) with different priorities.
4. **Create Test Files**: For each rule, a file is placed in the bank's source folder with some sample content.
5. **Start the Watcher**: The file watcher service is started, which should process and move the files.
6. **Wait and Verify**: After a short wait, the test checks that all files have been moved to the correct destination folders.

## How Rules and Priorities Work

Each bank has several file transfer rules (called "route configs"). Each rule specifies:
- Which folder to watch for files (source directory)
- Which files to look for (file pattern, e.g., `file_1.txt`)
- Where to move the files (destination directory)
- The **priority** of the rule (lower number or higher priority label means it is processed first)

### Example Priority Order
- A rule with priority `1` (or `P1_CRITICAL`) will be processed before a rule with priority `2` (or `P2_HIGH`), and so on.
- For example, if BANK1 has these rules:
    - `file_1.txt` with priority `1` (highest)
    - `file_2.txt` with priority `2`
    - `file_3.txt` with priority `3` (lowest)
  Then `file_1.txt` will be moved first, followed by `file_2.txt`, and finally `file_3.txt`.
- This ensures that the most important files are always processed before less important ones.

## Capturing an Audit Log

To track what happens during a test run, you can add an audit log table to the database. Each time a file is moved, a record is inserted into this table.

### Example Table: `file_transfer_audit`
| id (UUID) | bank_code | file_name     | action      | timestamp           |
|-----------|-----------|--------------|-------------|---------------------|
| ...       | BANK1     | file_1.txt   | MOVED       | 2026-04-13 10:00:01 |
| ...       | BANK2     | file_1.txt   | MOVED       | 2026-04-13 10:00:02 |
| ...       | BANK1     | file_2.txt   | MOVED       | 2026-04-13 10:00:03 |

- This log lets you see the exact order in which files were processed and moved.
- You can query this table to verify that high-priority files were handled before lower-priority ones.

### How to Implement
1. **Create the table** in your database (see below for SQL):

    ```sql
    CREATE TABLE file_transfer_audit (
        id UUID PRIMARY KEY,
        bank_code VARCHAR(20),
        file_name VARCHAR(255),
        action VARCHAR(20),
        timestamp TIMESTAMP
    );
    ```
2. **Update your file transfer code** to insert a row into this table each time a file is moved.
3. **Check the audit log** after a test run to confirm the order and details of file transfers.

## Why This Matters
- **Automated Testing**: This setup ensures that the file transfer logic works for multiple banks and different priorities, just like it would in a real system.
- **Easy to Extend**: You can add more banks, rules, or file types by updating the test code.
- **Confidence**: Passing tests mean the system is working as expected for the most important file transfer scenarios.

## How to Run the Test
1. Make sure you have Java and Maven installed.
2. Run the following command in the project root:

    ./mvnw clean verify

3. The test results will be shown in the terminal. All tests should pass if the setup is correct.

---

This README is meant to help beginners understand how the integration test for bank file transfers is structured and what it checks. If you have questions, check the test file or ask for more details!