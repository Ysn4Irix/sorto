# Indexing and Queueing Performance Plan

## Goal
Eliminate multi-minute indexing stalls and UI-thread queueing hangs when scanning and organizing large WhatsApp media directories (`SAF` and direct storage).

## Root Causes Identified
1. **SAF per-file IPC storm (`SafStorageEngine`):** `DocumentFile.listFiles()` followed by per-child property getters issues ~7 separate Binder IPC `ContentResolver.query` calls per file.
2. **Batch SAF destination rescans (`SafStorageEngine` + `OperationExecutor`):** `ensureSubDirectories` and `resolveCollisionFreeDocName` re-query destination directories on every file move (`O(N^2)` IPCs).
3. **Sequential & redundant duplicate hashing (`DuplicateHasher` + `DirectoryScanner`):** Single-threaded hashing, re-opening and double-hashing `<= 32 KB` files after partial fingerprinting already read them in full, per-file byte-array/hex-formatter churn, and no progress callbacks during hashing.
4. **Quadratic queueing UI filter & main-thread plan builds (`OrganizeScreen`, `SortoViewModel`, `OverviewScreen`, `RuleEngine`):** Nested `filtered.any` inside `OrganizeScreen` (`O(N^2)` on Diff/Queue view), `RuleEngine.buildPlan` and Binder/storage checks running on `Dispatchers.Main` on every Flow emission, repeated `DateTimeFormatter` work, multi-pass `OverviewScreen` stats, and unchunked SQLite `IN (:ids)` deletes (>999 items).

## Scope of Changes
1. Replace `DocumentFile` traversal in `SafStorageEngine` with batched `DocumentsContract.buildChildDocumentsUriUsingTree` queries, skip ignored directories in `MediaStore` fallback, and add coroutine-scoped `withBatchCache` for destination folder/name caching.
2. Make `CategoryClassifier.classify` allocation-light and trim hot-path work in `DirectFileStorageEngine`.
3. Parallelize `DuplicateHasher.analyze` with a bounded worker pool, reuse buffers/digest/hex arrays per worker, skip Pass 2 for `<= 32 KB` files already full-hashed in Pass 1, and report stage/count progress through `DirectoryScanner` + `values/strings.xml`.
4. Cache month labels and folder name sets in `RuleEngine.buildPlan`, move `SortoViewModel` repository transforms off `Dispatchers.Main` while avoiding redundant plan rebuilds, memoize `OverviewScreen` and `OrganizeScreen` (`O(N)` diff filter), and add Room indexes (`MIGRATION_1_2`) + chunked `deleteByIdsBatched` + batch trash lookup in `OperationExecutor`.
5. Add unit/Robolectric tests for SAF batch child querying, duplicate hasher progress & small-file skip, `RuleEngine` scaling/edge cases, `ScanEntryDao` >1,000 ID chunked deletion, and verify all Gradle checks + `checklist.py --skip-runtime`.
