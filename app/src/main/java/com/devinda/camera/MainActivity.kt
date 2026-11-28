package com.devinda.camera

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.devinda.camera.ui.theme.CameraTheme
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CameraTheme {
                CameraShareApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraShareApp() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackBarHostState = remember { SnackbarHostState() }

    val shareChooserTitle = stringResource(R.string.share_photo_chooser_title)
    val shareUnavailableMessage = stringResource(R.string.share_unavailable)
    val photoCaptureFailedMessage = stringResource(R.string.photo_capture_failed)
    val cameraUnavailableMessage = stringResource(R.string.camera_unavailable)
    val cameraPermissionDeniedMessage = stringResource(R.string.camera_permission_denied)

    var pendingPhotoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var capturedImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun showMessage(message: String) {
        coroutineScope.launch {
            snackBarHostState.showSnackbar(message)
        }
    }

    fun openShareSheet(uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(null, uri)
        }
        val chooser = Intent.createChooser(shareIntent, shareChooserTitle)
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            showMessage(shareUnavailableMessage)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val photoUri = pendingPhotoUri
        pendingPhotoUri = null
        if (success && photoUri != null) {
            capturedImageUri = photoUri
            openShareSheet(uri = photoUri)
        } else if (photoUri != null) {
            // Remove unused temporary file if capture was canceled or failed.
            runCatching { context.contentResolver.delete(photoUri, null, null) }
        }
    }

    fun launchCamera() {
        val photoUri = try {
            createTempPhotoUri(context)
        } catch (_: IOException) {
            showMessage(photoCaptureFailedMessage)
            return
        }

        pendingPhotoUri = photoUri
        try {
            takePictureLauncher.launch(photoUri)
        } catch (_: ActivityNotFoundException) {
            pendingPhotoUri = null
            runCatching { context.contentResolver.delete(photoUri, null, null) }
            showMessage(cameraUnavailableMessage)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCamera()
        } else {
            showMessage(cameraPermissionDeniedMessage)
        }
    }

    fun handleTakePhotoClick() {
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCameraPermission) {
            launchCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = stringResource(R.string.app_name)) }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackBarHostState) }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            CameraShareContent(
                capturedImageUri = capturedImageUri,
                onTakePhotoClick = { handleTakePhotoClick() },
                onSharePhotoClick = {
                    capturedImageUri?.let { openShareSheet(it) }
                }
            )
        }
    }
}

private sealed interface PreviewLoadState {
    data object Empty : PreviewLoadState
    data object Loading : PreviewLoadState
    data class Loaded(val bitmap: ImageBitmap) : PreviewLoadState
    data object Error : PreviewLoadState
}

@Composable
private fun CameraShareContent(
    capturedImageUri: Uri?,
    onSharePhotoClick: () -> Unit,
    onTakePhotoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewState by produceState<PreviewLoadState>(
        initialValue = if (capturedImageUri == null) PreviewLoadState.Empty else PreviewLoadState.Loading,
        key1 = capturedImageUri
    ) {
        if (capturedImageUri == null) {
            value = PreviewLoadState.Empty
            return@produceState
        }
        value = PreviewLoadState.Loading
        val bitmap = decodePreviewBitmap(context, capturedImageUri)
        value = if (bitmap != null) {
            PreviewLoadState.Loaded(bitmap)
        } else {
            PreviewLoadState.Error
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhotoPreviewCard(
            previewState = previewState,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .aspectRatio(3f / 4f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onTakePhotoClick,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .height(52.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_camera),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.take_photo))
        }

        AnimatedVisibility(
            visible = capturedImageUri != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSharePhotoClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .height(52.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.share_photo))
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewCard(
    previewState: PreviewLoadState,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when (previewState) {
                PreviewLoadState.Empty -> PreviewPlaceholder(
                    title = stringResource(R.string.preview_placeholder_title),
                    subtitle = stringResource(R.string.preview_placeholder_subtitle)
                )

                PreviewLoadState.Loading -> CircularProgressIndicator()

                is PreviewLoadState.Loaded -> Image(
                    bitmap = previewState.bitmap,
                    contentDescription = stringResource(R.string.captured_photo_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                PreviewLoadState.Error -> PreviewPlaceholder(
                    title = stringResource(R.string.photo_load_failed),
                    subtitle = stringResource(R.string.preview_placeholder_subtitle)
                )
            }
        }
    }
}

@Composable
private fun PreviewPlaceholder(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_camera),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

@Throws(IOException::class)
private fun createTempPhotoUri(context: Context): Uri {
    val photosDir = File(context.cacheDir, "photos").apply {
        if (!exists() && !mkdirs()) {
            throw IOException("Failed to create cache photos directory")
        }
    }
    val photoFile = File.createTempFile("photo_", ".jpg", photosDir)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

private suspend fun decodePreviewBitmap(context: Context, uri: Uri): ImageBitmap? =
    withContext(Dispatchers.IO) {
        try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxDimension = 1600
                val width = info.size.width
                val height = info.size.height
                if (width > maxDimension || height > maxDimension) {
                    val scale = minOf(
                        maxDimension.toFloat() / width,
                        maxDimension.toFloat() / height
                    )
                    decoder.setTargetSize(
                        (width * scale).roundToInt().coerceAtLeast(1),
                        (height * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }.asImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

@Preview(showBackground = true)
@Composable
private fun CameraShareContentPreview() {
    CameraTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CameraShareContent(
                capturedImageUri = null,
                onTakePhotoClick = {},
                onSharePhotoClick = {}
            )
        }
    }
}
