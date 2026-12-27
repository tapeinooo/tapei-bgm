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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class PoolUndo(val key: String, val prevSign: Int, val wasRated: Boolean)

/** 設定画面の文字の大きさ（DotGothic16 は小さいと読めないので、13sp より小さくしない） */
internal object SetType {
    val title = 18.sp
    val body = 16.sp
    val tab = 15.sp
    val help = 14.sp
}

/** 指で押せる大きさの下限 */
internal val SetTouch = 48.dp

/** 設定の四角いアイコンボタン（48dp 以上） */
@Composable
private fun IconSq(icon: Array<String>, color: Color, onClick: () -> Unit, on: Boolean = false, flipY: Boolean = false) {
    PxBtn(onClick, Modifier.size(SetTouch), bg = if (on) color.copy(alpha = 0.3f) else Pal.Black, border = if (on) color else Pal.Border) {
        PixIcon(icon, if (on) color else Pal.Muted, 24.dp, flipY)
    }
}

/** アイコンと言葉のボタン（一覧の操作） */
@Composable
private fun ActBtn(label: String, icon: Array<String>, color: Color, modifier: Modifier = Modifier, on: Boolean = false, flipY: Boolean = false, onClick: () -> Unit) {
    PxBtn(onClick, modifier.heightIn(min = SetTouch), bg = if (on) color.copy(alpha = 0.3f) else Pal.Black, border = if (on) color else Pal.Border) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PixIcon(icon, if (on) color else Pal.Muted, 16.dp, flipY)
            Text(label, color = Pal.Text, fontSize = SetType.body, textAlign = TextAlign.Center)
        }
    }
}

/** 文字のボタン／選択肢（設定用の大きめ。長い言葉は折り返す） */
@Composable
internal fun SetChip(text: String, selected: Boolean, color: Color = Pal.Mint, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PxBtn(
        onClick, modifier.heightIn(min = SetTouch).widthIn(min = SetTouch),
        bg = if (selected) color else Pal.Black,
        border = if (selected) color else Pal.Border
    ) {
        Text(
            text,
            color = if (selected) Pal.Bg else Pal.Text,
            fontSize = SetType.body,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        )
    }
}

/** ON と OFF を並べ、今の状態の方だけを光らせる（押した方の状態になる。1 つだけだと「押すとどうなるか」と読めて紛らわしいため） */
@Composable
private fun SetSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SetChip("ON", on, Pal.Mint, Modifier.widthIn(min = 56.dp)) { if (!on) onChange(true) }
        SetChip("OFF", !on, Pal.Muted, Modifier.widthIn(min = 56.dp)) { if (on) onChange(false) }
    }
}

/** 言葉（折り返す）と、右のスイッチ */
@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, color = Pal.Text, fontSize = SetType.body, modifier = Modifier.weight(1f))
        SetSwitch(on, onChange)
    }
}

/** 同じ幅の選択肢を並べる。幅が足りないとき（文字を大きくしているときも）は列を減らす */
@Composable
private fun ChipGrid(count: Int, maxColumns: Int, minCell: Dp, cell: @Composable (Int, Modifier) -> Unit) {
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val columns = ((maxWidth + gap) / (minCell * scale + gap)).toInt().coerceIn(1, maxColumns)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in (0 until count).chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in row) cell(i, Modifier.weight(1f).fillMaxHeight())
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 見出しつきの枠（見出しの下に区切り線） */
@Composable
internal fun SetPanel(title: String?, accent: Color = Pal.Mint, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Pal.Black)
            .border(1.dp, Pal.Border)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).background(accent))
                Text(title, color = accent, fontSize = SetType.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.Border))
        }
        content()
    }
}

/** 一覧の 1 件を囲むカード */
@Composable
private fun ItemCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Pal.Black)
            .border(1.dp, Pal.Border)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** 一言と、2 つのボタン（閉じる／元に戻す、やめる／消す など） */
