package com.example.depthwall.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.depthwall.data.PrefsManager
import com.example.depthwall.engine.DepthWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DepthWallScreen()
                }
            }
        }
    }
}

@Composable
fun DepthWallScreen() {
    val context = LocalContext.current
    val prefs = remember { PrefsManager(context) }
    val scope = rememberCoroutineScope()

    var hasAlbedo by remember { mutableStateOf(prefs.albedoFile.exists()) }
    var hasDepth by remember { mutableStateOf(prefs.depthFile.exists()) }
    var hasNormal by remember { mutableStateOf(prefs.normalFile.exists()) }

    var parallax by remember { mutableFloatStateOf(prefs.parallaxStrength) }
    var relight by remember { mutableFloatStateOf(prefs.relightStrength) }
    var invertDepth by remember { mutableStateOf(prefs.invertDepth) }
    var useManualHour by remember { mutableStateOf(prefs.useManualHour) }
    var manualHour by remember { mutableFloatStateOf(prefs.manualHour) }
    var statusMsg by remember { mutableStateOf("원본 이미지와 깊이 맵을 선택해 주세요.") }

    fun savePickedImage(uri: Uri?, target: File, onDone: () -> Unit) {
        if (uri == null) return
        scope.launch {
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            prefs.notifyAssetsUpdated()
            onDone()
        }
    }

    val pickAlbedo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        savePickedImage(uri, prefs.albedoFile) {
            hasAlbedo = true
            statusMsg = "원본 이미지가 저장되었습니다."
        }
    }
    val pickDepth = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        savePickedImage(uri, prefs.depthFile) {
            hasDepth = true
            statusMsg = "깊이 맵이 저장되었습니다."
        }
    }
    val pickNormal = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        savePickedImage(uri, prefs.normalFile) {
            hasNormal = true
            statusMsg = "노멀 맵이 저장되었습니다."
        }
    }

    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("DepthWall", style = MaterialTheme.typography.headlineMedium)
        Text(statusMsg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)

        HorizontalDivider()

        Text("1. 이미지 자산 업로드 (PNG 권장)", style = MaterialTheme.typography.titleMedium)

        Button(onClick = { pickAlbedo.launch(imageOnly) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (hasAlbedo) "원본 이미지 변경 (등록됨)" else "원본 이미지 선택 [필수]")
        }

        Button(onClick = { pickDepth.launch(imageOnly) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (hasDepth) "깊이 맵 변경 (등록됨)" else "깊이 맵 선택 [필수]")
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { pickNormal.launch(imageOnly) },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (hasNormal) "노멀 맵 변경 (등록됨)" else "노멀 맵 선택 [선택]")
            }
            if (hasNormal) {
                OutlinedButton(onClick = {
                    prefs.normalFile.delete()
                    prefs.notifyAssetsUpdated()
                    hasNormal = false
                    statusMsg = "노멀 맵을 제거했습니다. 깊이 맵 기반 법선으로 렌더링합니다."
                }) {
                    Text("제거")
                }
            }
        }

        HorizontalDivider()

        Text("2. 광원 및 원근 설정", style = MaterialTheme.typography.titleMedium)

        Text("기울기 원근 감도: ${"%.3f".format(parallax)}")
        Slider(
            value = parallax,
            onValueChange = {
                parallax = it
                prefs.parallaxStrength = it
            },
            valueRange = 0f..0.065f
        )

        Text("실시간 조명 반영 강도: ${(relight * 100).toInt()}%")
        Slider(
            value = relight,
            onValueChange = {
                relight = it
                prefs.relightStrength = it
            },
            valueRange = 0f..1f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("깊이 반전 (어두운 픽셀이 가까울 때 켜기)")
            Switch(
                checked = invertDepth,
                onCheckedChange = {
                    invertDepth = it
                    prefs.invertDepth = it
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("시간 수동 미리보기 (끄면 기기 시간 연동)")
            Switch(
                checked = useManualHour,
                onCheckedChange = {
                    useManualHour = it
                    prefs.useManualHour = it
                }
            )
        }

        if (useManualHour) {
            val h = manualHour.toInt()
            val m = ((manualHour - h) * 60).toInt()
            Text("미리보기 시각: %02d:%02d".format(h, m))
            Slider(
                value = manualHour,
                onValueChange = {
                    manualHour = it
                    prefs.manualHour = it
                },
                valueRange = 0f..23.95f
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { launchLiveWallpaperPicker(context) },
            enabled = hasAlbedo && hasDepth,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text("라이브 배경화면으로 적용")
        }
    }
}

private fun launchLiveWallpaperPicker(context: Context) {
    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
        putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, DepthWallpaperService::class.java)
        )
    }
    context.startActivity(intent)
}
