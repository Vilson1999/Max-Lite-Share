package com.example.transfer

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.example.model.FileItem
import com.example.model.IncomingTransferRequest
import com.example.model.TransferStats
import com.example.model.TransferStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext

class FileTransferEngine(private val context: Context) {

    companion object {
        const val PORT = 8888
        private const val CHUNK_SIZE = 128 * 1024 // 128 KB for higher throughput
        private const val MAX_CHUNK_SIZE = 256 * 1024 // 256 KB upper bound for incoming frames
        private const val SOCKET_BUFFER_BYTES = 512 * 1024 // 512 KB TCP window
        private const val MAX_FILES_PER_TRANSFER = 10_000
        private const val MAGIC_HEADER = 0x50325046 // 'P2PF' (v1)
        private const val MAGIC_HEADER_V2 = 0x50325047 // 'P2PG' (v2 with relativeFolder)
        private const val MAGIC_HEADER_V3 = 0x50325048 // 'P2PH' (v3 with senderName + CRC32)
        private const val CODE_DATA = 1
        private const val CODE_SKIP = 2
        private const val CODE_CANCELLED_MID = -1
        private const val CODE_EOF = 0
        private const val ACK_METADATA_DECLINED = 0
        private const val ACK_METADATA_READY = 1
        private const val SYNC_START_TRANSFER = 2
        private const val ACK_FILE_DONE = 3
        private const val ACK_ALL_DONE = 4
        private const val PROGRESS_INTERVAL_MS = 250L
        private const val CONNECT_MAX_ATTEMPTS = 25
        private const val CONNECT_RETRY_DELAY_MS = 400L
        private const val CONFIRM_TIMEOUT_MS = 120_000
        private const val TRANSFER_TIMEOUT_MS = 60_000
    }

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private val isRunning = AtomicBoolean(false)
    private val cancelledFileIds = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    fun cancelFile(fileId: String) {
        cancelledFileIds.add(fileId)
    }

    fun stopTransfer() {
        isRunning.set(false)
        cancelledFileIds.clear()
        try {
            clientSocket?.close()
        } catch (_: Exception) {}
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        clientSocket = null
        serverSocket = null
    }

    private fun isExpectedSocketClosure(e: Exception, active: Boolean): Boolean {
        return !isRunning.get() || !active ||
            (e is SocketException && e.message?.contains("closed", ignoreCase = true) == true)
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val raw = e.message.orEmpty()
        return when {
            raw.contains("declined", ignoreCase = true) -> "Receiver declined transfer"
            raw.contains("verification", ignoreCase = true) -> "File verification failed"
            raw.contains("protocol", ignoreCase = true) -> "Incompatible app version on peer"
            raw.contains("connect", ignoreCase = true) -> "Unable to connect to peer"
            e is SocketTimeoutException -> "Connection timed out"
            e is EOFException -> "Connection lost"
            e is SocketException -> "Connection lost"
            else -> "Transfer interrupted. Please try again."
        }
    }

