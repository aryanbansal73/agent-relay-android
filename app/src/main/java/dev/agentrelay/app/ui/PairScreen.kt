package dev.agentrelay.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.HubClient
import dev.agentrelay.app.data.PairingLink
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/** First run: one screen, one button. Scanning the dashboard's QR code is the whole setup. */
@Composable
fun PairScreen(initialLink: PairingLink?, onPaired: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pasting by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }

    fun pair(link: PairingLink) {
        if (busy) return
        busy = true; scanning = false; error = null
        scope.launch {
            try {
                val token = HubClient.redeem(link, Build.MODEL.take(60))
                Relay.session.save(link.hub, token)
                onPaired()
            } catch (e: Exception) {
                error = Relay.friendly(e)
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(initialLink) { initialLink?.let(::pair) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanning = true else error = "Camera access is off. You can paste the link from the dashboard instead."
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (scanning) {
            Text("Point at the QR code", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Muted("Dashboard → Settings → Connect a phone", Modifier.padding(bottom = 20.dp))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp))
                .border(2.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(24.dp))) {
                QrScanner { raw ->
                    val link = PairingLink.parse(raw)
                    if (link != null) pair(link) else error = "That QR code isn't from Agent Relay."
                }
            }
            TextButton(onClick = { scanning = false }, Modifier.padding(top = 12.dp)) { Text("Cancel") }
        } else {
            Logo()
            Spacer(Modifier.height(28.dp))
            Text("Your agents, in your pocket", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Muted("Approve work, watch it run and start new tasks from anywhere. Setup takes one scan.",
                Modifier.padding(horizontal = 8.dp))
            Spacer(Modifier.height(36.dp))
            if (busy) {
                CircularProgressIndicator()
                Muted("Connecting…", Modifier.padding(top = 12.dp))
            } else {
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scanning = true
                        else permission.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.QrCodeScanner, null)
                    Spacer(Modifier.size(10.dp))
                    Text("Scan QR code")
                }
                Spacer(Modifier.height(8.dp))
                if (pasting) {
                    OutlinedTextField(pasted, { pasted = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("relay://pair?…") }, label = { Text("Pairing link") })
                    Button(onClick = {
                        PairingLink.parse(pasted)?.let(::pair) ?: run { error = "That doesn't look like a pairing link." }
                    }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Connect") }
                } else {
                    TextButton(onClick = { pasting = true }) { Text("Paste a link instead") }
                }
            }
            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(it, color = LocalStatus.current.bad, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(32.dp))
            Muted("No dashboard yet? Run python -m relay serve on your computer, then python -m relay dashboard.",
                Modifier.padding(horizontal = 12.dp))
        }
    }
}

@Composable
fun Logo(size: Int = 64) {
    val on = MaterialTheme.colorScheme.onPrimary
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy((size / 16).dp)) {
            repeat(3) { r ->
                Row(horizontalArrangement = Arrangement.spacedBy((size / 16).dp)) {
                    repeat(3) { c ->
                        Box(Modifier.size((size / 8).dp).clip(CircleShape)
                            .background(if ((r * 3 + c) % 2 == 0) on else on.copy(alpha = 0.35f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun QrScanner(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    var done by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { executor.shutdown(); scanner.close() } }
    AndroidView(modifier = Modifier.fillMaxSize().background(Color.Black), factory = { ctx ->
        val view = PreviewView(ctx)
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                @androidx.camera.core.ExperimentalGetImage
                val media = proxy.image
                if (media == null || done) { proxy.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener { codes ->
                        codes.firstNotNullOfOrNull { it.rawValue }?.let { if (!done) { done = true; onCode(it) } }
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(context))
        view
    })
}
