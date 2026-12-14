package app.tapeibgm

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 画面の色 */
object Pal {
    val Bg = Color(0xFF0E1117)
    val Black = Color(0xFF000000)
    val Card = Color(0xFF161B22)
    val Card2 = Color(0xFF1C222B)
    val Border = Color(0xFF2A313C)
    val Mint = Color(0xFF4ADE9A)
    val Purple = Color(0xFFA78BFA)
    val Amber = Color(0xFFF5B544)
    val Text = Color(0xFFE6EDF3)
    val Muted = Color(0xFF8B949E)
}

/** 操作ボタン 1 つ（ドット絵 + 小さな名前） */
@Composable
private fun CtlBtn(
    modifier: Modifier, icon: Array<String>, label: String, color: Color,
    filled: Boolean = false, active: Boolean = false, flipY: Boolean = false, hint: Boolean = false, onClick: () -> Unit
) {
    val line = if (filled || active) color else if (hint) Pal.Amber else Pal.Border
    PxBtn(
        onClick, modifier.height(56.dp),
        bg = if (filled) color else if (active) color.copy(alpha = 0.22f) else Pal.Black,
        border = line
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PixIcon(icon, if (filled) Pal.Bg else if (active) color else Pal.Text, 21.dp, flipY)
            Text(label, color = if (filled) Pal.Bg else if (active) color else Pal.Muted, fontSize = 8.sp, maxLines = 1)
        }
    }
}

