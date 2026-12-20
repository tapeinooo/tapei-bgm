package app.tapeibgm

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class PoolUndo(val key: String, val prevSign: Int, val wasRated: Boolean)

/** 設定の行の右に置く小さな四角いアイコンボタン */
@Composable
private fun IconSq(icon: Array<String>, color: Color, onClick: () -> Unit, on: Boolean = false, flipY: Boolean = false, size: Int = 28) {
    PxBtn(onClick, Modifier.size(size.dp), bg = if (on) color.copy(alpha = 0.3f) else Pal.Black, border = if (on) color else Pal.Border) {
        PixIcon(icon, if (on) color else Pal.Muted, (size - 12).dp, flipY)
    }
}

@Composable
private fun Hint(text: String, color: Color = Pal.Muted) {
    Text(text, color = color, fontSize = 8.sp)
}

/** その音への直接の評価をすべて外す（取り消しながら） */
private fun clearKey(key: String) {
    var guard = 0
    while (guard < 6) {
        val id = Learn.laneRecId(key)
        if (id == 0) break
        Engine.undoRating(id)
        guard++
    }
}

/** 日時（まだなら「まだ」） */
private fun fmtTime(ms: Long): String =
    if (ms <= 0L) "まだ" else SimpleDateFormat("M月d日 HH:mm", Locale.JAPAN).format(Date(ms))

/** 設定は日本語（DotGothic16）。ホームだけが英語・Silkscreen */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPlaySeed: (Long, Int, Int, Long) -> Unit) {
    ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontFamily = DotGothicFont, letterSpacing = 0.sp))) {
        SettingsBody(onBack, onPlaySeed)
    }
}

