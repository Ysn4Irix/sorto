package com.sorto.app.core.scanner

import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.ScanEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

data class DuplicateAnalysisResult(
    val entries: List<ScanEntry>,
    val groups: List<DuplicateGroup>,
)

object DuplicateHasher {

    private const val PARTIAL_SAMPLE_BYTES = 16 * 1024
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    private data class PartialFingerprint(
        val entry: ScanEntry,
        val digestHex: String,
        val isFullSha256: Boolean,
    )

    suspend fun analyze(
        entries: List<ScanEntry>,
        onProgress: suspend (processed: Int, total: Int) -> Unit = { _, _ -> },
        openStream: suspend (ScanEntry) -> InputStream,
    ): DuplicateAnalysisResult = withContext(Dispatchers.IO) {
        val bySize = entries.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }
        val candidates = bySize.values.filter { it.size >= 2 }.flatten()
        if (candidates.isEmpty()) {
            return@withContext DuplicateAnalysisResult(entries = entries, groups = emptyList())
        }

        val progressMutex = Mutex()
        val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val partialResults = arrayOfNulls<PartialFingerprint>(candidates.size)
        runWorkerPool(
            itemCount = candidates.size,
            workerCount = minOf(workerCount, candidates.size),
        ) { worker ->
            val indexCounter = worker.nextIndex
            val completedCounter = worker.completedCount
            while (true) {
                coroutineContext.ensureActive()
                val idx = indexCounter.getAndIncrement()
                if (idx >= candidates.size) break
                val entry = candidates[idx]
                val isSmallFile = entry.sizeBytes <= PARTIAL_SAMPLE_BYTES * 2L
                val digestHex = runCatching {
                    openStream(entry).use { stream ->
                        worker.computePartialOrFull(stream, entry.sizeBytes)
                    }
                }.getOrNull()
                if (digestHex != null) {
                    partialResults[idx] = PartialFingerprint(
                        entry = entry,
                        digestHex = digestHex,
                        isFullSha256 = isSmallFile,
                    )
                }
                val done = completedCounter.incrementAndGet()
                if (done % 25 == 0 || done == candidates.size) {
                    progressMutex.withLock { onProgress(done, candidates.size) }
                }
            }
        }

        val partialBuckets = HashMap<String, MutableList<PartialFingerprint>>()
        for (sample in partialResults) {
            if (sample != null) {
                partialBuckets.getOrPut("${sample.entry.sizeBytes}:${sample.digestHex}") {
                    mutableListOf()
                }.add(sample)
            }
        }

        val fullHashBuckets = HashMap<String, MutableList<ScanEntry>>()
        val hashByEntryId = HashMap<String, String>()
        val fullCandidates = ArrayList<ScanEntry>()

        for (bucket in partialBuckets.values) {
            if (bucket.size < 2) continue
            // Small files (<= 32 KB) were already hashed in full during the partial pass.
            if (bucket.first().isFullSha256) {
                val sha256 = bucket.first().digestHex
                val targetList = fullHashBuckets.getOrPut(sha256) { ArrayList(bucket.size) }
                for (sample in bucket) {
                    hashByEntryId[sample.entry.id] = sha256
                    targetList += sample.entry
                }
            } else {
                for (sample in bucket) {
                    fullCandidates += sample.entry
                }
            }
        }

        if (fullCandidates.isNotEmpty()) {
            val fullHashes = arrayOfNulls<String>(fullCandidates.size)
            val totalWork = candidates.size + fullCandidates.size
            runWorkerPool(
                itemCount = fullCandidates.size,
                workerCount = minOf(workerCount, fullCandidates.size),
            ) { worker ->
                val indexCounter = worker.nextIndex
                val completedCounter = worker.completedCount
                while (true) {
                    coroutineContext.ensureActive()
                    val idx = indexCounter.getAndIncrement()
                    if (idx >= fullCandidates.size) break
                    val entry = fullCandidates[idx]
                    fullHashes[idx] = runCatching {
                        openStream(entry).use { stream -> worker.computeFullSha256(stream) }
                    }.getOrNull()
                    val done = completedCounter.incrementAndGet()
                    if (done % 15 == 0 || done == fullCandidates.size) {
                        progressMutex.withLock {
                            onProgress(candidates.size + done, totalWork)
                        }
                    }
                }
            }

            for (i in fullCandidates.indices) {
                val sha256 = fullHashes[i] ?: continue
                val entry = fullCandidates[i]
                hashByEntryId[entry.id] = sha256
                fullHashBuckets.getOrPut(sha256) { mutableListOf() }.add(entry)
            }
        }