@Composable
fun HomeScreen(onPlay: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val np by Engine.state.collectAsState()
    var fav by remember(np.seed, np.ver, np.seg) { mutableStateOf(Prefs.isFavorite(np.seed, np.ver, np.seg)) }
    val rev by Learn.rev.collectAsState()
    var open by remember { mutableStateOf(Prefs.dashOpen) }
    // 全体への LIKE/DISLIKE は「いまの組み合わせ」に対するもの。組み合わせが変わったら目印を空に戻し、少しのあいだ NEW MIX を出す
    val combo = Learn.comboOf(np)
    var newMix by remember { mutableStateOf(false) }
    LaunchedEffect(combo) {
        if (Learn.setCombo(combo) && np.playing) {
            newMix = true
            delay(4000)
            newMix = false
        }
    }
    val st = if (rev >= 0) Learn.allState() else 0
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        UpdateBanner()

        // DJ のアニメーション（いちばん上の横長の帯）
        DjCharacter(np.beatPhase, np.bar, Modifier.fillMaxWidth().aspectRatio(64f / 24f).border(1.dp, Pal.Border))

        // いまの状態：ムード・キー・テンポ
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (np.ver >= 11) MoodDropdown(np, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            if (np.keyName.isNotEmpty()) PxStat("KEY", np.keyName.substringAfterLast(' '), Pal.Purple)
            if (np.bpm > 0) PxStat("BPM", np.bpm.toString(), Pal.Amber)
        }

        // 操作ボタン
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (np.ver >= 10) {
                CtlBtn(Modifier.weight(1f), Px.thumb, "LIKE", Pal.Mint, active = st > 0, hint = newMix) { Engine.rateAll(1) }
                CtlBtn(Modifier.weight(1f), Px.thumb, "DISLIKE", Pal.Purple, active = st < 0, flipY = true, hint = newMix) { Engine.rateAll(-1) }
            }
            CtlBtn(
                Modifier.weight(1.3f), if (np.playing) Px.pause else Px.play, if (np.playing) "PAUSE" else "PLAY", Pal.Mint, filled = true
            ) {
                if (np.playing) sendService(ctx, PlayerService.ACTION_PAUSE) else onPlay()
            }
            CtlBtn(Modifier.weight(1f), Px.next, "NEXT", Pal.Text) { sendService(ctx, PlayerService.ACTION_NEXT) }
            CtlBtn(Modifier.weight(1f), if (fav) Px.starOn else Px.starOff, "FAV", Pal.Amber, active = fav) {
                if (fav) {
                    Prefs.removeFavorite(np.seed, np.ver, np.seg)
                } else {
                    val sub = if (np.stream) "${np.bpm}BPM · ${np.progName}" else np.genre
                    Prefs.addFavorite(np.seed, np.ver, np.title, sub, np.seg, np.mask, if (np.ver >= 10) Engine.currentLog() else "")
                }
                fav = !fav
            }
            CtlBtn(Modifier.weight(1f), Px.gear, "SET", Pal.Text, onClick = onSettings)
        }

        // 折りたたみ：DASHBOARD（NEW MIX の知らせと、評価の UNDO はここ）
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        open = !open
                        Prefs.dashOpen = open
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PixIcon(if (open) Px.chevD else Px.chevR, Pal.Mint, 10.dp)
                Text("DASHBOARD", color = Pal.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (newMix) Text("NEW MIX", color = Pal.Amber, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            OverallUndo()
        }

        // ダッシュボード（開くと、残りの高さを使う。層の一覧だけが中でスクロールする）
        Box(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.animation.AnimatedVisibility(
                visible = open,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Dashboard(np)
            }
        }

        Text(
            "v${BuildConfig.VERSION_NAME}",
            color = Pal.Muted,
            fontSize = 8.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PxStat(label: String, value: String, color: Color) {
    Row(
        Modifier
            .height(36.dp)
            .background(Pal.Black)
            .border(1.dp, Pal.Border)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, color = Pal.Muted, fontSize = 8.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** ムードを選ぶプルダウン（AUTO・FOCUS・GROOVE・CHILL・DEEP・SLEEP） */
@Composable
fun MoodDropdown(np: NowPlaying, modifier: Modifier = Modifier) {
    var sel by remember { mutableIntStateOf(Prefs.request) }
    var open by remember { mutableStateOf(false) }
    val label = if (sel == 0) (if (np.reqEff in 1..5) "AUTO · " + Req10.en[np.reqEff] else "AUTO") else Req10.en[sel.coerceIn(0, 5)]
    Box(modifier) {
        PxBtn({ open = true }, Modifier.fillMaxWidth().height(36.dp), border = Pal.Mint) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("MOOD", color = Pal.Muted, fontSize = 8.sp)
                Text(label, color = Pal.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                PixIcon(Px.chevD, Pal.Mint, 10.dp)
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RectangleShape,
            containerColor = Pal.Black,
            border = BorderStroke(1.dp, Pal.Mint)
        ) {
            for (i in 0..5) {
                DropdownMenuItem(
                    text = {
                        Text(Req10.en[i], color = if (sel == i) Pal.Mint else Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    },
                    onClick = {
                        sel = i
                        Engine.setRequest(i)
                        open = false
                    }
                )
            }
        }
    }
}

/** 開くと出るダッシュボード（黒い面・細い線・ミント／紫／琥珀） */
@Composable
private fun Dashboard(np: NowPlaying) {
    val aiReady = Prefs.aiOn && Prefs.aiKey.isNotEmpty()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PxPanel("STATUS") {
            if (np.stream) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NEXT CHANGE · ${np.barsLeft + 1} BARS", color = Pal.Text, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    val tag = PixText.tag(np.morph)
                    if (tag.isNotEmpty()) Text(tag, color = Pal.Amber, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            } else {
                PxBar(np.progress, Pal.Mint)
            }
            AiLine()
        }

        PxPanel("LANES", Modifier.weight(1f), Pal.Purple) {
            LaneList(np, Modifier.fillMaxWidth().weight(1f))
        }

        if (np.flavW.isNotEmpty()) {
            PxPanel("FLAVOUR") {
                FlavBars(np.flavW)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val mod = Modifier.weight(1f)
            PxChip("QUIETER", false, modifier = mod) { Engine.nudgeReq(0) }
            PxChip("MORE", false, modifier = mod) { Engine.nudgeReq(1) }
            PxChip("TEMPO -", false, modifier = mod) { Engine.nudgeReq(3) }
            PxChip("TEMPO +", false, modifier = mod) { Engine.nudgeReq(2) }
        }

        if (aiReady) SayBox()
    }
}

/** 味の重みを小さな縦のバーで */
@Composable
private fun FlavBars(w: FloatArray) {
    var mx = 0.0001f
    for (x in w) if (x > mx) mx = x
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until minOf(PixText.flavour.size, w.size)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val f = (w[i] / mx).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(22.dp).background(Pal.Card2), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height((22f * f).dp).background(if (f > 0.6f) Pal.Mint else Pal.Purple))
                }
                Text(PixText.flavour[i], color = Pal.Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** DJ への自由な一言（AI がオンでキーがあるとき） */
@Composable
private fun SayBox() {
    var text by remember { mutableStateOf("") }
    val send = {
        val t = text.trim()
        if (t.isNotEmpty()) {
            Engine.aiSay(t)
            text = ""
        }
    }
    Row(Modifier.fillMaxWidth().imePadding(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(80) },
            singleLine = true,
            textStyle = TextStyle(color = Pal.Text, fontSize = 12.sp, fontFamily = PixelFont),
            cursorBrush = SolidColor(Pal.Mint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier
                .weight(1f)
                .background(Pal.Black)
                .border(1.dp, Pal.Border)
                .padding(horizontal = 8.dp, vertical = 9.dp),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("SAY SOMETHING TO DJ", color = Pal.Muted, fontSize = 12.sp, maxLines = 1)
                    inner()
                }
            }
        )
        PxChip("SEND", text.isNotBlank(), Pal.Mint) { send() }
    }
}

/** 1 ビットのドット絵の DJ を置く横長の帯（64×24 の格子を最近傍で拡大）。いまは仮の絵：サングラスのお豆腐が拍ごとに 1 ドット弾む */
@Composable
fun DjCharacter(beatPhase: Float, bar: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Color.Black)) {
        val cell = minOf(this.size.width / 64f, this.size.height / 24f).toInt().coerceAtLeast(1)
        val ox = ((this.size.width - cell * 24) / 2f).toInt().toFloat()
        val oy = ((this.size.height - cell * 24) / 2f).toInt().toFloat()
        val bob = if (beatPhase < 0.3f) 1 else 0
        val cs = Size(cell.toFloat(), cell.toFloat())
        fun px(x: Int, y: Int, c: Color) {
            drawRect(c, Offset(ox + x * cell, oy + (y + bob) * cell), cs)
        }
        for (y in 6..18) for (x in 6..17) px(x, y, Color.White)
        // サングラス
        for (x in 7..10) for (y in 10..11) px(x, y, Color.Black)
        for (x in 13..16) for (y in 10..11) px(x, y, Color.Black)
        px(11, 10, Color.Black)
        px(12, 10, Color.Black)
        // 口
        for (x in 10..13) px(x, 15, Color.Black)
        // 小節ごとに頭のヘッドホンの片側が動く
        val ear = if ((bar and 1) == 0) 4 else 5
        for (y in 9..13) px(ear, y, Color.White)
        for (y in 9..13) px(19 - ear + 4, y, Color.White)
    }
}

/** AI の一言（オンのときだけ） */
@Composable
fun AiLine() {
    val intent by AiDj.intent.collectAsState()
    if (Prefs.aiOn && intent.isNotEmpty()) {
        Text("AI: $intent", color = Pal.Purple, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 全体への評価の直後だけ出る「UNDO」（5 秒） */
@Composable
fun OverallUndo() {
    val mark by Learn.mark.collectAsState()
    val m = mark
    LaunchedEffect(m?.rid) {
        if (m != null) {
            delay(5000)
            Learn.clearMark(m.rid)
        }
    }
    if (m != null && m.target == "ALL") {
        PxBtn({ Engine.undoRating(m.rid) }, Modifier.height(24.dp), border = Pal.Amber) {
            Text("UNDO", color = Pal.Amber, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

/** 層の一覧（高い音が上）。行をタップすると、その行に LIKE・DISLIKE が出る。多いときはここだけスクロール */
@Composable
fun LaneList(np: NowPlaying, modifier: Modifier) {
    var sel by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    val rev by Learn.rev.collectAsState()
    val mark by Learn.mark.collectAsState()
    LaunchedEffect(Unit) {
        while (true) {
            delay(33)
            tick++
        }
    }
    LaunchedEffect(mark?.rid) {
        val m = mark
        if (m != null) {
            delay(5000)
            Learn.clearMark(m.rid)
        }
    }
    if (np.lanes.isEmpty()) {
        Text("NO LANES YET", color = Pal.Muted, fontSize = 8.sp)
        return
    }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (l in np.lanes) {
            LaneRow(
                l, np.step, tick, sel == l.key, if (rev >= 0) Learn.laneState(l.key) else 0, mark,
                onTap = { sel = if (sel == l.key) "" else l.key },
                modifier = Modifier.fillMaxWidth().height(30.dp)
            )
        }
    }
}

@Composable
fun LaneRow(
    l: LaneUi, step: Int, tick: Int, selected: Boolean, state: Int, mark: Learn.Mark?,
    onTap: () -> Unit, modifier: Modifier
) {
    val bandCol = if (l.band == 2) Pal.Purple else if (l.band == 1) Pal.Mint else Pal.Amber
    val bandTxt = if (l.band == 2) "H" else if (l.band == 1) "M" else "L"
    Row(
        modifier
            .background(if (selected) Pal.Card2 else Color.Transparent)
            .clickable(onClick = onTap)
            .alpha(if (l.on) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(Modifier.width(58.dp)) {
            Text(PixText.laneName(l), color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Clip)
            val ds = PixText.laneDesign(l)
            if (ds.isNotEmpty()) Text(ds, color = Pal.Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.width(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(bandTxt, color = bandCol, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            if (l.note.isNotEmpty()) Text(l.note, color = Pal.Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Clip)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp)) {
            val t = tick
            val lvArr = Engine.laneLevels()
            val lvv = if (lvArr != null && l.slot < lvArr.size) lvArr[l.slot] else 0f
            val w = this.size.width
            val gap = 1.dp.toPx()
            val cw = (w - gap * 15) / 16f
            for (s in 0 until 16) {
                val v = l.steps[s]
                val cur = s == step
                val col = if (v == 2) (if (cur) Color.White else bandCol)
                else if (v == 1) bandCol.copy(alpha = 0.25f)
                else if (cur) Pal.Border else Pal.Card2
                drawRect(col, Offset(s * (cw + gap), 0f), Size(cw, this.size.height))
            }
            if (lvv > 0.55f && t >= 0) {
                drawRect(bandCol.copy(alpha = (lvv - 0.5f) * 0.4f), Offset(0f, 0f), Size(w, this.size.height))
            }
        }
        if (selected) {
            if (mark != null && mark.target == l.key) {
                Text(
                    "UNDO",
                    color = Pal.Amber,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { Engine.undoRating(mark.rid) }.padding(horizontal = 3.dp, vertical = 4.dp)
                )
            }
            LaneAct(false, state < 0, Pal.Purple) { Engine.rateLane(l, -1) }
            LaneAct(true, state > 0, Pal.Mint) { Engine.rateLane(l, 1) }
        } else {
            Canvas(Modifier.width(6.dp).fillMaxHeight().padding(vertical = 3.dp)) {
                val t = tick
                val lvArr = Engine.laneLevels()
                val lvv = if (lvArr != null && l.slot < lvArr.size) lvArr[l.slot] else 0f
                drawRect(Pal.Card2, Offset(0f, 0f), Size(this.size.width, this.size.height))
                val h = this.size.height * lvv.coerceIn(0f, 1f)
                if (t >= 0) drawRect(bandCol, Offset(0f, this.size.height - h), Size(this.size.width, h))
            }
        }
    }
}

/** 層の行に出る LIKE（上向き）・DISLIKE（下向き）の小さなボタン */
@Composable
fun LaneAct(up: Boolean, on: Boolean, color: Color, onClick: () -> Unit) {
    PxBtn(onClick, Modifier.size(26.dp), bg = if (on) color.copy(alpha = 0.3f) else Pal.Black, border = if (on) color else Pal.Border) {
        PixIcon(Px.thumb, if (on) color else Pal.Muted, 14.dp, flipY = !up)
    }
}
