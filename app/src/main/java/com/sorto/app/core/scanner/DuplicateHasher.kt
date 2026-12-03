package com.sorto.app.core.scanner

import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.ScanEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest

data class DuplicateAnalysisResult(
    val entries: List<ScanEntry>,
    val groups: List<DuplicateGroup>,
)

object DuplicateHasher {

    private const val PARTIAL_SAMPLE_BYTES = 16 * 1024

    suspend fun analyze(
        entries: List<ScanEntry>,
        openStream: suspend (ScanEntry) -> InputStream,
    ): DuplicateAnalysisResult = withContext(Dispatchers.IO) {
        val bySize = entries.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }
        val candidates = bySize.values.filter { it.size >= 2 }.flatten()
        if (candidates.isEmpty()) {
            return@withContext DuplicateAnalysisResult(entries = entries, groups = emptyList())
        }

        val partialBuckets = HashMap<String, MutableList<ScanEntry>>()
        for (entry in candidates) {
            currentCoroutineContext().ensureActive()
            val fingerprint = runCatching {
                openStream(entry).use { stream ->
                    computePartialFingerprint(stream, entry.sizeBytes)
                }
            }.getOrNull() ?: continue
            partialBuckets.getOrPut("${entry.sizeBytes}:$fingerprint") { mutableListOf() }.add(entry)
        }

        val fullHashBuckets = HashMap<String, MutableList<ScanEntry>>()
        val hashByEntryId = HashMap<String, String>()

        for (bucket in partialBuckets.values) {
            if (bucket.size < 2) continue
            for (entry in bucket) {
                currentCoroutineContext().ensureActive()
                val sha256 = runCatching {
                    openStream(entry).use { stream -> computeFullSha256(stream) }
                }.getOrNull() ?: continue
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

    private fun computePartialFingerprint(stream: InputStream, sizeBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (sizeBytes <= PARTIAL_SAMPLE_BYTES * 2L) {
            return computeFullSha256(stream)
        }
        val head = ByteArray(PARTIAL_SAMPLE_BYTES)
        val headRead = readFully(stream, head)
        digest.update(head, 0, headRead)

        val remainingToTail = sizeBytes - headRead - PARTIAL_SAMPLE_BYTES
        if (remainingToTail > 0) {
            skipFully(stream, remainingToTail)
        }
        val tail = ByteArray(PARTIAL_SAMPLE_BYTES)
        val tailRead = readFully(stream, tail)
        digest.update(tail, 0, tailRead)
        return digest.digest().toHex()
    }

    private fun computeFullSha256(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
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
        val scratch = ByteArray(8192)
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = stream.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
