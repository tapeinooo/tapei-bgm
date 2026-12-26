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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.withContext

/**
 * 共通ルール「アプリの更新」の画面の部品（このアプリではピクセルフォント・英語の表示に直したもの）。
 *  - UpdateBanner：新しい版があるときだけ出る知らせ（ホーム画面のいちばん上に置く）
 *  - UpdateSection：設定のいちばん上（タブより上）に置く。今の版と CHECK
 * 起動時に Updater.check() を IO スレッドで呼んでおく。ホームの UpdateBanner は英語（変更メモは出さない）、設定の UpdateSection は日本語で変更メモも出す。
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
    androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = DotGothicFont)) {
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
                if (p != null) "ダウンロード中 ${(p * 100).toInt()}%" else "新しい版 ${rel.tag}",
                color = Pal.Amber, fontSize = 13.sp, fontFamily = DotGothicFont, maxLines = 1, modifier = Modifier.weight(1f)
            )
            if (p == null) {
                PxChip("更新する", true, Pal.Amber, small = true) {
                    scope.launch {
                        progress = 0f
                        message = ""
                        try {
                            val f = withContext(Dispatchers.IO) { Updater.download(context, rel) { progress = it } }
                            if (!Updater.install(context, f)) message = "「この提供元のアプリを許可」をオンにして、もう一度「更新する」を押してください"
                        } catch (e: Exception) {
                            message = "失敗しました：${e.message}".take(80)
                        }
                        progress = null
                    }
                }
            }
        }
        if (rel.notes.isNotBlank()) {
            Text(
                rel.notes.trim(), color = Pal.Text, fontSize = 11.sp, fontFamily = DotGothicFont,
                lineHeight = 15.sp, maxLines = 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        val p2 = progress
        if (p2 != null) PxBar(p2, Pal.Amber)
        if (message.isNotEmpty()) Text(message, color = Pal.Muted, fontSize = 10.sp, fontFamily = DotGothicFont)
    }
}
}

/** 設定のいちばん上：今の版と更新の確認（日本語・DotGothic16。ホームの UpdateBanner も日本語で変更内容を出す） */
@Composable
fun UpdateSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val r by Updater.available.collectAsState()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }
    SetPanel(null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("版 v${BuildConfig.VERSION_NAME}", color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            SetChip(if (busy) "..." else "更新を確認", false) {
                if (!busy) {
                    scope.launch {
                        busy = true
                        status = "確認しています..."
                        val res = withContext(Dispatchers.IO) { Updater.check() }
                        status = if (res.startsWith("CHECK FAILED")) "確認できませんでした" else if (Updater.available.value == null) "いまの版が最新です" else ""
                        busy = false
                    }
                }
            }
        }
        if (status.isNotEmpty()) Text(status, color = Pal.Muted, fontSize = SetType.help, lineHeight = 20.sp)
        val rel = r
        if (rel != null) {
            Column(
                Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Amber).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val p = progress
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (p != null) "ダウンロード中 ${(p * 100).toInt()}%" else "新しい版 ${rel.tag}",
                        color = Pal.Amber, fontSize = SetType.body, fontWeight = FontWeight.Bold
                    )
                    if (p == null) {
                        SetChip("更新する", true, Pal.Amber, Modifier.fillMaxWidth()) {
                            scope.launch {
                                progress = 0f
                                message = ""
                                try {
                                    val f = withContext(Dispatchers.IO) { Updater.download(context, rel) { progress = it } }
                                    if (!Updater.install(context, f)) message = "この提供元のアプリを許可してから、もう一度「更新する」を押してください"
                                } catch (e: Exception) {
                                    message = "うまくいきませんでした：${e.message}".take(80)
                                }
                                progress = null
                            }
                        }
                    }
                }
                val p2 = progress
                if (p2 != null) PxBar(p2, Pal.Amber)
                if (message.isNotEmpty()) Text(message, color = Pal.Muted, fontSize = SetType.help, lineHeight = 20.sp)
                // 変更メモが長くても下のタブが隠れないように、高さを決めて中でスクロールする
                if (rel.notes.isNotBlank()) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 120.dp).verticalScroll(rememberScrollState())) {
                        Text(rel.notes.trim().take(600), color = Pal.Text, fontSize = SetType.help, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}