/** 設定：上に 更新、その下にタブ（再生 / 好み / AI / 保存 / アプリ）。最後に開いたタブを覚える */
@Composable
private fun SettingsBody(onBack: () -> Unit, onPlaySeed: (Long, Int, Int, Long) -> Unit) {
    var tab by remember { mutableIntStateOf(Prefs.settingsTab.coerceIn(0, 4)) }
    var favs by remember { mutableStateOf(Prefs.favorites()) }
    var enabled by remember { mutableStateOf(Prefs.enabledFlavours8()) }
    var length by remember { mutableIntStateOf(Prefs.songLength) }
    var melodyOn by remember { mutableStateOf(Prefs.melodyOn) }
    var sceneLen by remember { mutableIntStateOf(Prefs.sceneLen) }
    var recMask by remember { mutableIntStateOf(Prefs.recipeMask17) }
    var xfade by remember { mutableStateOf(Prefs.crossfade) }
    var sleepMin by remember { mutableIntStateOf(Prefs.sleepMinutes) }
    var vol by remember { mutableFloatStateOf(Prefs.volume) }
    var bassLv by remember { mutableIntStateOf(Prefs.bassLevel) }
    var mood by remember { mutableIntStateOf(Prefs.request) }
    var removed by remember { mutableStateOf<Pair<Int, Prefs.Fav>?>(null) }
    val sleepEnd by Engine.sleepEnd.collectAsState()
    val rev by Learn.rev.collectAsState()
    val aiStatus by AiDj.status.collectAsState()
    val modelLine by AiDj.modelLine.collectAsState()
    val usageLine by AiDj.usageLine.collectAsState()
    val libRev by AiLib.rev.collectAsState()
    val tasteRev by AiTaste.rev.collectAsState()
    val repRev by AiReport.rev.collectAsState()
    val nameRev by AiDj.nameRev.collectAsState()
    var aiMsg by remember { mutableStateOf("") }
    var aiUndo by remember { mutableStateOf<AiItem?>(null) }
    val pvKey by Engine.previewKey.collectAsState()
    val np by Engine.state.collectAsState()
    var aiOn by remember { mutableStateOf(Prefs.aiOn) }
    var aiKey by remember { mutableStateOf(Prefs.aiKey) }
    var confirmReset by remember { mutableStateOf(false) }
    var resetDone by remember { mutableStateOf(false) }
    var poolUndo by remember { mutableStateOf<PoolUndo?>(null) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(Unit) { AiDj.refreshLine() }
    DisposableEffect(Unit) { onDispose { Engine.stopPreview() } }
    LaunchedEffect(tab) { if (tab != 1 && tab != 2) Engine.stopPreview() }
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
    LaunchedEffect(nameRev) { favs = Prefs.favorites() }
    LaunchedEffect(aiUndo) {
        if (aiUndo != null) {
            delay(6000)
            aiUndo = null
        }
    }
    LaunchedEffect(poolUndo) {
        if (poolUndo != null) {
            delay(6000)
            poolUndo = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PxBtn(onBack, Modifier.size(36.dp)) { PixIcon(Px.back, Pal.Text, 18.dp) }
            Text("設定", color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        UpdateSection()

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val names = listOf("再生", "好み", "AI", "保存", "アプリ")
            for (i in names.indices) {
                PxChip(names[i], tab == i, Pal.Mint, Modifier.weight(1f), small = true) {
                    tab = i
                    Prefs.settingsTab = i
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tab) {
                0 -> {
                    PxPanel("最初の曲調") {
                        for (row in (0..5).chunked(3)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (i in row) {
                                    PxChip(Req10.names[i], mood == i, Pal.Mint, Modifier.weight(1f)) {
                                        mood = i
                                        Engine.setRequest(i)
                                    }
                                }
                            }
                        }
                        Hint("はじまりの雰囲気。おまかせはDJにお願いします。")
                    }

                    PxPanel("雰囲気", accent = Pal.Purple) {
                        for (row in (0 until Fl9.N).chunked(3)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (k in row) {
                                    val id = Fl9.ids[k]
                                    PxChip(Fl9.shortJa[k], enabled.contains(id), Pal.Purple, Modifier.weight(1f)) {
                                        val on = enabled.contains(id)
                                        if (!(on && enabled.count { Fl9.has(it) } <= 1)) {
                                            Prefs.setFlavour8Enabled(id, !on)
                                            enabled = Prefs.enabledFlavours8()
                                        }
                                    }
                                }
                            }
                        }
                        Hint("オフにした雰囲気は、次の曲か再起動から流れなくなります。")
                    }

                    PxPanel("スリープタイマー", accent = Pal.Amber) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (m in listOf(0, 15, 30, 60, 90)) {
                                PxChip(if (m == 0) "なし" else "${m}分", sleepMin == m, Pal.Amber, Modifier.weight(1f)) {
                                    sleepMin = m
                                    Prefs.sleepMinutes = m
                                    Engine.setSleepMinutes(m)
                                    now = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                        if (sleepEnd > 0L) {
                            val sec = ((sleepEnd - now) / 1000L).coerceAtLeast(0L)
                            Text("あと ${sec / 60L}:${(sec % 60L).toString().padStart(2, '0')}", color = Pal.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    PxPanel("音量") {
                        PxSlider(vol, {
                            vol = it
                            Engine.setVolume(it)
                        })
                    }

                    PxPanel("低音の強さ", accent = Pal.Purple) {
                        PxSlider(bassLv / 4f, {
                            val k = Math.round(it * 4f).coerceIn(0, 4)
                            if (k != bassLv) {
                                bassLv = k
                                Engine.setBassLevel(k)
                            }
                        }, Pal.Purple)
                        Text(LowMaster.labels[bassLv], color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Hint("ふかい低音の量。スマホのスピーカーでも低音が感じやすいように、倍音も足します。すぐ変わります。")
                    }

                    PxPanel("主旋律", accent = Pal.Mint) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ゆっくりした主旋律を入れる", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(melodyOn) {
                                melodyOn = it
                                Prefs.melodyOn = it
                                Engine.styleChanged15()
                            }
                        }
                        Hint("次の場面から効きます。オフでも、メロディが中心のレシピ（TINTINNABULI・SPIRITUAL LOOP）は、先導の声だけ抜いて流れます。")
                    }

                    PxPanel("場面の長さ", accent = Pal.Amber) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val sl = listOf("短め", "ふつう", "長め")
                            for (i in sl.indices) {
                                PxChip(sl[i], sceneLen == i, Pal.Amber, Modifier.weight(1f)) {
                                    sceneLen = i
                                    Prefs.sceneLen = i
                                    Engine.styleChanged15()
                                }
                            }
                        }
                        Hint("短め＝約45〜90秒、ふつう＝約1.5〜2.5分、長め＝約3〜4分ごとに、新しい場面になります。")
                    }

                    PxPanel("レシピ（ダーク・ミニマルテクノ）", accent = Pal.Purple) {
                        for (rr in 0 until Rec16.NT step 2) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (k in rr until minOf(rr + 2, Rec16.NT)) {
                                    PxChip(Rec16.en[k] + " " + Rec16.ja[k], ((recMask shr k) and 1) == 1, Pal.Purple, Modifier.weight(1f), true) {
                                        val nm = recMask xor (1 shl k)
                                        if ((nm and 0x3FF) != 0) {
                                            recMask = nm
                                            Prefs.recipeMask17 = nm
                                            Engine.styleChanged15()
                                        }
                                    }
                                }
                            }
                        }
                        for (rr in 0 until Rec17.NNEW step 2) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (j in rr until minOf(rr + 2, Rec17.NNEW)) {
                                    val k = Rec17.NEW0 + j
                                    PxChip(Rec17.en[k] + " " + Rec17.ja[k], ((recMask shr k) and 1) == 1, Pal.Purple, Modifier.weight(1f), true) {
                                        val nm = recMask xor (1 shl k)
                                        if ((nm and 0x3C003FF) != 0) {
                                            recMask = nm
                                            Prefs.recipeMask17 = nm
                                            Engine.styleChanged15()
                                        }
                                    }
                                }
                            }
                        }
                        Hint("ミニマルテクノが主役です。キック・ハット・ベースのグルーヴはいつも鳴り、ミニマル・ミュージックの「作り方」（フェーズ・パルス・加法・モジュール・ビート置き換えなど）をテクノの編曲として使います。実際の曲のメロディはコピーしません。オンのものから選びます。次の場面から効きます。v17 は暗いミニマルテクノ：和音は低くて暗く、ハットは控えめ、新しい「催眠ループ・トンネル・ドローン・レイトナイト」もここで切り替えられます。")
                    }

                    PxPanel("インタールード", accent = Pal.Amber) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ときどき短い間奏（16〜32小節）を入れる", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(((recMask shr Rec16.NT) and 0xFFF) != 0) {
                                val nm = if (it) (recMask or (0xFFF shl Rec16.NT)) else (recMask and (0xFFF shl Rec16.NT).inv())
                                recMask = nm
                                Prefs.recipeMask17 = nm
                                Engine.styleChanged15()
                            }
                        }
                        for (rr in Rec16.NT until Rec16.N step 2) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (k in rr until minOf(rr + 2, Rec16.N)) {
                                    PxChip(Rec15.en[k - Rec16.NT] + " " + Rec15.ja[k - Rec16.NT], ((recMask shr k) and 1) == 1, Pal.Amber, Modifier.weight(1f), true) {
                                        val nm = recMask xor (1 shl k)
                                        recMask = nm
                                        Prefs.recipeMask17 = nm
                                        Engine.styleChanged15()
                                    }
                                }
                            }
                        }
                        Hint("昔のレシピ（ほぼドラムなし）は、初期はオフです。オンにすると、場面のあいだにまれに入り、やわらかいキックの上かドラムなしで鳴ります。")
                    }

                    PxPanel("むかしの曲", accent = Pal.Muted) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val labels = listOf("短め", "ふつう", "長め")
                            for (i in labels.indices) {
                                PxChip(labels[i], length == i, Pal.Mint, Modifier.weight(1f)) {
                                    length = i
                                    Prefs.songLength = i
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("つなぎ目をなめらかに", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(xfade) {
                                xfade = it
                                Prefs.crossfade = it
                            }
                        }
                    }
                }

                1 -> {
                    val sm = if (rev >= 0) Learn.summary() else Pair<List<String>, List<String>>(emptyList(), emptyList())
                    val pool = if (rev >= 0) Learn.pool() else emptyList()
                    PxPanel("覚えたこと") {
                        if (sm.first.isEmpty() && sm.second.isEmpty()) Hint("いい・苦手を押すと、DJが覚えます。")
                        if (sm.first.isNotEmpty()) Text("好き：" + sm.first.joinToString(", "), color = Pal.Mint, fontSize = 8.sp)
                        if (sm.second.isNotEmpty()) Text("苦手：" + sm.second.joinToString(", "), color = Pal.Purple, fontSize = 8.sp)
                    }

                    val u = poolUndo
                    if (u != null) {
                        Row(
                            Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Border).padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("変えました：" + Names10.ja(u.key), color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconSq(Px.cross, Pal.Muted, { poolUndo = null })
                            IconSq(Px.check, Pal.Mint, {
                                clearKey(u.key)
                                if (u.wasRated) Engine.rateKey(u.key, u.prevSign)
                                poolUndo = null
                            }, on = true)
                        }
                    }

                    val tsum = if (tasteRev >= 0) AiTaste.summary else ""
                    PxPanel("AIの好みの分析", accent = Pal.Amber) {
                        if (tsum.isEmpty()) {
                            Hint("まだ分析がありません。評価がたまると、AIが好みをまとめます。")
                        } else {
                            for (line in tsum.split("\n")) Text(line, color = Pal.Text, fontSize = 12.sp)
                            Text("分析した日時：" + fmtTime(AiTaste.at), color = Pal.Muted, fontSize = 8.sp)
                            val ex = AiTaste.explore
                            if (ex.isNotEmpty()) Text("次に試すと良さそう：" + ex.joinToString("、"), color = Pal.Mint, fontSize = 8.sp)
                        }
                        PxChip("いま分析する", false, Pal.Amber) { aiMsg = AiDj.tasteNow() }
                        if (aiMsg.isNotEmpty()) Hint(aiMsg, Pal.Amber)
                        Hint("分析は目安です。あなたの評価がいつも先に効きます。")
                    }

                    val reps = if (repRev >= 0) AiReport.all() else emptyList()
                    PxPanel("週のレポート", accent = Pal.Mint) {
                        if (reps.isEmpty()) Hint("1週間ごとに、AIが好みの変化をまとめます。")
                        for ((ri, rp) in reps.withIndex()) {
                            Text(fmtTime(rp.at), color = Pal.Muted, fontSize = 8.sp)
                            for (ln in rp.text.split("\n")) {
                                Text(ln, color = if (ri == 0) Pal.Text else Pal.Muted, fontSize = if (ri == 0) 12.sp else 8.sp)
                            }
                        }
                        PxChip("いま書く", false, Pal.Mint) { aiMsg = AiDj.reportNow() }
                    }

                    if (!np.playing) Hint("試聴するには、ホームで再生してください。", Pal.Amber)
                    val liked = pool.filter { it.score > 0f }
                    val disliked = pool.filter { it.score < 0f }
                    for (grp in 0..1) {
                        val items = if (grp == 0) liked else disliked
                        PxPanel(if (grp == 0) "好きな音" else "苦手な音", accent = if (grp == 0) Pal.Mint else Pal.Purple) {
                            if (items.isEmpty()) Hint("まだありません")
                            for (item in items) {
                                PoolRow(
                                    item, pvKey == item.key,
                                    onPreview = { Engine.previewDesign(item.key) },
                                    onSign = { sign ->
                                        poolUndo = PoolUndo(item.key, if (item.score >= 0f) 1 else -1, item.rated)
                                        val same = item.rated && ((item.score > 0f) == (sign > 0))
                                        clearKey(item.key)
                                        if (!same) Engine.rateKey(item.key, sign)
                                    },
                                    onRemove = {
                                        poolUndo = PoolUndo(item.key, if (item.score >= 0f) 1 else -1, item.rated)
                                        clearKey(item.key)
                                    }
                                )
                            }
                        }
                    }

                    val recent = if (rev >= 0) Learn.recent() else emptyList()
                    if (recent.isNotEmpty()) {
                        PxPanel("最近の評価", accent = Pal.Amber) {
                            for (rc in recent) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val name = when (rc.kind) {
                                        "all" -> "全体"
                                        "skip" -> "スキップ"
                                        else -> Names10.ja(rc.target)
                                    }
                                    Text(name, color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (rc.kind != "skip") {
                                        Text(if (rc.sign > 0) "好き" else "苦手", color = if (rc.sign > 0) Pal.Mint else Pal.Purple, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IconSq(Px.cross, Pal.Muted, { Engine.undoRating(rc.id) }, size = 24)
                                }
                            }
                        }
                    }

                    PxPanel("好みをリセット", accent = Pal.Purple) {
                        if (confirmReset) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ぜんぶ忘れますか？", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                IconSq(Px.cross, Pal.Muted, { confirmReset = false }, size = 34)
                                IconSq(Px.check, Pal.Mint, {
                                    Learn.reset()
                                    confirmReset = false
                                    resetDone = true
                                }, on = true, size = 34)
                            }
                        } else if (resetDone) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("リセットしました", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                PxChip("元に戻す", true, Pal.Amber, small = true) {
                                    Learn.undoReset()
                                    resetDone = false
                                }
                            }
                        } else {
                            PxChip("好みをリセット", false, Pal.Purple) { confirmReset = true }
                        }
                    }
                }

                2 -> {
                    PxPanel("AI") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("AIを使う", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(aiOn) {
                                aiOn = it
                                Prefs.aiOn = it
                            }
                        }
                        Text("Geminiのキー", color = Pal.Muted, fontSize = 8.sp)
                        BasicTextField(
                            value = aiKey,
                            onValueChange = {
                                aiKey = it
                                Prefs.aiKey = it
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            textStyle = TextStyle(color = Pal.Text, fontSize = 12.sp, fontFamily = PixelFont),
                            cursorBrush = SolidColor(Pal.Mint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Pal.Black)
                                .border(1.dp, Pal.Border)
                                .padding(horizontal = 8.dp, vertical = 9.dp)
                        )
                        Hint("AIは「好みの分析」と「新しい音づくり」にだけ使います。文字でお願いすることはできません。キーがなくても、ふだんどおり鳴ります。")
                    }
                    PxPanel("モデル", accent = Pal.Purple) {
                        Text(modelLine, color = Pal.Text, fontSize = 8.sp)
                        if (aiStatus.isNotEmpty()) Text("最後：$aiStatus", color = Pal.Muted, fontSize = 8.sp)
                        if (usageLine.isNotEmpty()) Text(usageLine, color = Pal.Muted, fontSize = 8.sp)
                        Hint("モデルはDJが自動で選びます。分析と音づくりには、良いモデルをたまにだけ使います。")
                    }

                    val lib = if (libRev >= 0) AiLib.designs() else emptyList()
                    val setCount = if (libRev >= 0) AiLib.sets().size else 0
                    val tRuns = if (tasteRev >= 0) AiTaste.runs else 0
                    PxPanel("好みの分析", accent = Pal.Amber) {
                        Text("分析した回数：${tRuns}回", color = Pal.Text, fontSize = 12.sp)
                        Text("最後の分析：" + fmtTime(AiTaste.at), color = Pal.Muted, fontSize = 8.sp)
                        PxChip("いま分析する", false, Pal.Amber) { aiMsg = AiDj.tasteNow() }
                    }
                    PxPanel("AIのネタ帳", accent = Pal.Mint) {
                        Text("ネタ：${lib.size}個　セット案：${setCount}個", color = Pal.Text, fontSize = 12.sp)
                        Text("最後に作った時刻：" + fmtTime(AiLib.lastMakeAt), color = Pal.Muted, fontSize = 8.sp)
                        PxChip("いま作る", false, Pal.Mint) { aiMsg = AiDj.makeNow() }
                        if (aiMsg.isNotEmpty()) Hint(aiMsg, Pal.Amber)
                        if (!np.playing && lib.isNotEmpty()) Hint("試聴するには、ホームで再生してください。", Pal.Amber)
                        val au = aiUndo
                        if (au != null) {
                            Row(
                                Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Border).padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("消しました：" + au.ja, color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconSq(Px.cross, Pal.Muted, { aiUndo = null })
                                IconSq(Px.check, Pal.Mint, {
                                    AiLib.restore(au)
                                    aiUndo = null
                                }, on = true)
                            }
                        }
                        if (lib.isEmpty()) Hint("まだありません。AIがときどき、新しいパターンや音を作ります。")
                        for (x in lib.reversed()) {
                            val sign = if (rev >= 0) Learn.directSign(x.key) else 0
                            AiItemRow(
                                x, pvKey == x.key, sign,
                                onPreview = { Engine.previewDesign(x.key) },
                                onSign = { sg ->
                                    val prev = Learn.directSign(x.key)
                                    var g = 0
                                    while (g < 6) {
                                        val id = Learn.laneRecIdAny(x.key)
                                        if (id == 0) break
                                        Engine.undoRating(id)
                                        g++
                                    }
                                    if (prev != sg) Engine.rateKey(x.key, sg)
                                },
                                onDelete = {
                                    val d = AiLib.remove(x.num)
                                    if (d != null) {
                                        if (pvKey == x.key) Engine.stopPreview()
                                        aiUndo = d
                                    }
                                }
                            )
                        }
                    }
                }

                3 -> {
                    PxPanel("お気に入り", accent = Pal.Amber) {
                        if (favs.isEmpty()) Hint("ホームの FAV を押すと、いまの流れを保存できます。")
                        for (f in favs) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconSq(Px.play, Pal.Mint, { onPlaySeed(f.seed, f.ver, f.seg, f.mask) }, on = true, size = 34)
                                Column(Modifier.weight(1f)) {
                                    Text(if (f.name.isNotEmpty()) f.name else f.title, color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text((if (f.name.isNotEmpty()) f.title + " " else "") + f.genre + " " + f.date, color = Pal.Muted, fontSize = 8.sp, maxLines = 1)
                                }
                                IconSq(Px.cross, Pal.Muted, {
                                    val idx = favs.indexOfFirst { it.seed == f.seed && it.ver == f.ver && it.seg == f.seg }
                                    Prefs.removeFavorite(f.seed, f.ver, f.seg)
                                    favs = Prefs.favorites()
                                    removed = Pair(if (idx < 0) 0 else idx, f)
                                }, size = 34)
                            }
                        }
                        val r = removed
                        if (r != null) {
                            Row(
                                Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Border).padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("削除しました：" + r.second.title, color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconSq(Px.cross, Pal.Muted, { removed = null })
                                IconSq(Px.check, Pal.Mint, {
                                    Prefs.insertFavorite(r.first, r.second)
                                    favs = Prefs.favorites()
                                    removed = null
                                }, on = true)
                            }
                        }
                    }
                }

                else -> {
                    PxPanel("このアプリ") {
                        Text("たぺいのDJ  版 v${BuildConfig.VERSION_NAME}", color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Hint("終わりなく流れるミニマルテクノ。音はぜんぶ、端末の中で作っています。")
                    }
                    PxPanel("フォントのライセンス", accent = Pal.Purple) {
                        Hint("Silkscreen（Jason Kottke）と DotGothic16（Fontworks）は、SIL Open Font License 1.1 です。")
                    }
                    PxPanel("通信について", accent = Pal.Amber) {
                        Hint("通信するのは、更新の確認と、AIをオンにしたときだけです。AIには評価の記録と音のパターンだけを送ります。キーはこの端末の中にだけ残ります。")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Text(
            "版 v${BuildConfig.VERSION_NAME}",
            color = Pal.Muted,
            fontSize = 8.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 好き・苦手の音 1 つ：試し聴き、名前、点のバー、LIKE / DISLIKE / ✕ */
@Composable
private fun PoolRow(
    item: Learn.PoolItem, playing: Boolean,
    onPreview: () -> Unit, onSign: (Int) -> Unit, onRemove: () -> Unit
) {
    val liked = item.score > 0f
    val col = if (liked) Pal.Mint else Pal.Purple
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        IconSq(if (playing) Px.stop else Px.play, Pal.Amber, onPreview, on = playing, size = 30)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(Names10.ja(item.key), color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) { PxBar(Math.abs(item.score) / 2f, col, h = 5.dp) }
                Text("+${item.likes} -${item.dislikes}", color = Pal.Muted, fontSize = 8.sp, maxLines = 1)
            }
        }
        IconSq(Px.thumb, Pal.Mint, { onSign(1) }, on = liked && item.rated, size = 28)
        IconSq(Px.thumb, Pal.Purple, { onSign(-1) }, on = !liked && item.rated, flipY = true, size = 28)
        if (item.rated) IconSq(Px.cross, Pal.Muted, onRemove, size = 28)
    }
}

/** AIのネタ帳の 1 つ：試し聴き、名前、種類、LIKE / DISLIKE、✕（消す） */
@Composable
private fun AiItemRow(
    x: AiItem, playing: Boolean, sign: Int,
    onPreview: () -> Unit, onSign: (Int) -> Unit, onDelete: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        IconSq(if (playing) Px.stop else Px.play, Pal.Amber, onPreview, on = playing, size = 30)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(x.ja, color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("AI · " + AiLib.typeJa(x.type), color = Pal.Muted, fontSize = 8.sp, maxLines = 1)
        }
        IconSq(Px.thumb, Pal.Mint, { onSign(1) }, on = sign > 0, size = 28)
        IconSq(Px.thumb, Pal.Purple, { onSign(-1) }, on = sign < 0, flipY = true, size = 28)
        IconSq(Px.cross, Pal.Muted, onDelete, size = 28)
    }
}
