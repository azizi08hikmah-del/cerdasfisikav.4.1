package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MaterialMediaListCodec
import com.example.sync.DriveAuthOutcome
import com.example.sync.DriveMediaFolder
import com.example.sync.GoogleDriveMediaManager
import com.example.sync.LocalSyncClient
import kotlinx.coroutines.launch

@Composable
fun CloudMediaUploadSection(
    mediaUri: String,
    onMediaUriChange: (String) -> Unit,
    isVideo: Boolean,
    fieldLabel: String,
    pickButtonLabel: String,
    onNotify: (String) -> Unit,
    testTagPrefix: String = "cloud_media",
    showImagePreview: Boolean = !isVideo,
    driveFolder: DriveMediaFolder = DriveMediaFolder.MATERI,
    classLevelCode: String = "UMUM",
    enableDriveUpload: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isUploading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingLocalUri by remember { mutableStateOf<String?>(null) }

    val targetFolderLabel = "${GoogleDriveMediaManager.ROOT_FOLDER_NAME}/${driveFolder.subfolderName}"

    fun executeDriveUpload(sourceUri: String, accessToken: String) {
        scope.launch {
            isUploading = true
            statusText = "Mengunggah ${if (isVideo) "video" else "gambar"} ke Drive ($targetFolderLabel)..."
            val result = GoogleDriveMediaManager.uploadLocalOrContentMediaToDrive(
                context = context,
                mediaUriString = sourceUri,
                accessToken = accessToken,
                isVideo = isVideo,
                targetFolder = driveFolder,
                classLevelCode = classLevelCode
            )
            isUploading = false
            result.onSuccess { uploaded ->
                onMediaUriChange(uploaded.directImageUrl)
                statusText = if (uploaded.publicPermissionGranted) {
                    "Tersimpan di Google Drive (${uploaded.folderPath}) & siap diunduh client."
                } else {
                    "Terunggah ke ${uploaded.folderPath} (periksa izin berbagi Drive jika perlu)."
                }
                onNotify(statusText!!)
            }.onFailure { err ->
                statusText = err.localizedMessage ?: "Upload Google Drive gagal. File lokal tetap siap via Server Lokal Offline."
                onNotify(statusText!!)
            }
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val activity = GoogleDriveMediaManager.findActivity(context) ?: return@rememberLauncherForActivityResult
        val targetUri = pendingLocalUri
        pendingLocalUri = null
        val tokenRes = GoogleDriveMediaManager.extractTokenFromConsentResult(activity, activityResult.data)
        tokenRes.onSuccess { token ->
            if (!targetUri.isNullOrBlank()) {
                executeDriveUpload(targetUri, token)
            }
        }.onFailure { err ->
            isUploading = false
            val msg = err.localizedMessage ?: "Izin Google Drive dibatalkan. Media tersimpan secara lokal."
            statusText = msg
            onNotify(msg)
        }
    }

    fun startDriveUploadFlow(sourceUri: String, autoTriggered: Boolean = false) {
        if (!enableDriveUpload) return
        val activity = GoogleDriveMediaManager.findActivity(context)
        if (activity == null) {
            if (!autoTriggered) {
                onNotify("Activity tidak tersedia untuk otorisasi Google Drive Admin.")
            }
            return
        }
        if (!LocalSyncClient.isNetworkOnline(context)) {
            val msg = "Offline: file disimpan lokal & akan ikut terkirim lewat Sinkron Server Lokal."
            statusText = msg
            onNotify(msg)
            return
        }
        scope.launch {
            isUploading = true
            statusText = "Memeriksa izin Google Drive Admin (${GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL})..."
            when (
                val outcome = GoogleDriveMediaManager.requestDriveAuthorization(
                    activity = activity,
                    targetAccountEmail = GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL,
                    allowFallbackAnyAccount = false
                )
            ) {
                is DriveAuthOutcome.Authorized -> {
                    executeDriveUpload(sourceUri, outcome.accessToken)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    if (autoTriggered) {
                        isUploading = false
                        statusText = "Disimpan lokal di perangkat (siap disinkron lewat Server Lokal, atau ketuk Upload ke Drive Admin)."
                    } else {
                        pendingLocalUri = sourceUri
                        isUploading = false
                        statusText = "Pilih akun Admin (${GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL}) & setujui akses Drive..."
                        consentLauncher.launch(IntentSenderRequest.Builder(outcome.intentSender).build())
                    }
                }
                is DriveAuthOutcome.Failed -> {
                    isUploading = false
                    statusText = "Disimpan lokal di perangkat (siap disinkron lewat Server Lokal, atau tempel link Drive)."
                    if (!autoTriggered) {
                        onNotify(outcome.message)
                    }
                }
            }
        }
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            val savedLocal = copyPickedMediaToInternalStorage(
                context = context,
                sourceUri = uri,
                extension = if (isVideo) "mp4" else "jpg"
            )
            if (savedLocal != null) {
                onMediaUriChange(savedLocal)
                if (!enableDriveUpload) {
                    statusText = "File tersimpan langsung di penyimpanan HP (ROM)."
                    onNotify(statusText!!)
                } else if (LocalSyncClient.isNetworkOnline(context)) {
                    startDriveUploadFlow(savedLocal, autoTriggered = true)
                } else {
                    statusText = "Tersimpan lokal (siap disinkron lewat Server Lokal Offline)."
                    onNotify("Media tersimpan lokal. Aktifkan internet untuk upload ke Google Drive Admin.")
                }
            } else {
                onNotify("Gagal membaca/menyalin file yang dipilih.")
            }
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    val openDriveDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    val isDriveLink = remember(mediaUri) {
        GoogleDriveMediaManager.extractGoogleDriveFileId(mediaUri) != null
    }
    val isLocalFile = remember(mediaUri) {
        mediaUri.trim().startsWith("file://", ignoreCase = true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = mediaUri,
            onValueChange = { raw ->
                val trimmed = raw.trim()
                val normalized = if (!isVideo && GoogleDriveMediaManager.extractGoogleDriveFileId(trimmed) != null) {
                    GoogleDriveMediaManager.normalizeShareableMediaUrl(trimmed)
                } else {
                    raw
                }
                onMediaUriChange(normalized)
            },
            label = { Text(fieldLabel) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val mimeFilter = if (isVideo) arrayOf("video/*") else arrayOf("image/*")
                    openDriveDocLauncher.launch(mimeFilter)
                },
                enabled = !isUploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_drive_pick_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("File / Drive", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = {
                    val mediaType = if (isVideo) {
                        ActivityResultContracts.PickVisualMedia.VideoOnly
                    } else {
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    }
                    pickMediaLauncher.launch(PickVisualMediaRequest(mediaType))
                },
                enabled = !isUploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_pick_button")
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Rounded.VideoLibrary else Icons.Rounded.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(pickButtonLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }

        if (enableDriveUpload && isLocalFile) {
            OutlinedButton(
                onClick = { startDriveUploadFlow(mediaUri) },
                enabled = !isUploading,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_drive_upload_button")
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload ke Google Drive Admin ($targetFolderLabel)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        val effectiveNote = statusText ?: when {
            !enableDriveUpload && isLocalFile -> "File tersimpan lokal di memori HP (tanpa akun Google)."
            isDriveLink -> "Tautan Google Drive aktif ($targetFolderLabel) — otomatis diunduh siswa sesuai kelas."
            enableDriveUpload && isLocalFile -> "File tersimpan di perangkat ini — ikut terkirim via Sinkron Server Lokal Offline, atau ketuk 'Upload ke Google Drive Admin'."
            else -> null
        }

        if (!effectiveNote.isNullOrBlank()) {
            Surface(
                color = if (isDriveLink) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isDriveLink) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = if (isDriveLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = effectiveNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDriveLink) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (showImagePreview && mediaUri.isNotBlank()) {
            ZoomableMediaImage(
                imageUri = mediaUri,
                contentDescription = "Pratinjau gambar",
                title = "Pratinjau Gambar",
                showZoomHint = true,
                tagName = "${testTagPrefix}_preview"
            )
        }
    }
}

/**
 * Multi-item media uploader supporting >1 image or >1 video per material,
 * with File/Google Drive SAF browser (`OpenDocument`), Galeri picker, URL input, and automatic Drive sharing.
 */
@Composable
fun MultiMediaUploadSection(
    encodedMediaUris: String,
    onEncodedMediaUrisChange: (String) -> Unit,
    draftUrl: String,
    onDraftUrlChange: (String) -> Unit,
    isVideo: Boolean,
    sectionTitle: String,
    fieldLabel: String,
    addUrlButtonLabel: String,
    onNotify: (String) -> Unit,
    testTagPrefix: String,
    driveFolder: DriveMediaFolder = DriveMediaFolder.MATERI,
    classLevelCode: String = "UMUM",
    enableDriveUpload: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val mediaList = remember(encodedMediaUris) { MaterialMediaListCodec.decode(encodedMediaUris) }
    val latestEncoded by rememberUpdatedState(encodedMediaUris)
    val latestOnChange by rememberUpdatedState(onEncodedMediaUrisChange)

    var isUploading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingLocalUri by remember { mutableStateOf<String?>(null) }

    val targetFolderLabel = "${GoogleDriveMediaManager.ROOT_FOLDER_NAME}/${driveFolder.subfolderName}"

    fun updateList(next: List<String>) {
        latestOnChange(MaterialMediaListCodec.encode(next))
    }

    fun appendItem(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val normalized = if (!isVideo && GoogleDriveMediaManager.extractGoogleDriveFileId(trimmed) != null) {
            GoogleDriveMediaManager.normalizeShareableMediaUrl(trimmed)
        } else {
            trimmed
        }
        val current = MaterialMediaListCodec.decode(latestEncoded)
        updateList(current + normalized)
        return normalized
    }

    fun replaceItem(oldUri: String, newUri: String) {
        val current = MaterialMediaListCodec.decode(latestEncoded)
        val updated = if (current.any { it == oldUri }) {
            current.map { if (it == oldUri) newUri else it }
        } else {
            current + newUri
        }
        updateList(updated)
    }

    fun removeItemAt(index: Int) {
        val current = MaterialMediaListCodec.decode(latestEncoded).toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            updateList(current)
        }
    }

    fun executeDriveUpload(sourceUri: String, accessToken: String) {
        scope.launch {
            isUploading = true
            statusText = "Mengunggah ${if (isVideo) "video" else "gambar"} ke Drive ($targetFolderLabel)..."
            val result = GoogleDriveMediaManager.uploadLocalOrContentMediaToDrive(
                context = context,
                mediaUriString = sourceUri,
                accessToken = accessToken,
                isVideo = isVideo,
                targetFolder = driveFolder,
                classLevelCode = classLevelCode
            )
            isUploading = false
            result.onSuccess { uploaded ->
                replaceItem(sourceUri, uploaded.directImageUrl)
                statusText = if (uploaded.publicPermissionGranted) {
                    "Tersimpan di Google Drive (${uploaded.folderPath}) & ditambahkan ke daftar."
                } else {
                    "Terunggah ke ${uploaded.folderPath} (periksa izin berbagi Drive jika perlu)."
                }
                onNotify(statusText!!)
            }.onFailure { err ->
                statusText = err.localizedMessage ?: "Upload Google Drive gagal. File lokal tetap ada di daftar."
                onNotify(statusText!!)
            }
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val activity = GoogleDriveMediaManager.findActivity(context) ?: return@rememberLauncherForActivityResult
        val targetUri = pendingLocalUri
        pendingLocalUri = null
        val tokenRes = GoogleDriveMediaManager.extractTokenFromConsentResult(activity, activityResult.data)
        tokenRes.onSuccess { token ->
            if (!targetUri.isNullOrBlank()) {
                executeDriveUpload(targetUri, token)
            }
        }.onFailure { err ->
            isUploading = false
            val msg = err.localizedMessage ?: "Izin Google Drive dibatalkan. Media tersimpan lokal."
            statusText = msg
            onNotify(msg)
        }
    }

    fun startDriveUploadFlow(sourceUri: String, autoTriggered: Boolean = false) {
        if (!enableDriveUpload) return
        val activity = GoogleDriveMediaManager.findActivity(context)
        if (activity == null) {
            if (!autoTriggered) {
                onNotify("Activity tidak tersedia untuk otorisasi Google Drive Admin.")
            }
            return
        }
        if (!LocalSyncClient.isNetworkOnline(context)) {
            val msg = "Offline: file disimpan lokal di daftar & ikut terkirim via Server Lokal."
            statusText = msg
            onNotify(msg)
            return
        }
        scope.launch {
            isUploading = true
            statusText = "Memeriksa izin Google Drive Admin (${GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL})..."
            when (
                val outcome = GoogleDriveMediaManager.requestDriveAuthorization(
                    activity = activity,
                    targetAccountEmail = GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL,
                    allowFallbackAnyAccount = false
                )
            ) {
                is DriveAuthOutcome.Authorized -> executeDriveUpload(sourceUri, outcome.accessToken)
                is DriveAuthOutcome.NeedsResolution -> {
                    if (autoTriggered) {
                        isUploading = false
                        statusText = "Ditambahkan ke daftar (lokal). Ketuk ikon awan di item untuk unggah ke Drive Admin."
                    } else {
                        pendingLocalUri = sourceUri
                        isUploading = false
                        statusText = "Pilih akun Admin (${GoogleDriveMediaManager.ADMIN_DEFAULT_EMAIL}) & setujui akses Drive..."
                        consentLauncher.launch(IntentSenderRequest.Builder(outcome.intentSender).build())
                    }
                }
                is DriveAuthOutcome.Failed -> {
                    isUploading = false
                    statusText = "Ditambahkan ke daftar (lokal). Siap disinkron via Server Lokal."
                    if (!autoTriggered) {
                        onNotify(outcome.message)
                    }
                }
            }
        }
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            val savedLocal = copyPickedMediaToInternalStorage(
                context = context,
                sourceUri = uri,
                extension = if (isVideo) "mp4" else "jpg"
            )
            if (savedLocal != null) {
                appendItem(savedLocal)
                if (!enableDriveUpload) {
                    statusText = "File tersimpan lokal di memori HP."
                    onNotify(statusText!!)
                } else if (LocalSyncClient.isNetworkOnline(context)) {
                    startDriveUploadFlow(savedLocal, autoTriggered = true)
                } else {
                    statusText = "Ditambahkan ke daftar (lokal). Aktifkan internet untuk upload ke Drive."
                    onNotify("Media ditambahkan lokal. Aktifkan internet untuk upload ke Google Drive Admin.")
                }
            } else {
                onNotify("Gagal menyalin file yang dipilih.")
            }
        }
    }

    val pickVisualLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }
    val openDriveDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.VideoLibrary else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (mediaList.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${mediaList.size} item",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (mediaList.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mediaList.forEachIndexed { idx, uri ->
                        val isDrive = GoogleDriveMediaManager.extractGoogleDriveFileId(uri) != null
                        val isLocal = uri.trim().startsWith("file://", ignoreCase = true)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_item_$idx")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "${if (isVideo) "Video" else "Gambar"} ${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                isDrive -> "Google Drive"
                                                isLocal -> "File Lokal"
                                                else -> "Tautan URL"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDrive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = uri,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (enableDriveUpload && isLocal) {
                                        IconButton(
                                            onClick = { startDriveUploadFlow(uri) },
                                            enabled = !isUploading,
                                            modifier = Modifier.testTag("${testTagPrefix}_item_upload_$idx")
                                        ) {
                                            Icon(
                                                Icons.Rounded.CloudUpload,
                                                contentDescription = "Upload ${if (isVideo) "Video" else "Gambar"} ${idx + 1} ke Drive",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { removeItemAt(idx) },
                                        enabled = !isUploading,
                                        modifier = Modifier.testTag("${testTagPrefix}_item_delete_$idx")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Hapus ${if (isVideo) "Video" else "Gambar"} ${idx + 1}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                if (!isVideo) {
                                    ZoomableMediaImage(
                                        imageUri = uri,
                                        contentDescription = "Pratinjau Gambar ${idx + 1}",
                                        title = "Gambar ${idx + 1}",
                                        showZoomHint = true,
                                        tagName = "${testTagPrefix}_preview_$idx"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val mimeFilter = if (isVideo) arrayOf("video/*") else arrayOf("image/*")
                        openDriveDocLauncher.launch(mimeFilter)
                    },
                    enabled = !isUploading,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_drive_pick_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("File / Google Drive", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val mediaType = if (isVideo) {
                            ActivityResultContracts.PickVisualMedia.VideoOnly
                        } else {
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        }
                        pickVisualLauncher.launch(PickVisualMediaRequest(mediaType))
                    },
                    enabled = !isUploading,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_pick_button")
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.PlayCircle else Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Galeri HP", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedTextField(
                value = draftUrl,
                onValueChange = onDraftUrlChange,
                label = { Text(fieldLabel) },
                placeholder = { Text(if (isVideo) "Tempel link YouTube / Drive / MP4..." else "Tempel URL gambar / Google Drive...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_input")
            )

            FilledTonalButton(
                onClick = {
                    val added = appendItem(draftUrl)
                    if (added.isNotEmpty()) {
                        onDraftUrlChange("")
                        statusText = "${if (isVideo) "Video" else "Gambar"} ditambahkan ke daftar."
                    }
                },
                enabled = draftUrl.trim().isNotBlank() && !isUploading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_add_url_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(addUrlButtonLabel)
            }

            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!statusText.isNullOrBlank()) {
                Text(
                    text = statusText!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun MultiSimulationLinksSection(
    encodedSimulationUrls: String,
    onEncodedSimulationUrlsChange: (String) -> Unit,
    draftUrl: String,
    onDraftUrlChange: (String) -> Unit,
    testTagPrefix: String = "admin_material_sim"
) {
    val simList = remember(encodedSimulationUrls) { MaterialMediaListCodec.decode(encodedSimulationUrls) }
    val latestEncoded by rememberUpdatedState(encodedSimulationUrls)
    val latestOnChange by rememberUpdatedState(onEncodedSimulationUrlsChange)

    fun updateList(next: List<String>) {
        latestOnChange(MaterialMediaListCodec.encode(next))
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Link Simulasi Virtual (Bisa > 1)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (simList.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${simList.size} link",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (simList.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    simList.forEachIndexed { idx, url ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_item_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = "Simulasi ${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val next = simList.toMutableList()
                                        next.removeAt(idx)
                                        updateList(next)
                                    },
                                    modifier = Modifier.testTag("${testTagPrefix}_item_delete_$idx")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus Simulasi ${idx + 1}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draftUrl,
                onValueChange = onDraftUrlChange,
                label = { Text("Link Simulasi Virtual (PhET / Web)") },
                placeholder = { Text("https://phet.colorado.edu/...") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_input")
            )

            FilledTonalButton(
                onClick = {
                    val trimmed = draftUrl.trim()
                    if (trimmed.isNotEmpty()) {
                        val current = MaterialMediaListCodec.decode(latestEncoded)
                        updateList(current + trimmed)
                        onDraftUrlChange("")
                    }
                },
                enabled = draftUrl.trim().isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_add_url_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tambah Link Simulasi")
            }
        }
    }
}