    private suspend fun openPeerSocket(
        isGroupOwner: Boolean,
        groupOwnerAddress: String
    ): Socket {
        if (isGroupOwner) {
            val srv = ServerSocket().apply {
                reuseAddress = true
                soTimeout = 30000
                bind(InetSocketAddress(PORT))
            }
            serverSocket = srv
            val accepted = srv.accept()
            try {
                srv.close()
            } catch (_: Exception) {}
            serverSocket = null
            accepted.tcpNoDelay = true
            accepted.soTimeout = TRANSFER_TIMEOUT_MS
            try {
                accepted.sendBufferSize = SOCKET_BUFFER_BYTES
                accepted.receiveBufferSize = SOCKET_BUFFER_BYTES
            } catch (_: Exception) {}
            clientSocket = accepted
            return accepted
        } else {
            val peerAddress = resolveLocalPeerAddress(groupOwnerAddress)
            var lastException: Exception? = null
            repeat(CONNECT_MAX_ATTEMPTS) { attempt ->
                if (!isRunning.get() || !coroutineContext.isActive) {
                    throw CancellationException("Transfer cancelled")
                }
                val socket = Socket()
                try {
                    try {
                        socket.sendBufferSize = SOCKET_BUFFER_BYTES
                        socket.receiveBufferSize = SOCKET_BUFFER_BYTES
                    } catch (_: Exception) {}
                    val localP2pAddress = findLocalP2pInterfaceAddress()
                    if (localP2pAddress != null) {
                        socket.bind(InetSocketAddress(localP2pAddress, 0))
                    } else {
                        socket.bind(null)
                    }
                    socket.connect(InetSocketAddress(peerAddress, PORT), 3000)
                    socket.tcpNoDelay = true
                    socket.soTimeout = TRANSFER_TIMEOUT_MS
                    clientSocket = socket
                    return socket
                } catch (e: IOException) {
                    lastException = e
                    try {
                        socket.close()
                    } catch (_: Exception) {}
                    if (attempt < CONNECT_MAX_ATTEMPTS - 1) {
                        delay(CONNECT_RETRY_DELAY_MS)
                    }
                }
            }
            throw lastException ?: IOException("Unable to connect to peer")
        }
    }

