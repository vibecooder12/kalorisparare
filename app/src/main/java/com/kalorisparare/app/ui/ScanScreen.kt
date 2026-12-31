package com.kalorisparare.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.R
import com.kalorisparare.app.domain.isBarcode
import zxingcpp.BarcodeReader
import java.util.concurrent.Executors

@Composable
fun ScanScreen(form: EntryForm.Scan, viewModel: DayViewModel) {
    val context = LocalContext.current
    val lookup by viewModel.lookup.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(context.mayUseCamera()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        allowed = it
        asked = true
    }

    LaunchedEffect(Unit) { if (!allowed && !asked) permission.launch(Manifest.permission.CAMERA) }
    // The permission may have been given in Android's settings in the meantime.
    LifecycleResumeEffect(Unit) {
        allowed = context.mayUseCamera()
        onPauseOrDispose {}
    }

    fun back() = viewModel.open(EntryForm.Food(form.meal))
    BackHandler(onBack = ::back)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.scan_barcode),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            val failed = lookup as? Lookup.Failed
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds(), contentAlignment = Alignment.Center) {
                if (allowed) {
                    Camera(
                        // Keeps the picture up but ignores barcodes while one is being looked up.
                        onBarcode = { if (lookup == Lookup.Idle) viewModel.lookUp(it, form.meal) },
                    )
                } else if (asked) {
                    CameraNeeded { permission.launch(Manifest.permission.CAMERA) }
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    failed != null -> LookupFailed(
                        onRetry = { viewModel.lookUp(failed.barcode, form.meal) },
                        onFillIn = { viewModel.fillInManually(failed.barcode, form.meal) },
                    )
                    lookup == Lookup.Loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Text(stringResource(R.string.scan_looking_up))
                    }
                    allowed -> Text(stringResource(R.string.scan_help))
                }
                TextButton(onClick = { viewModel.open(EntryForm.Search(form.meal)) }) {
                    Text(stringResource(R.string.type_barcode))
                }
            }
        }
    }
}

@Composable
private fun CameraNeeded(onAsk: () -> Unit) {
    val context = LocalContext.current
    CenteredColumn {
        Text(stringResource(R.string.camera_needed))
        Button(onClick = onAsk) { Text(stringResource(R.string.allow_camera)) }
        // Android stops showing the question after it has been declined twice.
        TextButton(onClick = {
            val app = Uri.fromParts("package", context.packageName, null)
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
        }) { Text(stringResource(R.string.open_settings)) }
    }
}

@Composable
private fun CenteredColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 480.dp).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun Camera(onBarcode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    var failed by remember { mutableStateOf(false) }
    var lightOn by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context) }

    DisposableEffect(owner) {
        val mainThread = ContextCompat.getMainExecutor(context)
        val background = Executors.newSingleThreadExecutor()
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        // The default of 640x480 is too coarse for narrow bars.
        controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
            )
            .build()
        controller.setImageAnalysisAnalyzer(
            background,
            BarcodeAnalyzer { code -> mainThread.execute { currentOnBarcode(code) } },
        )
        controller.initializationFuture.addListener({
            failed = runCatching { !controller.hasCamera(controller.cameraSelector) }.getOrDefault(true)
        }, mainThread)
        controller.bindToLifecycle(owner)
        val lightObserver = Observer<Int> { lightOn = it == TorchState.ON }
        controller.torchState.observe(owner, lightObserver)
        onDispose {
            controller.torchState.removeObserver(lightObserver)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            background.shutdown()
        }
    }

    if (failed) {
        CenteredColumn { Text(stringResource(R.string.camera_failed)) }
        return
    }
    AndroidView(
        factory = { PreviewView(it).apply { this.controller = controller } },
        modifier = Modifier.fillMaxSize(),
    )
    Box(Modifier.size(width = 300.dp, height = 170.dp).border(3.dp, Color.White, RoundedCornerShape(16.dp)))

    if (controller.cameraInfo?.hasFlashUnit() == true) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
            Button(onClick = { controller.enableTorch(!lightOn) }) {
                Text(stringResource(if (lightOn) R.string.light_off else R.string.light_on))
            }
        }
    }
}

/** Reports a barcode once it has been read the same way twice in a row, since single frames can be misread. */
private class BarcodeAnalyzer(private val onBarcode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = productBarcodeReader()
    private var previous: String? = null

    override fun analyze(image: ImageProxy) {
        val code = image.use { reader.read(it) }.firstNotNullOfOrNull { it.text?.takeIf(::isBarcode) } ?: return
        if (code == previous) onBarcode(code)
        previous = code
    }
}

fun productBarcodeReader() = BarcodeReader(
    BarcodeReader.Options().apply {
        formats = setOf(BarcodeReader.Format.EAN_13, BarcodeReader.Format.EAN_8, BarcodeReader.Format.UPC_A)
        tryHarder = true
        tryRotate = true
        // Also looks at a smaller copy, which helps with blurry pictures and barcodes held close to the camera.
        tryDownscale = true
    },
)

private fun Context.mayUseCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