        val groups = ArrayList<DuplicateGroup>()
        val groupByEntryId = HashMap<String, String>()
        val primaryIds = HashSet<String>()

        for ((sha256, cluster) in fullHashBuckets) {
            if (cluster.size < 2) continue
            // Keep oldest non-Sent file as primary so outgoing Sent/ copies are staged first.
            val sorted = cluster.sortedWith(
                compareBy<ScanEntry> { it.isSent }
                    .thenBy { it.lastModifiedMillis }
                    .thenBy { it.relativePath.length }
            )
            val primary = sorted.first()
            val duplicates = sorted.drop(1)
            val groupId = sha256.take(12)
            primaryIds += primary.id
            sorted.forEach { groupByEntryId[it.id] = groupId }
            groups += DuplicateGroup(
                groupId = groupId,
                sha256 = sha256,
                sizeBytes = primary.sizeBytes,
                primary = primary,
                duplicates = duplicates,
            )
        }

        val updatedEntries = entries.map { entry ->
            val groupId = groupByEntryId[entry.id]
            val sha = hashByEntryId[entry.id]
            if (groupId != null) {
                entry.copy(
                    sha256 = sha,
                    duplicateGroupId = groupId,
                    isPrimaryCopy = entry.id in primaryIds,
                )
            } else {
                entry.copy(sha256 = sha)
            }
        }

        DuplicateAnalysisResult(
            entries = updatedEntries,
            groups = groups.sortedByDescending { it.reclaimableBytes },
        )
    }

    private suspend fun runWorkerPool(
        itemCount: Int,
        workerCount: Int,
        work: suspend HashWorker.(HashWorker) -> Unit,
    ) = coroutineScope {
        if (itemCount == 0) return@coroutineScope
        val nextIndex = AtomicInteger(0)
        val completedCount = AtomicInteger(0)
        repeat(workerCount) {
            launch {
                val worker = HashWorker(nextIndex, completedCount)
                worker.work(worker)
            }
        }
    }

    private class HashWorker(
        val nextIndex: AtomicInteger,
        val completedCount: AtomicInteger,
    ) {
        private val digest = MessageDigest.getInstance("SHA-256")
        private val ioBuffer = ByteArray(STREAM_BUFFER_BYTES)
        private val headBuffer = ByteArray(PARTIAL_SAMPLE_BYTES)
        private val tailBuffer = ByteArray(PARTIAL_SAMPLE_BYTES)
        private val hexChars = CharArray(64)

        fun computePartialOrFull(stream: InputStream, sizeBytes: Long): String {
            if (sizeBytes <= PARTIAL_SAMPLE_BYTES * 2L) {
                return computeFullSha256(stream)
            }
            digest.reset()
            val headRead = readFully(stream, headBuffer)
            digest.update(headBuffer, 0, headRead)

            val remainingToTail = sizeBytes - headRead - PARTIAL_SAMPLE_BYTES
            if (remainingToTail > 0) {
                skipFully(stream, remainingToTail)
            }
            val tailRead = readFully(stream, tailBuffer)
            digest.update(tailBuffer, 0, tailRead)
            return encodeHex(digest.digest())
        }

        fun computeFullSha256(stream: InputStream): String {
            digest.reset()
            while (true) {
                val read = stream.read(ioBuffer)
                if (read <= 0) break
                digest.update(ioBuffer, 0, read)
            }
            return encodeHex(digest.digest())
        }

        private fun readFully(stream: InputStream, buffer: ByteArray): Int {
            var total = 0
            while (total < buffer.size) {
                val count = stream.read(buffer, total, buffer.size - total)
                if (count <= 0) break
                total += count
            }
            return total
        }

        private fun skipFully(stream: InputStream, bytesToSkip: Long) {
            var remaining = bytesToSkip
            while (remaining > 0) {
                val skipped = stream.skip(remaining)
                if (skipped > 0) {
                    remaining -= skipped
                } else {
                    val read = stream.read(ioBuffer, 0, minOf(ioBuffer.size.toLong(), remaining).toInt())
                    if (read <= 0) break
                    remaining -= read
                }
            }
        }

        private fun encodeHex(bytes: ByteArray): String {
            val digits = HEX_CHARS
            for (i in bytes.indices) {
                val value = bytes[i].toInt() and 0xFF
                hexChars[i * 2] = digits[value ushr 4]
                hexChars[i * 2 + 1] = digits[value and 0x0F]
            }
            return String(hexChars, 0, bytes.size * 2)
        }
    }
}