    private fun findLocalP2pInterfaceAddress(): InetAddress? {
        return try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return null
            var fallbackP2pSubnet: InetAddress? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val isP2pName = iface.name.startsWith("p2p", ignoreCase = true)
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is java.net.Inet4Address && !addr.isLoopbackAddress) {
                        if (isP2pName) {
                            return addr
                        }
                        if (addr.hostAddress?.startsWith("192.168.49.") == true) {
                            fallbackP2pSubnet = addr
                        }
                    }
                }
            }
            fallbackP2pSubnet
        } catch (_: Exception) {
            null
        }
    }

    private fun smoothSpeed(previous: Long, instantaneous: Long): Long {
        if (instantaneous <= 0L) return previous
        return if (previous <= 0L) instantaneous else (previous * 7L + instantaneous * 3L) / 10L
    }

    suspend fun sendFiles(
        isGroupOwner: Boolean,
        hostAddress: String,
        files: List<FileItem>,
        senderName: String = "Nearby device",
        onTransferStarted: (List<FileItem>, TransferStats) -> Unit,
        onProgress: (List<FileItem>, TransferStats) -> Unit,
        onComplete: (Boolean, String?) -> Unit
    ) = withContext(Dispatchers.IO) {
        isRunning.set(true)
        cancelledFileIds.clear()

        val mutableFiles = files.toMutableList()
        val totalBytes = files.sumOf { it.sizeBytes }
        var totalTransferred = 0L

        var lastSampleTime = System.currentTimeMillis()
        var bytesSample = 0L
        var currentSpeed = 0L

        try {
            val socket = openPeerSocket(isGroupOwner = isGroupOwner, groupOwnerAddress = hostAddress)

            val outputStream = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), CHUNK_SIZE))
            val inputStream = DataInputStream(BufferedInputStream(socket.getInputStream(), 8192))

            val safeSenderName = senderName.trim().ifBlank { "Nearby device" }.take(64)

            // Send Magic Header v3 (includes senderName + per-file CRC32 trailer)
            outputStream.writeInt(MAGIC_HEADER_V3)
            outputStream.writeUTF(safeSenderName)
            outputStream.writeInt(files.size)

            // Send metadata for all files
            for (file in files) {
                outputStream.writeUTF(file.id)
                outputStream.writeUTF(file.name)
                outputStream.writeLong(file.sizeBytes)
                outputStream.writeUTF(file.mimeType)
                outputStream.writeUTF(sanitizeRelativeFolder(file.relativeFolder))
            }
            outputStream.flush()

            // Wait for receiver confirmation (generous timeout while user reads accept/decline dialog)
            socket.soTimeout = CONFIRM_TIMEOUT_MS
            val ack = inputStream.readByte().toInt()
            socket.soTimeout = TRANSFER_TIMEOUT_MS
            if (ack == ACK_METADATA_DECLINED) {
                throw IllegalStateException("Receiver declined transfer")
            }
            if (ack != ACK_METADATA_READY) {
                throw IllegalStateException("Incompatible app version on peer")
            }
            outputStream.writeByte(SYNC_START_TRANSFER)
            outputStream.flush()

            val transferStartMs = System.currentTimeMillis()
            lastSampleTime = transferStartMs
            onTransferStarted(
                mutableFiles.toList(),
                calculateStats(totalBytes, 0L, 0L, maxProgress = 0.99f, startedAtMs = transferStartMs)
            )

            val buffer = ByteArray(CHUNK_SIZE)
            val crc = CRC32()

            for (i in mutableFiles.indices) {
                if (!isRunning.get() || !coroutineContext.isActive) break

                val currentFile = mutableFiles[i]
                if (cancelledFileIds.contains(currentFile.id)) {
                    outputStream.writeByte(CODE_SKIP)
                    outputStream.flush()
                    inputStream.readByte() // Wait for receiver ACK_FILE_DONE
                    mutableFiles[i] = currentFile.copy(status = TransferStatus.CANCELLED)
                    onProgress(
                        mutableFiles.toList(),
                        calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                    )
                    continue
                }

                val uri = currentFile.uriString?.let { Uri.parse(it) }
                val fileInputStream: InputStream? = if (uri != null) {
                    try {
                        context.contentResolver.openInputStream(uri)
                    } catch (_: Exception) {
                        null
                    }
                } else null

                if (fileInputStream == null) {
                    outputStream.writeByte(CODE_SKIP)
                    outputStream.flush()
                    inputStream.readByte() // Wait for receiver ACK_FILE_DONE
                    mutableFiles[i] = currentFile.copy(
                        status = TransferStatus.FAILED,
                        errorNote = "File unavailable"
                    )
                    onProgress(
                        mutableFiles.toList(),
                        calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                    )
                    continue
                }

                outputStream.writeByte(CODE_DATA)
                outputStream.flush()

                mutableFiles[i] = currentFile.copy(status = TransferStatus.TRANSFERRING, errorNote = null)
                onProgress(
                    mutableFiles.toList(),
                    calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                )

                var fileTransferred = 0L
                var fileCancelled = false
                crc.reset()

                fileInputStream.use { fis ->
                    var bytesRead: Int
                    while (fis.read(buffer).also { bytesRead = it } != -1) {
                        if (!isRunning.get() || !coroutineContext.isActive || cancelledFileIds.contains(currentFile.id)) {
                            outputStream.writeInt(CODE_CANCELLED_MID)
                            outputStream.flush()
                            fileCancelled = true
                            break
                        }

                        crc.update(buffer, 0, bytesRead)
                        outputStream.writeInt(bytesRead)
                        outputStream.write(buffer, 0, bytesRead)

                        fileTransferred += bytesRead
                        totalTransferred += bytesRead
                        bytesSample += bytesRead

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastSampleTime
                        if (elapsed >= PROGRESS_INTERVAL_MS) {
                            outputStream.flush()
                            val instSpeed = (bytesSample * 1000L) / elapsed.coerceAtLeast(1)
                            currentSpeed = smoothSpeed(currentSpeed, instSpeed)
                            bytesSample = 0L
                            lastSampleTime = now

                            // Cap sender UI below 100% of file/batch until receiver confirms file flush on disk
                            val cappedFileBytes = fileTransferred.coerceAtMost((currentFile.sizeBytes - 1L).coerceAtLeast(0L))
                            mutableFiles[i] = currentFile.copy(
                                transferredBytes = cappedFileBytes,
                                status = TransferStatus.TRANSFERRING
                            )
                            onProgress(
                                mutableFiles.toList(),
                                calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                            )
                        }
                    }

                    if (!fileCancelled) {
                        outputStream.writeInt(CODE_EOF)
                        outputStream.writeLong(crc.value)
                        outputStream.flush()
                    }
                }

                // Wait until receiver finishes writing to storage and verifying CRC32
                val fileAck = inputStream.readByte().toInt()
                if (fileAck != ACK_FILE_DONE) {
                    throw IllegalStateException("File verification failed")
                }

                mutableFiles[i] = currentFile.copy(
                    transferredBytes = fileTransferred,
                    status = if (fileCancelled) TransferStatus.CANCELLED else TransferStatus.COMPLETED,
                    savedUriString = currentFile.uriString
                )
                if (i < mutableFiles.lastIndex) {
                    onProgress(
                        mutableFiles.toList(),
                        calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                    )
                }
            }

            // Wait for receiver's final ACK_ALL_DONE so both devices hit 100% and Complete together
            inputStream.readByte()
            onProgress(
                mutableFiles.toList(),
                calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 1.0f, startedAtMs = transferStartMs)
            )
            onComplete(true, null)

            try {
                socket.close()
            } catch (_: Exception) {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isExpectedSocketClosure(e, coroutineContext.isActive)) {
                Log.w("FileTransferEngine", "Send failed: ${e.javaClass.simpleName}")
                onComplete(false, friendlyErrorMessage(e))
            }
        } finally {
            stopTransfer()
        }
    }

    suspend fun receiveFiles(
        isGroupOwner: Boolean,
        hostAddress: String,
        onConfirmIncoming: suspend (IncomingTransferRequest) -> Boolean = { true },
        onTransferStarted: (List<FileItem>, TransferStats) -> Unit,
        onProgress: (List<FileItem>, TransferStats) -> Unit,
        onComplete: (Boolean, String?) -> Unit
    ) = withContext(Dispatchers.IO) {
        isRunning.set(true)
        cancelledFileIds.clear()

        try {
            val socket = openPeerSocket(isGroupOwner = isGroupOwner, groupOwnerAddress = hostAddress)

            val inputStream = DataInputStream(BufferedInputStream(socket.getInputStream(), CHUNK_SIZE))
            val outputStream = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 8192))

            val magic = inputStream.readInt()
            if (magic != MAGIC_HEADER && magic != MAGIC_HEADER_V2 && magic != MAGIC_HEADER_V3) {
                throw IllegalStateException("Invalid transfer protocol")
            }

            val senderName = if (magic == MAGIC_HEADER_V3) {
                inputStream.readUTF().trim().ifBlank { "Nearby device" }.take(64)
            } else {
                "Nearby device"
            }

            val count = inputStream.readInt()
            if (count !in 0..MAX_FILES_PER_TRANSFER) {
                throw IllegalStateException("Invalid transfer protocol")
            }

            val filesList = mutableListOf<FileItem>()
            for (i in 0 until count) {
                val id = inputStream.readUTF()
                val name = inputStream.readUTF()
                val size = inputStream.readLong().coerceAtLeast(0L)
                val mime = inputStream.readUTF()
                val relFolder = if (magic == MAGIC_HEADER_V2 || magic == MAGIC_HEADER_V3) {
                    sanitizeRelativeFolder(inputStream.readUTF())
                } else {
                    ""
                }
                filesList.add(
                    FileItem(
                        id = id,
                        name = name,
                        sizeBytes = size,
                        mimeType = mime,
                        relativeFolder = relFolder
                    )
                )
            }

            val mutableFiles = filesList.toMutableList()
            val totalBytes = filesList.sumOf { it.sizeBytes }
            var totalTransferred = 0L

            val accepted = onConfirmIncoming(
                IncomingTransferRequest(
                    senderName = senderName,
                    fileCount = filesList.size,
                    totalBytes = totalBytes
                )
            )
            if (!accepted || !isRunning.get() || !coroutineContext.isActive) {
                try {
                    outputStream.writeByte(ACK_METADATA_DECLINED)
                    outputStream.flush()
                } catch (_: Exception) {}
                onComplete(false, null)
                try {
                    socket.close()
                } catch (_: Exception) {}
                return@withContext
            }

            var lastSampleTime = System.currentTimeMillis()
            var bytesSample = 0L
            var currentSpeed = 0L

            // Send metadata ACK, then wait for sender START_SYNC so both screens open together
            outputStream.writeByte(ACK_METADATA_READY)
            outputStream.flush()

            val startSync = inputStream.readByte().toInt()
            if (startSync != SYNC_START_TRANSFER) {
                throw IllegalStateException("Transfer handshake failed")
            }

            val transferStartMs = System.currentTimeMillis()
            lastSampleTime = transferStartMs
            onTransferStarted(
                mutableFiles.toList(),
                calculateStats(totalBytes, 0L, 0L, maxProgress = 0.99f, startedAtMs = transferStartMs)
            )

            val buffer = ByteArray(CHUNK_SIZE)
            val crc = CRC32()

            for (i in mutableFiles.indices) {
                if (!isRunning.get() || !coroutineContext.isActive) break

                val file = mutableFiles[i]
                val fileCode = inputStream.readByte().toInt()

                if (fileCode == CODE_SKIP) {
                    mutableFiles[i] = file.copy(status = TransferStatus.CANCELLED)
                    outputStream.writeByte(ACK_FILE_DONE)
                    outputStream.flush()
                    if (i < mutableFiles.lastIndex) {
                        onProgress(
                            mutableFiles.toList(),
                            calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                        )
                    }
                    continue
                }

                mutableFiles[i] = file.copy(status = TransferStatus.TRANSFERRING, errorNote = null)
                onProgress(
                    mutableFiles.toList(),
                    calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                )

                val destination = createDestination(file.name, file.mimeType, file.relativeFolder)
                var fileTransferred = 0L
                var isCancelled = false
                var verificationFailed = false
                var expectedCrc: Long? = null
                crc.reset()

                try {
                    destination.outputStream.use { fos ->
                        while (true) {
                            if (!isRunning.get() || !coroutineContext.isActive) {
                                isCancelled = true
                                break
                            }
                            val chunkSize = inputStream.readInt()
                            if (chunkSize == CODE_EOF) {
                                if (magic == MAGIC_HEADER_V3) {
                                    expectedCrc = inputStream.readLong()
                                }
                                break
                            }
                            if (chunkSize == CODE_CANCELLED_MID) {
                                isCancelled = true
                                break
                            }
                            if (chunkSize !in 1..MAX_CHUNK_SIZE) {
                                throw IOException("Invalid chunk size")
                            }

                            if (cancelledFileIds.contains(file.id)) {
                                isCancelled = true
                            }

                            var offset = 0
                            while (offset < chunkSize) {
                                if (!isRunning.get() || !coroutineContext.isActive) {
                                    isCancelled = true
                                    break
                                }
                                val step = (chunkSize - offset).coerceAtMost(buffer.size)
                                inputStream.readFully(buffer, 0, step)
                                if (!isCancelled) {
                                    fos.write(buffer, 0, step)
                                    if (magic == MAGIC_HEADER_V3) {
                                        crc.update(buffer, 0, step)
                                    }
                                }
                                offset += step
                            }

                            if (isCancelled && (!isRunning.get() || !coroutineContext.isActive)) {
                                break
                            }

                            fileTransferred += chunkSize
                            totalTransferred += chunkSize
                            bytesSample += chunkSize

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastSampleTime
                            if (elapsed >= PROGRESS_INTERVAL_MS) {
                                val instSpeed = (bytesSample * 1000L) / elapsed.coerceAtLeast(1)
                                currentSpeed = smoothSpeed(currentSpeed, instSpeed)
                                bytesSample = 0L
                                lastSampleTime = now

                                mutableFiles[i] = file.copy(
                                    transferredBytes = fileTransferred,
                                    status = TransferStatus.TRANSFERRING
                                )
                                onProgress(
                                    mutableFiles.toList(),
                                    calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                                )
                            }
                        }
                    }

                    if (!isCancelled) {
                        val sizeOk = file.sizeBytes <= 0L || fileTransferred == file.sizeBytes
                        val crcOk = expectedCrc == null || crc.value == expectedCrc
                        if (!sizeOk || !crcOk) {
                            verificationFailed = true
                            finalizeDestination(destination, success = false)
                        } else {
                            finalizeDestination(destination, success = true)
                        }
                    } else {
                        finalizeDestination(destination, success = false)
                    }
                } catch (e: Exception) {
                    Log.w("FileTransferEngine", "Error receiving ${file.name}: ${e.javaClass.simpleName}")
                    isCancelled = true
                    finalizeDestination(destination, success = false)
                }

                val savedUri = if (!isCancelled && !verificationFailed) {
                    destination.savedUriString()
                } else {
                    null
                }

                mutableFiles[i] = file.copy(
                    transferredBytes = fileTransferred,
                    status = when {
                        verificationFailed -> TransferStatus.FAILED
                        isCancelled -> TransferStatus.CANCELLED
                        else -> TransferStatus.COMPLETED
                    },
                    savedUriString = savedUri,
                    errorNote = if (verificationFailed) "Verification failed" else null
                )
                outputStream.writeByte(ACK_FILE_DONE)
                outputStream.flush()
                if (i < mutableFiles.lastIndex) {
                    onProgress(
                        mutableFiles.toList(),
                        calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 0.99f, startedAtMs = transferStartMs)
                    )
                }
            }

            // Emit 100% + Complete simultaneously with sender right as ACK_ALL_DONE is flushed
            outputStream.writeByte(ACK_ALL_DONE)
            outputStream.flush()
            onProgress(
                mutableFiles.toList(),
                calculateStats(totalBytes, totalTransferred, currentSpeed, maxProgress = 1.0f, startedAtMs = transferStartMs)
            )
            onComplete(true, null)

            // Wait briefly for sender to read ACK_ALL_DONE and close socket cleanly
            try {
                socket.soTimeout = 1500
                inputStream.read()
            } catch (_: Exception) {}
            try {
                socket.close()
            } catch (_: Exception) {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isExpectedSocketClosure(e, coroutineContext.isActive)) {
                Log.w("FileTransferEngine", "Receive failed: ${e.javaClass.simpleName}")
                onComplete(false, friendlyErrorMessage(e))
            }
        } finally {
            stopTransfer()
        }
    }

    private data class ReceiveDestination(
        val outputStream: OutputStream,
        val mediaUri: Uri? = null,
        val file: File? = null,
        val safDocUri: Uri? = null
    ) {
        fun savedUriString(): String? =
            safDocUri?.toString()
                ?: mediaUri?.toString()
                ?: file?.let { Uri.fromFile(it).toString() }
    }

    internal fun resolveSafeMimeType(fileName: String, rawMime: String): String {
        val trimmed = rawMime.trim()
        if (trimmed.isNotEmpty() && !trimmed.contains('*') && trimmed.contains('/')) {
            return trimmed
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val guessed = if (ext.isNotEmpty()) {
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } else null
        return guessed ?: "application/octet-stream"
    }

    internal fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.replace('\\', '/').substringAfterLast('/').trim()
        return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            "file_${System.currentTimeMillis()}"
        } else {
            cleaned
        }
    }

    internal fun sanitizeRelativeFolder(rawFolder: String): String {
        if (rawFolder.isBlank()) return ""
        return rawFolder.replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")
    }

    private fun createDestination(
        fileName: String,
        mimeType: String,
        relativeFolder: String = ""
    ): ReceiveDestination {
        val safeName = sanitizeFileName(fileName)
        val safeFolder = sanitizeRelativeFolder(relativeFolder)
        val safeMime = resolveSafeMimeType(safeName, mimeType)

        // Check if user selected a custom storage folder via OpenDocumentTree
        createCustomTreeDestination(safeName, safeMime, safeFolder)?.let { return it }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver: ContentResolver = context.contentResolver
                val targetRelativePath = if (safeFolder.isNotEmpty()) {
                    "${Environment.DIRECTORY_DOWNLOADS}/Max Share/$safeFolder"
                } else {
                    "${Environment.DIRECTORY_DOWNLOADS}/Max Share"
                }
                val contentValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, safeMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, targetRelativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    val stream = resolver.openOutputStream(uri)
                    if (stream != null) {
                        return ReceiveDestination(outputStream = stream, mediaUri = uri)
                    }
                    resolver.delete(uri, null, null)
                }
            } catch (e: Exception) {
                Log.w("FileTransferEngine", "MediaStore insert failed: ${e.javaClass.simpleName}")
            }
        }

        val fallback = getFallbackFile(safeName, safeFolder)
        return ReceiveDestination(outputStream = FileOutputStream(fallback), file = fallback)
    }

    private fun createCustomTreeDestination(
        safeName: String,
        safeMime: String,
        safeFolder: String
    ): ReceiveDestination? {
        val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val rawTreeUri = prefs.getString("receive_tree_uri", null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val treeUri = Uri.parse(rawTreeUri)
            val resolver = context.contentResolver
            var parentDocId = DocumentsContract.getTreeDocumentId(treeUri)

            if (safeFolder.isNotEmpty()) {
                for (segment in safeFolder.split('/')) {
                    if (segment.isBlank()) continue
                    parentDocId = findOrCreateSafSubdir(resolver, treeUri, parentDocId, segment)
                        ?: return null
                }
            }

            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val existingNames = queryChildNames(resolver, treeUri, parentDocId)
            val uniqueName = resolveUniqueName(safeName, existingNames)
            val createdUri = createSafDocumentWithRetry(resolver, parentDocUri, safeMime, uniqueName)
                ?: return null
            val stream = resolver.openOutputStream(createdUri)
            if (stream != null) {
                ReceiveDestination(outputStream = stream, safDocUri = createdUri)
            } else {
                try {
                    DocumentsContract.deleteDocument(resolver, createdUri)
                } catch (_: Exception) {}
                null
            }
        } catch (e: Exception) {
            Log.w("FileTransferEngine", "Custom storage unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun queryChildNames(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String
    ): Set<String> {
        val names = HashSet<String>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        try {
            resolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (nameCol != -1) {
                    while (c.moveToNext()) {
                        c.getString(nameCol)?.let { names.add(it.lowercase()) }
                    }
                }
            }
        } catch (_: Exception) {}
        return names
    }

    private fun resolveUniqueName(baseFileName: String, existingNamesLower: Set<String>): String {
        if (!existingNamesLower.contains(baseFileName.lowercase())) return baseFileName
        val hasDot = baseFileName.contains('.')
        val stem = if (hasDot) baseFileName.substringBeforeLast('.') else baseFileName
        val ext = if (hasDot) baseFileName.substringAfterLast('.') else ""
        var counter = 1
        while (counter < 1000) {
            val candidate = if (ext.isNotEmpty()) "$stem($counter).$ext" else "$stem($counter)"
            if (!existingNamesLower.contains(candidate.lowercase())) return candidate
            counter++
        }
        return "${stem}_${System.currentTimeMillis()}" + if (ext.isNotEmpty()) ".$ext" else ""
    }

    private fun createSafDocumentWithRetry(
        resolver: ContentResolver,
        parentDocUri: Uri,
        mime: String,
        preferredName: String
    ): Uri? {
        runCatching {
            DocumentsContract.createDocument(resolver, parentDocUri, mime, preferredName)
        }.getOrNull()?.let { return it }

        val hasDot = preferredName.contains('.')
        val stem = if (hasDot) preferredName.substringBeforeLast('.') else preferredName
        val ext = if (hasDot) preferredName.substringAfterLast('.') else ""
        for (i in 1..5) {
            val altName = if (ext.isNotEmpty()) "$stem($i).$ext" else "$stem($i)"
            runCatching {
                DocumentsContract.createDocument(resolver, parentDocUri, mime, altName)
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun findOrCreateSafSubdir(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        folderName: String
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        try {
            resolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    val mime = if (mimeCol != -1) c.getString(mimeCol) else null
                    val name = if (nameCol != -1) c.getString(nameCol) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR && name == folderName) {
                        return c.getString(idCol)
                    }
                }
            }
        } catch (_: Exception) {}

        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val created = DocumentsContract.createDocument(
            resolver,
            parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            folderName
        ) ?: return null
        return DocumentsContract.getDocumentId(created)
    }

    private fun finalizeDestination(destination: ReceiveDestination, success: Boolean) {
        if (destination.safDocUri != null) {
            if (!success) {
                try {
                    DocumentsContract.deleteDocument(context.contentResolver, destination.safDocUri)
                } catch (_: Exception) {}
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && destination.mediaUri != null) {
            try {
                if (success) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    context.contentResolver.update(destination.mediaUri, values, null, null)
                } else {
                    context.contentResolver.delete(destination.mediaUri, null, null)
                }
            } catch (_: Exception) {}
        } else if (destination.file != null) {
            try {
                if (success) {
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(destination.file.absolutePath),
                        null,
                        null
                    )
                } else {
                    destination.file.delete()
                }
            } catch (_: Exception) {}
        }
    }

    internal fun getFallbackFile(fileName: String, relativeFolder: String = ""): File {
        val safeName = sanitizeFileName(fileName)
        val safeFolder = sanitizeRelativeFolder(relativeFolder)
        val publicAppDownloads = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Max Share"
        )
        val writablePublic = runCatching {
            if (!publicAppDownloads.exists()) publicAppDownloads.mkdirs()
            publicAppDownloads.takeIf { it.exists() && it.canWrite() }
        }.getOrNull()
        val baseDir = writablePublic ?: File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            "Max Share"
        ).apply { mkdirs() }

        val targetDir = if (safeFolder.isNotEmpty()) {
            File(baseDir, safeFolder).apply { mkdirs() }
        } else {
            baseDir
        }

        var target = File(targetDir, safeName)
        var count = 1
        val baseName = safeName.substringBeforeLast(".")
        val extension = safeName.substringAfterLast(".", "")
        while (target.exists()) {
            val newName = if (extension.isNotEmpty() && safeName.contains('.')) {
                "$baseName($count).$extension"
            } else {
                "$baseName($count)"
            }
            target = File(targetDir, newName)
            count++
        }
        return target
    }

    private fun calculateStats(
        totalBytes: Long,
        transferredBytes: Long,
        speed: Long,
        maxProgress: Float = 1.0f,
        startedAtMs: Long = 0L
    ): TransferStats {
        val effectiveTotal = totalBytes.coerceAtLeast(transferredBytes)
        val safeTransferred = transferredBytes.coerceAtMost(effectiveTotal)
        val rawProgress = if (effectiveTotal > 0) (safeTransferred.toFloat() / effectiveTotal).coerceIn(0f, 1f) else 0f
        val progress = rawProgress.coerceAtMost(maxProgress)
        val remainingBytes = (effectiveTotal - safeTransferred).coerceAtLeast(0)
        val remainingSeconds = if (speed > 0) remainingBytes / speed else 0L
        val elapsedMs = if (startedAtMs > 0L) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L
        val elapsedSeconds = if (maxProgress >= 1.0f && effectiveTotal > 0L) {
            ((elapsedMs + 500L) / 1000L).coerceAtLeast(1L)
        } else {
            elapsedMs / 1000L
        }

        return TransferStats(
            totalBytes = effectiveTotal,
            transferredBytes = safeTransferred,
            speedBytesPerSec = speed,
            remainingSeconds = remainingSeconds,
            elapsedSeconds = elapsedSeconds,
            overallProgress = progress
        )
    }

    private fun resolveLocalPeerAddress(hostAddress: String): InetAddress {
        val parts = hostAddress.trim().split('.')
        require(parts.size == 4) { "Invalid local peer address" }
        val bytes = ByteArray(4) { index ->
            val segment = parts[index].toIntOrNull()
                ?: throw IllegalArgumentException("Invalid local peer address")
            require(segment in 0..255) { "Invalid local peer address" }
            segment.toByte()
        }
        val address = InetAddress.getByAddress(bytes)
        require(address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress) {
            "Only local Wi-Fi Direct peer addresses are allowed"
        }
        return address
    }
}