@Composable
private fun AskBox(text: String, no: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Border).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text, color = Pal.Text, fontSize = SetType.body)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActBtn(no, Px.cross, Pal.Muted, Modifier.weight(1f), onClick = onNo)
            ActBtn(yes, Px.check, Pal.Mint, Modifier.weight(1f), on = true, onClick = onYes)
        }
    }
}

/** 1 行の入力欄（長いときは横にずれる） */
@Composable
private fun SetField(
    label: String, value: String, onValueChange: (String) -> Unit,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Pal.Muted, fontSize = SetType.help)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            textStyle = TextStyle(color = Pal.Text, fontSize = SetType.body, fontFamily = DotGothicFont),
            cursorBrush = SolidColor(Pal.Mint),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = SetTouch)
                        .background(Pal.Black)
                        .border(1.dp, Pal.Border)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) { inner() }
            }
        )
    }
}

@Composable
private fun Hint(text: String, color: Color = Pal.Muted) {
    Text(text, color = color, fontSize = SetType.help, softWrap = true)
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
    ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontFamily = DotGothicFont, letterSpacing = 0.sp, lineHeight = 1.4.em))) {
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
    var hookMask by remember { mutableIntStateOf(Prefs.hookMask18) }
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PxBtn(onBack, Modifier.size(SetTouch)) { PixIcon(Px.back, Pal.Text, 24.dp) }
            Text("設定", color = Pal.Text, fontSize = SetType.title, fontWeight = FontWeight.Bold)
        }

        UpdateSection()

        // タブは幅を 5 等分。文字が大きくて入らないときは横にスクロールする
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val names = listOf("再生", "好み", "AI", "保存", "アプリ")
            val tabWidth = (maxWidth - 4.dp * (names.size - 1)) / names.size
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in names.indices) {
                    PxBtn(
                        {
                            tab = i
                            Prefs.settingsTab = i
                        },
                        Modifier.widthIn(min = tabWidth).heightIn(min = SetTouch),
                        bg = if (tab == i) Pal.Mint else Pal.Black,
                        border = if (tab == i) Pal.Mint else Pal.Border
                    ) {
                        Text(
                            names[i],
                            color = if (tab == i) Pal.Bg else Pal.Text,
                            fontSize = SetType.tab,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (tab) {
                0 -> {
                    SetPanel("最初の曲調") {
                        ChipGrid(6, 3, 88.dp) { i, mod ->
                            SetChip(Req10.names[i], mood == i, Pal.Mint, mod) {
                                mood = i
                                Engine.setRequest(i)
                            }
                        }
                        Hint("はじまりの雰囲気。おまかせはDJにお願いします。")
                    }

                    RefUseSection()

                    SetPanel("雰囲気", accent = Pal.Purple) {
                        ChipGrid(Fl9.N, 2, 130.dp) { k, mod ->
                            val id = Fl9.ids[k]
                            SetChip(Fl9.shortJa[k], enabled.contains(id), Pal.Purple, mod) {
                                val on = enabled.contains(id)
                                if (!(on && enabled.count { Fl9.has(it) } <= 1)) {
                                    Prefs.setFlavour8Enabled(id, !on)
                                    enabled = Prefs.enabledFlavours8()
                                }
                            }
                        }
                        Hint("オフにした雰囲気は、次の曲か再起動から流れなくなります。")
                    }

                    SetPanel("スリープタイマー", accent = Pal.Amber) {
                        val mins = listOf(0, 15, 30, 60, 90)
                        ChipGrid(mins.size, 5, 52.dp) { i, mod ->
                            val m = mins[i]
                            SetChip(if (m == 0) "なし" else "${m}分", sleepMin == m, Pal.Amber, mod) {
                                sleepMin = m
                                Prefs.sleepMinutes = m
                                Engine.setSleepMinutes(m)
                                now = SystemClock.elapsedRealtime()
                            }
                        }
                        if (sleepEnd > 0L) {
                            val sec = ((sleepEnd - now) / 1000L).coerceAtLeast(0L)
                            Text("あと ${sec / 60L}:${(sec % 60L).toString().padStart(2, '0')}", color = Pal.Amber, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                        }
                    }

                    SetPanel("音量") {
                        PxSlider(vol, {
                            vol = it
                            Engine.setVolume(it)
                        }, height = SetTouch)
                    }

                    SetPanel("低音の強さ", accent = Pal.Purple) {
                        PxSlider(bassLv / 4f, {
                            val k = Math.round(it * 4f).coerceIn(0, 4)
                            if (k != bassLv) {
                                bassLv = k
                                Engine.setBassLevel(k)
                            }
                        }, Pal.Purple, SetTouch)
                        Text(LowMaster.labels[bassLv], color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                        Hint("ふかい低音の量。スマホのスピーカーでも低音が感じやすいように、倍音も足します。すぐ変わります。")
                    }

                    SetPanel("主旋律", accent = Pal.Mint) {
                        SwitchRow("フックを少しメロディックにする", melodyOn) {
                            melodyOn = it
                            Prefs.melodyOn = it
                            Engine.styleChanged15()
                        }
                        Hint("次のトラックから効きます。オンだと、フックの音が 2〜4 音になります（オフは 1〜3 音）。大きなメロディは入れません。")
                    }

                    SetPanel("場面の長さ（トラックの長さ）", accent = Pal.Amber) {
                        val sl = listOf("短め", "ふつう", "長め")
                        ChipGrid(sl.size, 3, 80.dp) { i, mod ->
                            SetChip(sl[i], sceneLen == i, Pal.Amber, mod) {
                                sceneLen = i
                                Prefs.sceneLen = i
                                Engine.styleChanged15()
                            }
                        }
                        Hint("1 つのトラックの長さ：短め＝約3分、ふつう＝約4分半、長め＝約6分半。トラックの間は 16〜32 小節かけて DJ のようにつなぎます。次のトラックから効きます。")
                    }

                    SetPanel("フックの種類（ダーク・ミニマルテクノ）", accent = Pal.Purple) {
                        ChipGrid(Hk18.N, 2, 130.dp) { k, mod ->
                            SetChip(Hk18.en[k] + "\n" + Hk18.ja[k], ((hookMask shr k) and 1) == 1, Pal.Purple, mod) {
                                val nm = hookMask xor (1 shl k)
                                if ((nm and 0xF) != 0) {
                                    hookMask = nm
                                    Prefs.hookMask18 = nm
                                    Engine.styleChanged15()
                                }
                            }
                        }
                        Hint("1 つのトラックには、フック（トラックの顔）が 1 つだけ入ります。オンのものから選びます。キック・ランブル・ベース・ハット・パーカッションの小さな決まった音だけで、足す・引くとゆっくりした変化で進みます。次のトラックから効きます。")
                    }

                    SetPanel("むかしの曲", accent = Pal.Muted) {
                        val labels = listOf("短め", "ふつう", "長め")
                        ChipGrid(labels.size, 3, 80.dp) { i, mod ->
                            SetChip(labels[i], length == i, Pal.Mint, mod) {
                                length = i
                                Prefs.songLength = i
                            }
                        }
                        SwitchRow("つなぎ目をなめらかに", xfade) {
                            xfade = it
                            Prefs.crossfade = it
                        }
                    }
                }

                1 -> {
                    val sm = if (rev >= 0) Learn.summary() else Pair<List<String>, List<String>>(emptyList(), emptyList())
                    val pool = if (rev >= 0) Learn.pool() else emptyList()
                    SetPanel("覚えたこと") {
                        if (sm.first.isEmpty() && sm.second.isEmpty()) Hint("いい・苦手を押すと、DJが覚えます。")
                        if (sm.first.isNotEmpty()) Text("好き：" + sm.first.joinToString(", "), color = Pal.Mint, fontSize = SetType.help)
                        if (sm.second.isNotEmpty()) Text("苦手：" + sm.second.joinToString(", "), color = Pal.Purple, fontSize = SetType.help)
                    }

                    val u = poolUndo
                    if (u != null) {
                        AskBox("変えました：" + Names10.ja(u.key), "閉じる", "元に戻す", { poolUndo = null }, {
                            clearKey(u.key)
                            if (u.wasRated) Engine.rateKey(u.key, u.prevSign)
                            poolUndo = null
                        })
                    }

                    val tsum = if (tasteRev >= 0) AiTaste.summary else ""
                    SetPanel("AIの好みの分析", accent = Pal.Amber) {
                        if (tsum.isEmpty()) {
                            Hint("まだ分析がありません。評価がたまると、AIが好みをまとめます。")
                        } else {
                            for (line in tsum.split("\n")) Text(line, color = Pal.Text, fontSize = SetType.body)
                            Text("分析した日時：" + fmtTime(AiTaste.at), color = Pal.Muted, fontSize = SetType.help)
                            val ex = AiTaste.explore
                            if (ex.isNotEmpty()) Text("次に試すと良さそう：" + ex.joinToString("、"), color = Pal.Mint, fontSize = SetType.help)
                        }
                        SetChip("いま分析する", false, Pal.Amber, Modifier.fillMaxWidth()) { aiMsg = AiDj.tasteNow() }
                        if (aiMsg.isNotEmpty()) Hint(aiMsg, Pal.Amber)
                        Hint("分析は目安です。あなたの評価がいつも先に効きます。")
                    }

                    val reps = if (repRev >= 0) AiReport.all() else emptyList()
                    SetPanel("週のレポート", accent = Pal.Mint) {
                        if (reps.isEmpty()) Hint("1週間ごとに、AIが好みの変化をまとめます。")
                        for ((ri, rp) in reps.withIndex()) {
                            Text(fmtTime(rp.at), color = Pal.Muted, fontSize = SetType.help)
                            for (ln in rp.text.split("\n")) {
                                Text(ln, color = if (ri == 0) Pal.Text else Pal.Muted, fontSize = if (ri == 0) SetType.body else SetType.help)
                            }
                        }
                        SetChip("いま書く", false, Pal.Mint, Modifier.fillMaxWidth()) { aiMsg = AiDj.reportNow() }
                    }

                    if (!np.playing) Hint("試聴するには、ホームで再生してください。", Pal.Amber)
                    val liked = pool.filter { it.score > 0f }
                    val disliked = pool.filter { it.score < 0f }
                    for (grp in 0..1) {
                        val items = if (grp == 0) liked else disliked
                        SetPanel(if (grp == 0) "好きな音" else "苦手な音", accent = if (grp == 0) Pal.Mint else Pal.Purple) {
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
                        SetPanel("最近の評価", accent = Pal.Amber) {
                            for (rc in recent) {
                                ItemCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val name = when (rc.kind) {
                                            "all" -> "全体"
                                            "skip" -> "スキップ"
                                            else -> Names10.ja(rc.target)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(name, color = Pal.Text, fontSize = SetType.body)
                                            if (rc.kind != "skip") {
                                                Text(if (rc.sign > 0) "好き" else "苦手", color = if (rc.sign > 0) Pal.Mint else Pal.Purple, fontSize = SetType.help, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        IconSq(Px.cross, Pal.Muted, { Engine.undoRating(rc.id) })
                                    }
                                }
                            }
                        }
                    }

                    SetPanel("好みをリセット", accent = Pal.Purple) {
                        if (confirmReset) {
                            AskBox("ぜんぶ忘れますか？", "やめる", "忘れる", { confirmReset = false }, {
                                Learn.reset()
                                confirmReset = false
                                resetDone = true
                            })
                        } else if (resetDone) {
                            Text("リセットしました", color = Pal.Text, fontSize = SetType.body)
                            SetChip("元に戻す", true, Pal.Amber, Modifier.fillMaxWidth()) {
                                Learn.undoReset()
                                resetDone = false
                            }
                        } else {
                            SetChip("好みをリセット", false, Pal.Purple, Modifier.fillMaxWidth()) { confirmReset = true }
                        }
                    }
                }

                2 -> {
                    SetPanel("AI") {
                        SwitchRow("AIを使う", aiOn) {
                            aiOn = it
                            Prefs.aiOn = it
                        }
                        SetField(
                            "Geminiのキー", aiKey,
                            {
                                aiKey = it
                                Prefs.aiKey = it
                            },
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Hint("AIは「好みの分析」「新しい音づくり」「参考曲を覚える」にだけ使います。文字でお願いすることはできません。キーがなくても、ふだんどおり鳴ります。")
                    }
                    SetPanel("モデル", accent = Pal.Purple) {
                        Text(modelLine, color = Pal.Text, fontSize = SetType.help)
                        if (aiStatus.isNotEmpty()) Text("最後：$aiStatus", color = Pal.Muted, fontSize = SetType.help)
                        if (usageLine.isNotEmpty()) Text(usageLine, color = Pal.Muted, fontSize = SetType.help)
                        Hint("モデルはDJが自動で選びます。分析と音づくりには、良いモデルをたまにだけ使います。")
                    }

                    RefSection()

                    val lib = if (libRev >= 0) AiLib.designs() else emptyList()
                    val setCount = if (libRev >= 0) AiLib.sets().size else 0
                    val tRuns = if (tasteRev >= 0) AiTaste.runs else 0
                    SetPanel("好みの分析", accent = Pal.Amber) {
                        Text("分析した回数：${tRuns}回", color = Pal.Text, fontSize = SetType.body)
                        Text("最後の分析：" + fmtTime(AiTaste.at), color = Pal.Muted, fontSize = SetType.help)
                        SetChip("いま分析する", false, Pal.Amber, Modifier.fillMaxWidth()) { aiMsg = AiDj.tasteNow() }
                    }
                    SetPanel("AIのネタ帳", accent = Pal.Mint) {
                        Text("ネタ：${lib.size}個　セット案：${setCount}個", color = Pal.Text, fontSize = SetType.body)
                        Text("最後に作った時刻：" + fmtTime(AiLib.lastMakeAt), color = Pal.Muted, fontSize = SetType.help)
                        SetChip("いま作る", false, Pal.Mint, Modifier.fillMaxWidth()) { aiMsg = AiDj.makeNow() }
                        if (aiMsg.isNotEmpty()) Hint(aiMsg, Pal.Amber)
                        if (!np.playing && lib.isNotEmpty()) Hint("試聴するには、ホームで再生してください。", Pal.Amber)
                        val au = aiUndo
                        if (au != null) {
                            AskBox("消しました：" + au.ja, "閉じる", "元に戻す", { aiUndo = null }, {
                                AiLib.restore(au)
                                aiUndo = null
                            })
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
                    SetPanel("お気に入り", accent = Pal.Amber) {
                        if (favs.isEmpty()) Hint("ホームの FAV を押すと、いまの流れを保存できます。")
                        for (f in favs) {
                            ItemCard {
                                Text(if (f.name.isNotEmpty()) f.name else f.title, color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                                Text((if (f.name.isNotEmpty()) f.title + " " else "") + f.genre + " " + f.date, color = Pal.Muted, fontSize = SetType.help)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ActBtn("再生", Px.play, Pal.Mint, Modifier.weight(1f), on = true) { onPlaySeed(f.seed, f.ver, f.seg, f.mask) }
                                    ActBtn("削除", Px.cross, Pal.Muted, Modifier.weight(1f)) {
                                        val idx = favs.indexOfFirst { it.seed == f.seed && it.ver == f.ver && it.seg == f.seg }
                                        Prefs.removeFavorite(f.seed, f.ver, f.seg)
                                        favs = Prefs.favorites()
                                        removed = Pair(if (idx < 0) 0 else idx, f)
                                    }
                                }
                            }
                        }
                        val r = removed
                        if (r != null) {
                            AskBox("削除しました：" + r.second.title, "閉じる", "元に戻す", { removed = null }, {
                                Prefs.insertFavorite(r.first, r.second)
                                favs = Prefs.favorites()
                                removed = null
                            })
                        }
                    }
                }

                else -> {
                    SetPanel("このアプリ") {
                        Text("たぺいのDJ  版 v${BuildConfig.VERSION_NAME}", color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                        Hint("終わりなく流れるミニマルテクノ。音はぜんぶ、端末の中で作っています。")
                    }
                    SetPanel("フォントのライセンス", accent = Pal.Purple) {
                        Hint("Silkscreen（Jason Kottke）と DotGothic16（Fontworks）は、SIL Open Font License 1.1 です。")
                    }
                    SetPanel("通信について", accent = Pal.Amber) {
                        Hint("通信するのは、更新の確認と、AIをオンにしたとき、参考曲を覚えさせるときだけです。AIには評価の記録と音のパターン、参考曲のURLだけを送ります。参考曲のときは、YouTubeの動画のページも読みます。キーはこの端末の中にだけ残ります。")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Text(
            "版 v${BuildConfig.VERSION_NAME}",
            color = Pal.Muted,
            fontSize = SetType.help,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 参考曲の型を使うかと、その割合（再生タブ） */
@Composable
private fun RefUseSection() {
    var on by remember { mutableStateOf(Prefs.refOn) }
    var share by remember { mutableIntStateOf(Prefs.refShare) }
    SetPanel("参考曲の型", accent = Pal.Mint) {
        SwitchRow("参考曲の型を使う", on) {
            on = it
            Prefs.refOn = it
        }
        Text("参考の型を使う割合：${share}%", color = if (on) Pal.Text else Pal.Muted, fontSize = SetType.body)
        PxSlider(share / 100f, {
            val v = Math.round(it * 20f).coerceIn(0, 20) * 5
            if (v != share) {
                share = v
                Prefs.refShare = v
            }
        }, height = SetTouch)
        Hint("オフにすると、型を使わずに曲を作ります")
    }
}

/** 参考曲：URL を貼って型を覚えさせる欄と、覚えた型の一覧 */
@Composable
private fun RefSection() {
    var url by remember { mutableStateOf("") }
    var confirmId by remember { mutableStateOf("") }
    var presetsOn by remember { mutableStateOf(Prefs.refPresetsOn) }
    val presetCount = remember { RefPresets.count() }
    val status by RefLearn.status.collectAsState()
    val busy by RefLearn.busy.collectAsState()
    val done by RefLearn.done.collectAsState()
    val rev by Prefs.refRev.collectAsState()
    val styles = remember(rev) { Prefs.refStyles().asReversed() }
    LaunchedEffect(done) { if (done > 0) url = "" }

    SetPanel("参考曲", accent = Pal.Mint) {
        Hint("公開されているYouTubeのURLを貼ると、AIが聴いて曲の型を覚えます。長いミックスは数か所だけ聴きます。")
        SetField("YouTubeのURL", url, { url = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        SetChip(if (busy) "覚えています…" else "覚えさせる", !busy, Pal.Mint, Modifier.fillMaxWidth()) {
            if (!busy) RefLearn.start(url)
        }
        if (status.isNotEmpty()) Hint(status, Pal.Amber)

        Hint("型を使うかどうかと、使う割合は「再生」タブで決めます。次のトラックから効きます。")
        Hint("内蔵の型：${presetCount} 個（アプリに入っている型。URLを入れなくても使います）")
        // 自分で覚えさせた型があるときだけ、内蔵の型を外せる（ないときは内蔵の型を使う）
        if (styles.isNotEmpty()) SwitchRow("URLで覚えさせた型だけを使う", !presetsOn) {
            presetsOn = !it
            Prefs.refPresetsOn = !it
        }

        if (styles.isEmpty()) Hint("まだありません")
        for (r in styles) {
            if (confirmId == r.id) {
                AskBox("消しますか？ " + r.name, "やめる", "消す", { confirmId = "" }, {
                    Prefs.removeRefStyle(r.id)
                    confirmId = ""
                })
            } else {
                RefRow(r, onToggle = { Prefs.setRefEnabled(r.id, it) }, onDelete = { confirmId = r.id })
            }
        }
    }
}

/** 覚えた型 1 つ：名前、テンポ・旋法・場所、ベースの 1 小節の点の列、オン／オフ、削除 */
@Composable
private fun RefRow(r: RefStyle, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    val mode = when (r.mode) {
        "phrygian" -> "フリジアン"
        "dorian" -> "ドリアン"
        else -> "エオリアン"
    }
    val h = r.startSec / 3600
    val m = r.startSec / 60 % 60
    val s = (r.startSec % 60).toString().padStart(2, '0')
    val at = if (h > 0) "$h:" + m.toString().padStart(2, '0') + ":$s" else "$m:$s"
    val bar = r.bassBar()
    ItemCard {
        Text(r.name, color = if (r.enabled) Pal.Text else Pal.Muted, fontSize = SetType.body, fontWeight = FontWeight.Bold)
        Text("${Math.round(r.bpm)} BPM · $mode · ${at}から", color = Pal.Muted, fontSize = SetType.help)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            for (i in bar.indices) {
                if (i > 0 && i % 4 == 0) Spacer(Modifier.width(3.dp))
                val c = if (bar[i] > 0) Pal.Mint.copy(alpha = 0.35f + 0.65f * bar[i] / 127f) else Pal.Card2
                Box(Modifier.weight(1f).height(14.dp).background(c))
            }
        }
        SwitchRow("この型を使う", r.enabled, onToggle)
        ActBtn("消す", Px.cross, Pal.Muted, Modifier.fillMaxWidth(), onClick = onDelete)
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
    ItemCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconSq(if (playing) Px.stop else Px.play, Pal.Amber, onPreview, on = playing)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Names10.ja(item.key), color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                Text("+${item.likes} -${item.dislikes}", color = Pal.Muted, fontSize = SetType.help)
                PxBar(Math.abs(item.score) / 2f, col, h = 6.dp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActBtn("好き", Px.thumb, Pal.Mint, Modifier.weight(1f), on = liked && item.rated) { onSign(1) }
            ActBtn("苦手", Px.thumb, Pal.Purple, Modifier.weight(1f), on = !liked && item.rated, flipY = true) { onSign(-1) }
            if (item.rated) IconSq(Px.cross, Pal.Muted, onRemove)
        }
    }
}

/** AIのネタ帳の 1 つ：試し聴き、名前、種類、LIKE / DISLIKE、✕（消す） */
@Composable
private fun AiItemRow(
    x: AiItem, playing: Boolean, sign: Int,
    onPreview: () -> Unit, onSign: (Int) -> Unit, onDelete: () -> Unit
) {
    ItemCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconSq(if (playing) Px.stop else Px.play, Pal.Amber, onPreview, on = playing)
            Column(Modifier.weight(1f)) {
                Text(x.ja, color = Pal.Text, fontSize = SetType.body, fontWeight = FontWeight.Bold)
                Text("AI · " + AiLib.typeJa(x.type), color = Pal.Muted, fontSize = SetType.help)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActBtn("好き", Px.thumb, Pal.Mint, Modifier.weight(1f), on = sign > 0) { onSign(1) }
            ActBtn("苦手", Px.thumb, Pal.Purple, Modifier.weight(1f), on = sign < 0, flipY = true) { onSign(-1) }
            IconSq(Px.cross, Pal.Muted, onDelete)
        }
    }
}
