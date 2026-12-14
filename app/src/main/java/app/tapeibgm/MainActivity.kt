package app.tapeibgm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.prepare()
        setContent {
            MaterialTheme(
                typography = pixelTypography(),
                colorScheme = darkColorScheme(
                    primary = Pal.Mint,
                    onPrimary = Pal.Bg,
                    secondary = Pal.Purple,
                    secondaryContainer = Pal.Card2,
                    onSecondaryContainer = Pal.Text,
                    background = Pal.Bg,
                    surface = Pal.Card,
                    onSurface = Pal.Text,
                    onBackground = Pal.Text,
                    surfaceVariant = Pal.Card2,
                    onSurfaceVariant = Pal.Muted
                )
            ) {
                ProvideTextStyle(TextStyle(fontFamily = PixelFont, letterSpacing = 0.sp)) {
                    Root()
                }
            }
        }
    }
}

/** サービスに操作を送る */
fun sendService(ctx: Context, action: String, seed: Long = 0L, ver: Int = 1, seg: Int = 0, mask: Long = -1L) {
    val i = Intent(ctx, PlayerService::class.java).setAction(action)
    if (action == PlayerService.ACTION_PLAY_SEED) {
        i.putExtra(PlayerService.EXTRA_SEED, seed)
        i.putExtra(PlayerService.EXTRA_VER, ver)
        i.putExtra(PlayerService.EXTRA_SEG, seg)
        i.putExtra(PlayerService.EXTRA_MASK, mask)
    }
    if (action == PlayerService.ACTION_PAUSE) {
        ctx.startService(i)
    } else {
        ContextCompat.startForegroundService(ctx, i)
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Updater.check() }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        sendService(ctx, PlayerService.ACTION_PLAY)
    }
    val onPlay: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && !Prefs.askedNotif &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Prefs.askedNotif = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            sendService(ctx, PlayerService.ACTION_PLAY)
        }
    }
    BackHandler(enabled = showSettings) { showSettings = false }
    Box(Modifier.fillMaxSize().background(Pal.Bg).systemBarsPadding()) {
        if (showSettings) {
            SettingsScreen(
                onBack = { showSettings = false },
                onPlaySeed = { seed, ver, seg, mask ->
                    sendService(ctx, PlayerService.ACTION_PLAY_SEED, seed, ver, seg, mask)
                    showSettings = false
                }
            )
        } else {
            HomeScreen(onPlay = onPlay, onSettings = { showSettings = true })
        }
    }
}
