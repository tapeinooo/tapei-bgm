package app.tapeibgm

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SectionTitle(text: String) {
    Text(text, color = Pal.Purple, fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onPlaySeed: (Long, Int, Int, Long) -> Unit) {
    var favs by remember { mutableStateOf(Prefs.favorites()) }
    var enabled by remember { mutableStateOf(Prefs.enabledFlavours8()) }
    var length by remember { mutableIntStateOf(Prefs.songLength) }
    var xfade by remember { mutableStateOf(Prefs.crossfade) }
    var sleepMin by remember { mutableIntStateOf(Prefs.sleepMinutes) }
    var vol by remember { mutableFloatStateOf(Prefs.volume) }
    var removed by remember { mutableStateOf<Pair<Int, Prefs.Fav>?>(null) }
    val sleepEnd by Engine.sleepEnd.collectAsState()
    val rev by Learn.rev.collectAsState()
    val aiStatus by AiDj.status.collectAsState()
    var aiOn by remember { mutableStateOf(Prefs.aiOn) }
    var aiKey by remember { mutableStateOf(Prefs.aiKey) }
    var aiModel by remember { mutableStateOf(Prefs.aiModel) }
    var confirmReset by remember { mutableStateOf(false) }
    var resetDone by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(sleepEnd) {
        while (sleepEnd > 0L) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    LaunchedEffect(resetDone) {
        if (resetDone) {
            delay(6000)
            resetDone = false
        }
    }
    LaunchedEffect(removed) {
        if (removed != null) {
            delay(6000)
            removed = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircleBtn(40.dp, Pal.Card, Pal.Border, onClick = onBack) {
                Text("←", color = Pal.Text, fontSize = 20.sp)
            }
            Text("設定", color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        UpdateSection()

        Panel {
            SectionTitle("ミニマルテクノの味")
            val rows = (0 until Fl9.N).chunked(2)
            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in row) {
                        val id = Fl9.ids[k]
                        Chip(Fl9.ja[k], enabled.contains(id)) {
                            val on = enabled.contains(id)
                            if (!(on && enabled.count { Fl9.has(it) } <= 1)) {
                                Prefs.setFlavour8Enabled(id, !on)
                                enabled = Prefs.enabledFlavours8()
                            }
                        }
                    }
                }
            }
            Text("オフにした味は、次に ⏭ を押したときや起動したときから流れません（区切りのない 1 本の流れで、味はゆっくり移り変わります）", color = Pal.Muted, fontSize = 11.sp)
        }

        Panel {
            SectionTitle("曲の長さ（昔の曲だけ）")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = listOf("短め", "ふつう", "長め")
                for (i in labels.indices) {
                    Chip(labels[i], length == i) {
                        length = i
                        Prefs.songLength = i
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("昔の曲が終わるときにクロスフェード", color = Pal.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = xfade,
                    onCheckedChange = {
                        xfade = it
                        Prefs.crossfade = it
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Pal.Mint, checkedThumbColor = Pal.Bg)
                )
            }
        }

        Panel {
            SectionTitle("おやすみタイマー")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val opts = listOf(0, 15, 30, 60, 90)
                for (m in opts) {
                    Chip(if (m == 0) "オフ" else "${m}分", sleepMin == m) {
                        sleepMin = m
                        Prefs.sleepMinutes = m
                        Engine.setSleepMinutes(m)
                        now = SystemClock.elapsedRealtime()
                    }
                }
            }
            if (sleepEnd > 0L) {
                val sec = ((sleepEnd - now) / 1000L).coerceAtLeast(0L)
                val mm = sec / 60L
                val ss = sec % 60L
                Text(
                    "残り ${mm}:${ss.toString().padStart(2, '0')}",
                    color = Pal.Mint, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
            }
        }

        Panel {
            SectionTitle("音量")
            Slider(
                value = vol,
                onValueChange = {
                    vol = it
                    Engine.setVolume(it)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Pal.Mint,
                    activeTrackColor = Pal.Mint,
                    inactiveTrackColor = Pal.Border
                )
            )
        }

        Panel {
            SectionTitle("AIのDJ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AIにまかせる（ためしに使う）", color = Pal.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = aiOn,
                    onCheckedChange = {
                        aiOn = it
                        Prefs.aiOn = it
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Pal.Mint, checkedThumbColor = Pal.Bg)
                )
            }
            OutlinedTextField(
                value = aiKey,
                onValueChange = {
                    aiKey = it
                    Prefs.aiKey = it
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("Gemini のキー", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Pal.Text,
                    unfocusedTextColor = Pal.Text,
                    focusedBorderColor = Pal.Mint,
                    unfocusedBorderColor = Pal.Border,
                    cursorColor = Pal.Mint,
                    focusedLabelColor = Pal.Mint,
                    unfocusedLabelColor = Pal.Muted
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in listOf("gemini-2.5-flash-lite", "gemini-2.5-flash")) {
                    Chip(m.removePrefix("gemini-"), aiModel == m) {
                        aiModel = m
                        Prefs.aiModel = m
                    }
                }
            }
            if (aiStatus.isNotEmpty()) Text(aiStatus, color = Pal.Muted, fontSize = 11.sp)
            Text("キーはこの端末の中だけに保存します。通信するのは、このAIと、更新の確認だけです。つながらないときは、ふだんの生成のまま流れます", color = Pal.Muted, fontSize = 11.sp)
        }

        Panel {
            SectionTitle("好み")
            val sm = if (rev >= 0) Learn.summary() else Pair<List<String>, List<String>>(emptyList(), emptyList())
            if (sm.first.isEmpty() && sm.second.isEmpty()) {
                Text("👍 👎 を押すと、少しずつ好みを覚えます（ときどき別の音も試します）", color = Pal.Muted, fontSize = 12.sp)
            }
            if (sm.first.isNotEmpty()) Text("好き：" + sm.first.joinToString("・"), color = Pal.Mint, fontSize = 12.sp)
            if (sm.second.isNotEmpty()) Text("苦手：" + sm.second.joinToString("・"), color = Pal.Purple, fontSize = 12.sp)
            if (confirmReset) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("好みをぜんぶ忘れますか？", color = Pal.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).border(1.dp, Pal.Border, CircleShape).clickable { confirmReset = false },
                        contentAlignment = Alignment.Center
                    ) { Text("✕", color = Pal.Muted, fontSize = 16.sp) }
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).border(1.dp, Pal.Mint, CircleShape).clickable {
                            Learn.reset()
                            confirmReset = false
                            resetDone = true
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("✓", color = Pal.Mint, fontSize = 16.sp) }
                }
            } else if (resetDone) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("リセットしました", color = Pal.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        "元に戻す ↩",
                        color = Pal.Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            Learn.undoReset()
                            resetDone = false
                        }.padding(6.dp)
                    )
                }
            } else {
                Chip("好みをリセット", false) { confirmReset = true }
            }
            val recent = if (rev >= 0) Learn.recent() else emptyList()
            if (recent.isNotEmpty()) {
                Text("最近の評価（✕ で取り消し）", color = Pal.Muted, fontSize = 11.sp)
                for (rc in recent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val txt = if (rc.kind == "lane") Names10.ja(rc.target) + (if (rc.sign > 0) " 👍" else " 👎") else rc.label
                        Text(txt, color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).clickable { Engine.undoRating(rc.id) },
                            contentAlignment = Alignment.Center
                        ) { Text("✕", color = Pal.Muted, fontSize = 15.sp) }
                    }
                }
            }
        }

        Panel {
            SectionTitle("お気に入り")
            if (favs.isEmpty()) {
                Text("★ を押すと、いま流れている状態を残せます", color = Pal.Muted, fontSize = 12.sp)
            }
            for (f in favs) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircleBtn(38.dp, Pal.Mint.copy(alpha = 0.15f), Pal.Mint, onClick = { onPlaySeed(f.seed, f.ver, f.seg, f.mask) }) {
                        TransportIcon(0, Pal.Mint, 16.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(f.title, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${f.genre} · ${f.date}", color = Pal.Muted, fontSize = 11.sp)
                    }
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                val idx = favs.indexOfFirst { it.seed == f.seed && it.ver == f.ver && it.seg == f.seg }
                                Prefs.removeFavorite(f.seed, f.ver, f.seg)
                                favs = Prefs.favorites()
                                removed = Pair(if (idx < 0) 0 else idx, f)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("✕", color = Pal.Muted, fontSize = 16.sp) }
                }
            }
            val r = removed
            if (r != null) {
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Pal.Card2)
                        .border(1.dp, Pal.Border, shape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { removed = null },
                        contentAlignment = Alignment.Center
                    ) { Text("✕", color = Pal.Muted, fontSize = 15.sp) }
                    Text("「${r.second.title}」を削除しました", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        "元に戻す ✓",
                        color = Pal.Mint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                Prefs.insertFavorite(r.first, r.second)
                                favs = Prefs.favorites()
                                removed = null
                            }
                            .padding(6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.size(2.dp))
        Text(
            "版 ${BuildConfig.VERSION_NAME}",
            color = Pal.Muted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
    }
}
