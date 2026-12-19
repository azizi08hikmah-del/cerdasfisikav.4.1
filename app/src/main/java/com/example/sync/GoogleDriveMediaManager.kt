package com.example.sync

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.ByteArrayOutputStream
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DriveUploadResult(
    val fileId: String,
    val directImageUrl: String,
    val shareViewUrl: String,
    val publicPermissionGranted: Boolean,
    val folderPath: String = GoogleDriveMediaManager.ROOT_FOLDER_NAME
)

data class DriveBundlePublishResult(
    val fileId: String,
    val fileName: String,
    val downloadUrl: String,
    val shareViewUrl: String,
    val accountEmail: String,
    val publicPermissionGranted: Boolean
)

data class PreparedProfilePhoto(
    val localFileUri: String,
    val fileName: String,
    val jpegBase64: String,
    val byteCount: Int
)

enum class DriveMediaFolder(val subfolderName: String, val filePrefix: String) {
    MATERI("materi", "materi"),
    SOAL("soal", "soal"),
    FOTO_PROFIL("foto profil", "profil"),
    UMUM("umum", "umum")
}

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val intentSender: android.content.IntentSender) : DriveAuthOutcome
    data class Failed(val message: String) : DriveAuthOutcome
}

object GoogleDriveMediaManager {
    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val ADMIN_DEFAULT_EMAIL = "studio08digital@gmail.com"
    const val ROOT_FOLDER_NAME = "cerdasfisika app"
    const val FOLDER_NAME = ROOT_FOLDER_NAME
    const val SYNC_BUNDLE_FILE_NAME = "cerdasfisika_sync_bundle.json"

    private val driveHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    /**
     * Extracts Google Drive file ID from common Drive share/view/direct links or raw ID.
     */
    fun extractGoogleDriveFileId(rawUrl: String): String? {
        val url = rawUrl.trim()
        if (url.isEmpty()) return null
        val fileDPattern = Regex("""https?://drive\.google\.com/file/d/([A-Za-z0-9_-]+)""")
        fileDPattern.find(url)?.groupValues?.getOrNull(1)?.let { return it }

        val lh3Pattern = Regex("""https?://lh3\.googleusercontent\.com/d/([A-Za-z0-9_-]+)""")
        lh3Pattern.find(url)?.groupValues?.getOrNull(1)?.let { return it }

        val userContentPattern = Regex("""https?://drive\.usercontent\.google\.com/download.*[?&]id=([A-Za-z0-9_-]+)""")
        userContentPattern.find(url)?.groupValues?.getOrNull(1)?.let { return it }

        if (url.contains("drive.google.com", ignoreCase = true)) {
            val idParamPattern = Regex("""[?&]id=([A-Za-z0-9_-]+)""")
            idParamPattern.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    /**
     * Normalizes Google Drive sharing links into direct embeddable image URLs.
     */
    fun normalizeShareableMediaUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val driveId = extractGoogleDriveFileId(trimmed)
        if (driveId != null) {
            return "https://drive.google.com/uc?export=view&id=$driveId"
        }
        return trimmed
    }

    fun buildBundleDownloadUrl(fileId: String): String =
        "https://drive.google.com/uc?export=download&id=${fileId.trim()}"

    fun buildCollisionFreeFileName(
        prefix: String,
        classLevelCode: String,
        extension: String,
        timestampMillis: Long = System.currentTimeMillis(),
        uniqueSuffix: String = UUID.randomUUID().toString().replace("-", "").take(8)
    ): String {
        val safePrefix = prefix.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "media" }
        val safeClass = classLevelCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").ifBlank { "UMUM" }
        val safeExt = extension.trim().lowercase().removePrefix(".").ifBlank { "jpg" }
        return "cf_${safePrefix}_${safeClass}_${timestampMillis}_${uniqueSuffix}.$safeExt"
    }

