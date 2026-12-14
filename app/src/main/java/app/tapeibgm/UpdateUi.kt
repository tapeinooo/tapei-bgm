package app.tapeibgm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 共通ルール「アプリの更新」の画面の部品（このアプリではピクセルフォント・英語の表示に直したもの）。
 *  - UpdateBanner：新しい版があるときだけ出る知らせ（ホーム画面のいちばん上に置く）
 *  - UpdateSection：設定のいちばん上（タブより上）に置く。今の版と CHECK
 * 起動時に Updater.check() を IO スレッドで呼んでおく。GitHub の変更メモは日本語なので出さない。
 */

/** 新しい版があるときの知らせ。なければ何も出さない */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val r by Updater.available.collectAsState()
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }
    val rel = r ?: return
    Column(
        modifier
            .fillMaxWidth()
            .background(Pal.Black)
            .border(1.dp, Pal.Amber)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val p = progress
            Text(
                if (p != null) "DOWNLOADING ${(p * 100).toInt()}%" else "NEW VERSION ${rel.tag}",
                color = Pal.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f)
            )
            if (p == null) {
                PxChip("UPDATE", true, Pal.Amber, small = true) {
                    scope.launch {
                        progress = 0f
                        message = ""
                        try {
                            val f = withContext(Dispatchers.IO) { Updater.download(context, rel) { progress = it } }
                            if (!Updater.install(context, f)) message = "ALLOW INSTALL, THEN TAP UPDATE AGAIN"
                        } catch (e: Exception) {
                            message = "FAILED: ${e.message}".take(80)
                        }
                        progress = null
                    }
                }
            }
        }
        val p2 = progress
        if (p2 != null) PxBar(p2, Pal.Amber)
        if (message.isNotEmpty()) Text(message, color = Pal.Muted, fontSize = 8.sp)
    }
}

/** 設定のいちばん上：今の版と CHECK */
@Composable
fun UpdateSection() {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    PxPanel("UPDATE", accent = Pal.Amber) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("v${BuildConfig.VERSION_NAME}", color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            PxChip(if (busy) "..." else "CHECK", false, small = true) {
                if (!busy) {
                    scope.launch {
                        busy = true
                        status = "CHECKING..."
                        status = withContext(Dispatchers.IO) { Updater.check() }
                        busy = false
                    }
                }
            }
        }
        if (status.isNotEmpty()) Text(status, color = Pal.Muted, fontSize = 8.sp)
        UpdateBanner()
    }
}