    /**
     * Format baku nama file foto profil siswa di folder Google Drive Admin `cerdasfisika app/foto profil`:
     * `<nis>_<nama siswa>.jpg` (atau `tamu_<nama siswa>.jpg` jika belum login NIS).
     */
    fun buildStudentProfilePhotoFileName(
        nis: String,
        fullName: String,
        extension: String = "jpg"
    ): String {
        val cleanNis = nis.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\r\\n\\t]+"), "")
            .replace(Regex("\\s+"), "")
            .take(16)
            .ifBlank { "tamu" }
        val cleanName = fullName.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\r\\n\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(60)
            .ifBlank { "Siswa" }
        val cleanExt = extension.trim().lowercase()
            .removePrefix(".")
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { "jpg" }
        return "${cleanNis}_${cleanName}.$cleanExt"
    }

    fun isQuotaExceededError(httpCode: Int, errorMessage: String?): Boolean {
        val msg = errorMessage.orEmpty()
        return (httpCode == 403 || httpCode == 507) && (
            msg.contains("storageQuotaExceeded", ignoreCase = true) ||
                msg.contains("quotaExceeded", ignoreCase = true) ||
                msg.contains("Drive storage quota", ignoreCase = true) ||
                msg.contains("penuh", ignoreCase = true)
            )
    }

    internal fun parseDriveErrorMessage(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val fromJson = runCatching {
            val json = JSONObject(body)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("error_description").takeIf { it.isNotBlank() }
        }.getOrNull()
        if (!fromJson.isNullOrBlank()) return fromJson
        val msgMatch = Regex(""""message"\s*:\s*"([^"]+)"""").find(body)
            ?: Regex(""""error_description"\s*:\s*"([^"]+)"""").find(body)
        return msgMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    internal fun shouldFallbackFromPatchToCreate(httpCode: Int, errorBody: String?): Boolean {
        if (isQuotaExceededError(httpCode, errorBody)) return false
        return httpCode == 400 || httpCode == 403 || httpCode == 404
    }

    private fun buildFriendlyDriveError(prefix: String, httpCode: Int, body: String?): String {
        val errMsg = parseDriveErrorMessage(body)
        if (isQuotaExceededError(httpCode, errMsg ?: body)) {
            return "Penyimpanan Google Drive akun Admin penuh. Kosongkan ruang Drive terlebih dahulu."
        }
        return when (httpCode) {
            401 -> "Sesi izin Google Drive kedaluwarsa (401). Silakan hubungkan atau izinkan ulang akun Google Drive."
            403 -> if (errMsg?.contains("has not been used", ignoreCase = true) == true ||
                errMsg?.contains("disabled", ignoreCase = true) == true
            ) {
                "Google Drive API belum aktif pada proyek Firebase/Cloud ini ($errMsg)."
            } else if (!errMsg.isNullOrBlank()) {
                "$prefix (403): $errMsg"
            } else {
                "$prefix (HTTP 403: Akses Drive ditolak)."
            }
            else -> if (!errMsg.isNullOrBlank()) "$prefix ($httpCode): $errMsg" else "$prefix (HTTP $httpCode)."
        }
    }

    /**
     * Ordered candidate URLs for Coil when rendering remote/local images.
     * Checks local class-scoped ROM cache first (zero collision via `gd_<id>` / `url_<hash>`),
     * then Google Drive direct + lh3 + thumbnail fallbacks.
     */
    fun buildImageCandidateUrls(rawUrl: String, context: Context? = null): List<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return emptyList()

        val candidates = linkedSetOf<String>()
        if (context != null) {
            val cachedFile = ClassScopedMediaCache.findCachedFile(context, trimmed)
            if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                candidates.add(Uri.fromFile(cachedFile).toString())
            }
        }

        val driveId = extractGoogleDriveFileId(trimmed)
        if (driveId == null) {
            candidates.add(trimmed)
            return candidates.toList()
        }

        candidates.add("https://drive.google.com/uc?export=view&id=$driveId")
        candidates.add("https://lh3.googleusercontent.com/d/$driveId")
        candidates.add("https://drive.google.com/thumbnail?id=$driveId&sz=w1600")
        return candidates.toList()
    }

    /**
     * Normalizes video links (Google Drive view links become embed/preview links).
     */
    fun normalizeVideoShareUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val driveId = extractGoogleDriveFileId(trimmed)
        if (driveId != null && !trimmed.contains("/preview", ignoreCase = true)) {
            return "https://drive.google.com/file/d/$driveId/preview"
        }
        return trimmed
    }

    /**
     * Extracts sanitized file name when URI points into app's local `media_uploads/` folder.
     */
    fun extractLocalMediaFileName(uri: String): String? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith("file://", ignoreCase = true)) return null
        val marker = "/media_uploads/"
        val idx = trimmed.indexOf(marker)
        if (idx < 0) return null
        val candidate = trimmed.substring(idx + marker.length)
            .substringBefore("?")
            .substringBefore("#")
        if (candidate.isBlank() || candidate.contains("..") || candidate.contains('/') || candidate.contains('\\')) {
            return null
        }
        return candidate
    }

    suspend fun requestDriveAuthorization(
        activity: Activity,
        targetAccountEmail: String? = null,
        allowFallbackAnyAccount: Boolean = true
    ): DriveAuthOutcome {
        val cleanEmail = targetAccountEmail?.trim()?.lowercase()?.takeIf { it.contains("@") }
        if (cleanEmail != null) {
            val targeted = authorizeOnce(activity, cleanEmail)
            if (targeted !is DriveAuthOutcome.Failed || !allowFallbackAnyAccount) {
                return targeted
            }
            Log.w("GoogleDriveMediaManager", "Targeted Drive auth for $cleanEmail failed (${targeted.message}); retrying without fixed account.")
        }
        return authorizeOnce(activity, accountEmail = null)
    }

    suspend fun requestSilentDriveAccessToken(
        context: Context,
        targetAccountEmail: String = ADMIN_DEFAULT_EMAIL
    ): String? {
        val activity = findActivity(context) ?: return null
        return when (val outcome = requestDriveAuthorization(activity, targetAccountEmail, allowFallbackAnyAccount = false)) {
            is DriveAuthOutcome.Authorized -> outcome.accessToken
            else -> null
        }
    }

    private suspend fun authorizeOnce(
        activity: Activity,
        accountEmail: String?
    ): DriveAuthOutcome = suspendCancellableCoroutine { cont ->
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_FILE)))
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }
        val request = builder.build()
        Identity.getAuthorizationClient(activity)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (!cont.isActive) return@addOnSuccessListener
                val token = result.accessToken
                if (!result.hasResolution() && !token.isNullOrBlank()) {
                    cont.resume(DriveAuthOutcome.Authorized(token))
                } else if (result.hasResolution() && result.pendingIntent != null) {
                    cont.resume(DriveAuthOutcome.NeedsResolution(result.pendingIntent!!.intentSender))
                } else {
                    val hintEmail = accountEmail ?: ADMIN_DEFAULT_EMAIL
                    cont.resume(
                        DriveAuthOutcome.Failed(
                            "Token Google Drive tidak tersedia. Pastikan akun Google ($hintEmail) sudah terhubung dan disetujui."
                        )
                    )
                }
            }
            .addOnFailureListener { e ->
                if (!cont.isActive) return@addOnFailureListener
                val apiEx = e as? ApiException
                val friendlyMsg = when (apiEx?.statusCode) {
                    CommonStatusCodes.DEVELOPER_ERROR ->
                        "Konfigurasi OAuth Google Drive belum cocok (kode 10): pastikan SHA-1 aplikasi terdaftar di Firebase/Google Cloud Console proyek ini dan Google Drive API aktif."
                    CommonStatusCodes.INVALID_ACCOUNT ->
                        "Akun Google (${accountEmail ?: ADMIN_DEFAULT_EMAIL}) tidak ditemukan di perangkat ini."
                    CommonStatusCodes.NETWORK_ERROR ->
                        "Koneksi internet bermasalah saat menghubungi Google Play Services."
                    else -> e.localizedMessage ?: "Gagal meminta izin akses Google Drive Admin."
                }
                cont.resume(DriveAuthOutcome.Failed(friendlyMsg))
            }
    }

    suspend fun fetchAuthorizedDriveEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            driveHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optJSONObject("user")?.optString("emailAddress")?.trim()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    fun extractTokenFromConsentResult(activity: Activity, data: Intent?): Result<String> {
        return try {
            val authResult: AuthorizationResult = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("Izin Google Drive dibatalkan atau token kosong."))
            } else {
                Result.success(token)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memproses izin Google Drive.", e))
        }
    }

    suspend fun uploadLocalOrContentMediaToDrive(
        context: Context,
        mediaUriString: String,
        accessToken: String,
        isVideo: Boolean = false,
        targetFolder: DriveMediaFolder = DriveMediaFolder.MATERI,
        classLevelCode: String = "UMUM"
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        try {
            val parsedUri = Uri.parse(mediaUriString.trim())
            val mimeType = resolveMimeType(context, parsedUri, isVideo)
            val extension = extensionFromMimeType(mimeType, isVideo)
            val fileName = buildCollisionFreeFileName(
                prefix = targetFolder.filePrefix,
                classLevelCode = classLevelCode,
                extension = extension
            )

            val mediaBody: RequestBody = when (parsedUri.scheme?.lowercase()) {
                "file" -> {
                    val filePath = parsedUri.path
                        ?: return@withContext Result.failure(IllegalArgumentException("Path file lokal tidak valid."))
                    val file = File(filePath)
                    if (!file.exists()) {
                        return@withContext Result.failure(IllegalStateException("File media tidak ditemukan di perangkat."))
                    }
                    file.asRequestBody(mimeType.toMediaType())
                }
                "content" -> {
                    object : RequestBody() {
                        override fun contentType() = mimeType.toMediaType()
                        override fun writeTo(sink: BufferedSink) {
                            context.contentResolver.openInputStream(parsedUri)?.use { input ->
                                sink.writeAll(input.source())
                            } ?: throw IllegalStateException("Gagal membaca file media terpilih.")
                        }
                    }
                }
                else -> {
                    return@withContext Result.failure(IllegalArgumentException("URI media harus berupa file lokal atau galeri perangkat."))
                }
            }

            val rootFolderId = findOrCreateFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
                .getOrElse { return@withContext Result.failure(it) }
            val subFolderId = if (!rootFolderId.isNullOrBlank()) {
                findOrCreateFolder(accessToken, targetFolder.subfolderName, parentId = rootFolderId)
                    .getOrNull() ?: rootFolderId
            } else {
                null
            }
            val folderPath = "$ROOT_FOLDER_NAME/${targetFolder.subfolderName}"

            val metadataJson = JSONObject().apply {
                put("name", fileName)
                put("mimeType", mimeType)
                if (!subFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(subFolderId))
                }
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(mediaBody)
                .build()

            val uploadReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink,webContentLink")
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            val fileId = driveHttpClient.newCall(uploadReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    if (isQuotaExceededError(resp.code, errMsg ?: body)) {
                        return@withContext Result.failure(
                            IllegalStateException("Penyimpanan Google Drive akun Admin penuh. Kosongkan ruang Drive atau ganti akun.")
                        )
                    }
                    return@withContext Result.failure(
                        IllegalStateException(
                            if (!errMsg.isNullOrBlank()) "Upload Drive gagal (${resp.code}): $errMsg"
                            else "Upload Drive gagal (HTTP ${resp.code})."
                        )
                    )
                }
                JSONObject(body).optString("id").takeIf { it.isNotBlank() }
                    ?: return@withContext Result.failure(IllegalStateException("Google Drive tidak mengembalikan ID file."))
            }

            val permissionOk = grantAnyoneReadPermission(fileId, accessToken)
            val directImageUrl = "https://drive.google.com/uc?export=view&id=$fileId"
            val shareViewUrl = "https://drive.google.com/file/d/$fileId/view?usp=sharing"

            Result.success(
                DriveUploadResult(
                    fileId = fileId,
                    directImageUrl = if (isVideo) shareViewUrl else directImageUrl,
                    shareViewUrl = shareViewUrl,
                    publicPermissionGranted = permissionOk,
                    folderPath = folderPath
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal mengunggah media ke Google Drive.", e))
        }
    }

    /**
     * Mengompres foto profil dari URI lokal/galeri menjadi JPEG terkompresi (<= 220 KB)
     * dan menyimpannya di ROM lokal sebagai `profile_photos/<nis>_<nama siswa>.jpg`.
     */
    suspend fun prepareProfilePhotoPayload(
        context: Context,
        sourceUriString: String,
        nis: String,
        fullName: String
    ): PreparedProfilePhoto? = withContext(Dispatchers.IO) {
        val trimmed = sourceUriString.trim()
        if (trimmed.isEmpty()) return@withContext null
        val fileName = buildStudentProfilePhotoFileName(nis = nis, fullName = fullName, extension = "jpg")

        val rawBytes = runCatching {
            val parsed = Uri.parse(trimmed)
            when (parsed.scheme?.lowercase()) {
                "file" -> parsed.path?.let { File(it) }?.takeIf { it.exists() }?.readBytes()
                "content" -> context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
                else -> {
                    val f = File(trimmed)
                    if (f.exists() && f.isFile) f.readBytes() else null
                }
            }
        }.getOrNull() ?: return@withContext null

        if (rawBytes.isEmpty()) return@withContext null

        val compressedBytes = compressBitmapBytesBounded(rawBytes, maxDim = 640, maxBytes = 220_000)
            ?: rawBytes.takeIf { it.size <= 240_000 }
            ?: return@withContext null

        val dir = File(context.filesDir, "profile_photos").apply { mkdirs() }
        val destFile = File(dir, fileName)
        destFile.writeBytes(compressedBytes)
        val b64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)

        PreparedProfilePhoto(
            localFileUri = Uri.fromFile(destFile).toString(),
            fileName = fileName,
            jpegBase64 = b64,
            byteCount = compressedBytes.size
        )
    }

    suspend fun compressImageUriToJpegBytes(
        context: Context,
        sourceUri: Uri,
        maxDim: Int = 1280,
        maxBytes: Int = 350_000
    ): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                )
            } ?: return@withContext null

            compressBitmapToBoundedJpeg(decoded, maxDim = maxDim, maxBytes = maxBytes)
        }.getOrNull()
    }

    fun compressBitmapBytesBounded(
        rawBytes: ByteArray,
        maxDim: Int,
        maxBytes: Int
    ): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return null

        return compressBitmapToBoundedJpeg(decoded, maxDim = maxDim, maxBytes = maxBytes)
    }

    private fun compressBitmapToBoundedJpeg(
        decoded: Bitmap,
        maxDim: Int,
        maxBytes: Int
    ): ByteArray? {
        var currentBitmap = scaleDownBitmap(decoded, maxDim)
        if (currentBitmap !== decoded) decoded.recycle()

        val out = ByteArrayOutputStream()
        var quality = 82
        while (true) {
            out.reset()
            currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= maxBytes || quality <= 45) break
            quality -= 12
        }

        if (out.size() > maxBytes) {
            val fallbackDim = (maxDim * 0.65f).toInt().coerceIn(360, 720)
            val smaller = scaleDownBitmap(currentBitmap, fallbackDim)
            if (smaller !== currentBitmap) {
                currentBitmap.recycle()
                currentBitmap = smaller
            }
            out.reset()
            currentBitmap.compress(Bitmap.CompressFormat.JPEG, 60, out)
        }

        currentBitmap.recycle()
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    /**
     * Mengunggah (atau memperbarui jika sudah ada) foto profil siswa ke Google Drive Admin
     * pada folder `cerdasfisika app/foto profil/<nis>_<nama siswa>.jpg`.
     */
    suspend fun uploadProfilePhotoBytesToDrive(
        accessToken: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String = "image/jpeg"
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Data foto profil kosong."))
            }
            val safeFileName = fileName.trim().ifBlank { "siswa_profil.jpg" }
            val rootFolderId = findOrCreateFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
                .getOrElse { return@withContext Result.failure(it) }
            val subFolderId = if (!rootFolderId.isNullOrBlank()) {
                findOrCreateFolder(accessToken, DriveMediaFolder.FOTO_PROFIL.subfolderName, parentId = rootFolderId)
                    .getOrNull() ?: rootFolderId
            } else {
                null
            }
            val existingFileId = findFileInFolder(accessToken, safeFileName, subFolderId)
                .getOrNull()
            val folderPath = "$ROOT_FOLDER_NAME/${DriveMediaFolder.FOTO_PROFIL.subfolderName}"

            val metadataJson = JSONObject().apply {
                put("name", safeFileName)
                put("mimeType", mimeType)
                if (existingFileId == null && !subFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(subFolderId))
                }
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            val reqBuilder = Request.Builder().header("Authorization", "Bearer $accessToken")
            val uploadReq = if (existingFileId != null) {
                reqBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=multipart&fields=id,name")
                    .patch(multipartBody)
                    .build()
            } else {
                reqBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
                    .post(multipartBody)
                    .build()
            }

            val fileId = driveHttpClient.newCall(uploadReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (existingFileId != null && shouldFallbackFromPatchToCreate(resp.code, body)) {
                        val fallbackMeta = JSONObject().apply {
                            put("name", safeFileName)
                            put("mimeType", mimeType)
                            if (!subFolderId.isNullOrBlank()) put("parents", JSONArray().put(subFolderId))
                        }.toString()
                        val retryBody = MultipartBody.Builder()
                            .setType("multipart/related".toMediaType())
                            .addPart(fallbackMeta.toRequestBody("application/json; charset=utf-8".toMediaType()))
                            .addPart(bytes.toRequestBody(mimeType.toMediaType()))
                            .build()
                        val retryReq = Request.Builder()
                            .header("Authorization", "Bearer $accessToken")
                            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
                            .post(retryBody)
                            .build()
                        driveHttpClient.newCall(retryReq).execute().use { retryResp ->
                            val rBody = retryResp.body?.string().orEmpty()
                            if (!retryResp.isSuccessful) {
                                return@withContext Result.failure(
                                    IllegalStateException(
                                        buildFriendlyDriveError("Upload foto profil Drive gagal", retryResp.code, rBody)
                                    )
                                )
                            }
                            return@use JSONObject(rBody).optString("id").takeIf { it.isNotBlank() }
                                ?: return@withContext Result.failure(IllegalStateException("Drive tidak mengembalikan ID file foto profil."))
                        }
                    } else {
                        return@withContext Result.failure(
                            IllegalStateException(
                                buildFriendlyDriveError("Upload foto profil Drive gagal", resp.code, body)
                            )
                        )
                    }
                } else {
                    JSONObject(body).optString("id").takeIf { it.isNotBlank() }
                        ?: return@withContext Result.failure(IllegalStateException("Google Drive tidak mengembalikan ID file foto profil."))
                }
            }

            val permissionOk = grantAnyoneReadPermission(fileId, accessToken)
            val directImageUrl = "https://drive.google.com/uc?export=view&id=$fileId"
            val shareViewUrl = "https://drive.google.com/file/d/$fileId/view?usp=sharing"
            Result.success(
                DriveUploadResult(
                    fileId = fileId,
                    directImageUrl = directImageUrl,
                    shareViewUrl = shareViewUrl,
                    publicPermissionGranted = permissionOk,
                    folderPath = folderPath
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal mengunggah foto profil ke Google Drive Admin.", e))
        }
    }

    /**
     * Mengunggah atau memperbarui file paket sinkronisasi JSON Admin ke Google Drive
     * di dalam folder `cerdasfisika app` sehingga semua HP client dapat sinkron tanpa login Google.
     */
    suspend fun publishSyncBundleToDrive(
        accessToken: String,
        bundleJson: String,
        existingFileId: String? = null,
        accountEmail: String = ADMIN_DEFAULT_EMAIL,
        allowFallbackCreate: Boolean = true,
        skipExistingLookup: Boolean = false
    ): Result<DriveBundlePublishResult> = withContext(Dispatchers.IO) {
        try {
            val resolvedEmail = fetchAuthorizedDriveEmail(accessToken)
                ?.takeIf { it.isNotBlank() }
                ?: accountEmail.trim().ifBlank { ADMIN_DEFAULT_EMAIL }

            val rootFolderId = findOrCreateFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
                .getOrElse { return@withContext Result.failure(it) }

            val targetExistingId = if (skipExistingLookup) {
                existingFileId?.trim()?.takeIf { it.isNotBlank() }
            } else {
                existingFileId?.trim()?.takeIf { it.isNotBlank() }
                    ?: findFileInFolder(accessToken, SYNC_BUNDLE_FILE_NAME, rootFolderId).getOrNull()
            }

            val uploadBytes = bundleJson.toByteArray(Charsets.UTF_8)
                .toRequestBody("application/json; charset=utf-8".toMediaType())

            val metadataJson = JSONObject().apply {
                put("name", SYNC_BUNDLE_FILE_NAME)
                put("mimeType", "application/json")
                if (targetExistingId == null && !rootFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(rootFolderId))
                }
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(uploadBytes)
                .build()

            val reqBuilder = Request.Builder()
                .header("Authorization", "Bearer $accessToken")

            val request = if (targetExistingId != null) {
                reqBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files/$targetExistingId?uploadType=multipart&fields=id,name")
                    .patch(multipartBody)
                    .build()
            } else {
                reqBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
                    .post(multipartBody)
                    .build()
            }

            val uploadedId = driveHttpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (allowFallbackCreate &&
                        targetExistingId != null &&
                        shouldFallbackFromPatchToCreate(resp.code, body)
                    ) {
                        Log.w("GoogleDriveMediaManager", "PATCH bundle ($targetExistingId) failed HTTP ${resp.code}; creating new bundle file in $resolvedEmail Drive.")
                        return@withContext publishSyncBundleToDrive(
                            accessToken = accessToken,
                            bundleJson = bundleJson,
                            existingFileId = null,
                            accountEmail = resolvedEmail,
                            allowFallbackCreate = false,
                            skipExistingLookup = true
                        )
                    }
                    return@withContext Result.failure(
                        IllegalStateException(
                            buildFriendlyDriveError("Gagal publikasi paket ke Drive ($resolvedEmail)", resp.code, body)
                        )
                    )
                }
                JSONObject(body).optString("id").takeIf { it.isNotBlank() }
                    ?: return@withContext Result.failure(IllegalStateException("Drive tidak mengembalikan ID file paket sinkron."))
            }

            val permOk = grantAnyoneReadPermission(uploadedId, accessToken)
            Result.success(
                DriveBundlePublishResult(
                    fileId = uploadedId,
                    fileName = SYNC_BUNDLE_FILE_NAME,
                    downloadUrl = buildBundleDownloadUrl(uploadedId),
                    shareViewUrl = "https://drive.google.com/file/d/$uploadedId/view?usp=sharing",
                    accountEmail = resolvedEmail,
                    publicPermissionGranted = permOk
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal mempublikasikan paket sinkronisasi ke Drive.", e))
        }
    }

    /**
     * Mengunduh paket sinkron JSON publik dari Google Drive Admin tanpa membutuhkan login Google di HP client.
     */
    suspend fun downloadPublicDriveBundleJson(rawUrlOrId: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = rawUrlOrId.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Link sinkronisasi Google Drive Admin belum diatur."))
        }
        val driveId = extractGoogleDriveFileId(trimmed)
        val candidates = if (driveId != null) {
            listOf(
                "https://drive.google.com/uc?export=download&id=$driveId&confirm=t",
                "https://drive.usercontent.google.com/download?id=$driveId&export=download&confirm=t"
            )
        } else {
            listOf(trimmed)
        }

        var lastError = "Gagal mengunduh paket sinkronisasi dari Google Drive Admin."
        for (url in candidates) {
            try {
                val req = Request.Builder().url(url).get().build()
                driveHttpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        lastError = "Server Google Drive merespons kode ${resp.code}."
                        return@use
                    }
                    val trimmedBody = body.trimStart()
                    if (trimmedBody.startsWith("<") || trimmedBody.contains("<html", ignoreCase = true)) {
                        lastError = "File sinkronisasi Drive belum dibagikan publik (Siapa saja yang memiliki link)."
                        return@use
                    }
                    if (trimmedBody.startsWith("{")) {
                        return@withContext Result.success(body)
                    } else {
                        lastError = "Format file sinkronisasi bukan JSON valid."
                    }
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: lastError
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    /**
     * Mengunduh media (gambar/video) dari Google Drive atau URL HTTPS ke file cache deterministik.
     */
    suspend fun downloadRemoteMediaToFile(
        rawUrl: String,
        destDir: File,
        baseFileName: String
    ): File? = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return@withContext null
        val candidates = buildImageCandidateUrls(trimmed, context = null)
        destDir.mkdirs()

        for (candidateUrl in candidates) {
            val result = runCatching {
                val req = Request.Builder().url(candidateUrl).get().build()
                driveHttpClient.newCall(req).execute().use { resp ->
                    val body = resp.body ?: return@use null
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (!resp.isSuccessful || contentType.contains("text/html")) {
                        return@use null
                    }
                    val bytes = body.bytes()
                    if (bytes.isEmpty()) return@use null
                    // Guard against HTML login/error pages returned without text/html header
                    val head = bytes.take(32).toByteArray().toString(Charsets.UTF_8).trimStart()
                    if (head.startsWith("<!DOCTYPE", ignoreCase = true) || head.startsWith("<html", ignoreCase = true)) {
                        return@use null
                    }

                    val ext = when {
                        contentType.contains("png") -> "png"
                        contentType.contains("webp") -> "webp"
                        contentType.contains("gif") -> "gif"
                        contentType.contains("mp4") -> "mp4"
                        contentType.contains("jpeg") || contentType.contains("jpg") -> "jpg"
                        else -> MimeTypeMap.getFileExtensionFromUrl(candidateUrl)
                            ?.lowercase()
                            ?.takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif", "mp4") }
                            ?: "jpg"
                    }

                    val target = File(destDir, "$baseFileName.$ext")
                    val tmp = File(destDir, "${baseFileName}.$ext.tmp")
                    tmp.writeBytes(bytes)
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    target.takeIf { it.exists() && it.length() > 0L }
                }
            }.getOrNull()
            if (result != null) return@withContext result
        }
        null
    }

    private fun escapeDriveQueryLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    private fun findOrCreateFolder(
        accessToken: String,
        folderName: String,
        parentId: String?
    ): Result<String?> {
        return try {
            val safeName = escapeDriveQueryLiteral(folderName)
            val parentClause = if (!parentId.isNullOrBlank()) " and '$parentId' in parents" else ""
            val query = Uri.encode(
                "mimeType='application/vnd.google-apps.folder' and name='$safeName'$parentClause and trashed=false"
            )
            val searchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id)&spaces=drive")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            driveHttpClient.newCall(searchReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(
                        IllegalStateException(
                            buildFriendlyDriveError("Gagal mengakses folder Drive", resp.code, body)
                        )
                    )
                }
                val files = JSONObject(body).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val existingId = files.optJSONObject(0)?.optString("id").orEmpty()
                    if (existingId.isNotBlank()) return Result.success(existingId)
                }
            }

            val createJson = JSONObject().apply {
                put("name", folderName)
                put("mimeType", "application/vnd.google-apps.folder")
                if (!parentId.isNullOrBlank()) {
                    put("parents", JSONArray().put(parentId))
                }
            }.toString()
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id")
                .header("Authorization", "Bearer $accessToken")
                .post(createJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            driveHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(
                        IllegalStateException(
                            buildFriendlyDriveError("Gagal membuat folder Drive", resp.code, body)
                        )
                    )
                }
                Result.success(JSONObject(body).optString("id").takeIf { it.isNotBlank() })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal mengakses folder Google Drive.", e))
        }
    }

    private fun findFileInFolder(
        accessToken: String,
        fileName: String,
        parentId: String?
    ): Result<String?> {
        return try {
            val safeName = escapeDriveQueryLiteral(fileName)
            val parentClause = if (!parentId.isNullOrBlank()) " and '$parentId' in parents" else ""
            val query = Uri.encode("name='$safeName'$parentClause and trashed=false")
            val searchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id)&spaces=drive")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            driveHttpClient.newCall(searchReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(
                        IllegalStateException(
                            buildFriendlyDriveError("Gagal mencari berkas di Drive", resp.code, body)
                        )
                    )
                }
                val files = JSONObject(body).optJSONArray("files")
                val found = if (files != null && files.length() > 0) {
                    files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                Result.success(found)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal mencari berkas di Google Drive.", e))
        }
    }

    private fun grantAnyoneReadPermission(fileId: String, accessToken: String): Boolean {
        return runCatching {
            val permJson = JSONObject().apply {
                put("role", "reader")
                put("type", "anyone")
            }.toString()
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId/permissions")
                .header("Authorization", "Bearer $accessToken")
                .post(permJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            driveHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("GoogleDriveMediaManager", "grantAnyoneReadPermission gagal (${resp.code}) untuk fileId=$fileId")
                }
                resp.isSuccessful
            }
        }.getOrDefault(false)
    }

    private fun resolveMimeType(context: Context, uri: Uri, isVideo: Boolean): String {
        if (uri.scheme.equals("content", ignoreCase = true)) {
            context.contentResolver.getType(uri)?.let { return it }
        }
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString())?.lowercase().orEmpty()
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return if (isVideo) "video/mp4" else "image/jpeg"
    }

    private fun extensionFromMimeType(mimeType: String, isVideo: Boolean): String {
        val guessed = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.toMediaTypeOrNull()?.toString() ?: mimeType)
        if (!guessed.isNullOrBlank()) return guessed
        return when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            isVideo -> "mp4"
            else -> "jpg"
        }
    }
}
