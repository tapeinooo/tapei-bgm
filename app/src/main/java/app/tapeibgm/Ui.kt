package app.tapeibgm

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 画面の色 */
object Pal {
    val Bg = Color(0xFF0E1117)
    val Card = Color(0xFF161B22)
    val Card2 = Color(0xFF1C222B)
    val Border = Color(0xFF2A313C)
    val Mint = Color(0xFF4ADE9A)
    val Purple = Color(0xFFA78BFA)
    val Amber = Color(0xFFF5B544)
    val Text = Color(0xFFE6EDF3)
    val Muted = Color(0xFF8B949E)
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Pal.Card)
            .border(1.dp, Pal.Border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Pal.Mint, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        color = if (selected) Pal.Bg else Pal.Text,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) color else Color.Transparent)
            .border(1.dp, if (selected) color else Pal.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

/** 表示だけの小さなタグ */
@Composable
fun Tag(text: String, color: Color) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun CircleBtn(dp: Dp, bg: Color, border: Color?, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(dp)
            .clip(CircleShape)
            .background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** 再生・一時停止・次へのマーク（自分で描く） */
@Composable
fun TransportIcon(kind: Int, color: Color, dp: Dp) {
    Canvas(Modifier.size(dp)) {
        val w = this.size.width
        val h = this.size.height
        when (kind) {
            0 -> {
                val p = Path()
                p.moveTo(w * 0.22f, h * 0.1f)
                p.lineTo(w * 0.92f, h * 0.5f)
                p.lineTo(w * 0.22f, h * 0.9f)
                p.close()
                drawPath(p, color)
            }
            1 -> {
                drawRect(color, Offset(w * 0.15f, h * 0.1f), Size(w * 0.25f, h * 0.8f))
                drawRect(color, Offset(w * 0.6f, h * 0.1f), Size(w * 0.25f, h * 0.8f))
            }
            else -> {
                val p = Path()
                p.moveTo(w * 0.1f, h * 0.15f)
                p.lineTo(w * 0.68f, h * 0.5f)
                p.lineTo(w * 0.1f, h * 0.85f)
                p.close()
                drawPath(p, color)
                drawRect(color, Offset(w * 0.74f, h * 0.15f), Size(w * 0.16f, h * 0.7f))
            }
        }
    }
}

@Composable
fun HomeScreen(onPlay: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val np by Engine.state.collectAsState()
    var fav by remember(np.seed, np.ver, np.seg) { mutableStateOf(Prefs.isFavorite(np.seed, np.ver, np.seg)) }
    val rev by Learn.rev.collectAsState()
    // 1 画面に収める（スクロールしない）。高さが余ったぶんはスペクトルと鍵盤が使う
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UpdateBanner()

        // ジャンル・キー・テンポ（流れの移り変わり先があれば添える）
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (np.genre.isNotEmpty()) Tag(np.genre, Pal.Purple)
            if (np.keyName.isNotEmpty()) Tag(np.keyName, Pal.Purple)
            if (np.bpm > 0) Tag("♩ ${np.bpm}", Pal.Purple)
            if (np.ver >= 8 && !np.morph.contains("×")) Tag(np.morph, Pal.Mint)
            else if (np.ver == 7 && np.morph.startsWith("ミックス中")) Tag("ミックス中", Pal.Mint)
            if (!np.stream && np.sectionName.isNotEmpty()) Tag(np.sectionName, Pal.Mint)
        }

        // 進行の名前と並び
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                np.progName, color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (np.progAlt.isNotEmpty()) {
                Text(np.progAlt, color = Pal.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (np.progLine.isNotEmpty()) {
            val shape = RoundedCornerShape(12.dp)
            Text(
                np.progLine,
                color = Pal.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Pal.Card)
                    .border(1.dp, Pal.Border, shape)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }

        MainCard(np, Modifier.weight(1f))

        // 変化のようす（v3）／曲の進み具合（昔の曲）
        if (np.stream) {
            val left = np.barsLeft + 1
            val txt = if (np.ver >= 8) {
                "${np.morph}  ·  あと $left 小節で次の変化点"
            } else if (np.ver >= 7) {
                "${np.morph}  ·  あと $left 小節で次のトラック"
            } else if (np.ver >= 6) {
                if (np.morph.isNotEmpty()) np.morph else "あと $left 小節でつなぎ"
            } else if (np.morph.isNotEmpty()) "変化中  ${np.morph}  ·  あと $left 小節" else "変化中  ·  あと $left 小節で次の変化"
            Text(txt, color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(np.title, color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LinearProgressIndicator(
                    progress = { np.progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Pal.Mint,
                    trackColor = Pal.Border
                )
            }
        }

        // v11：DJ へのリクエスト（おまかせ・集中・ノリ…）とつまみ
        if (np.ver >= 11) RequestBar(np)

        // 操作ボタン（親指が届く下のほう）
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (np.ver >= 10) 8.dp else 14.dp)) {
            CircleBtn(
                if (np.ver >= 10) 54.dp else 60.dp, Pal.Mint, null,
                onClick = {
                    if (np.playing) sendService(ctx, PlayerService.ACTION_PAUSE) else onPlay()
                }
            ) { TransportIcon(if (np.playing) 1 else 0, Pal.Bg, 26.dp) }
            CircleBtn(if (np.ver >= 10) 46.dp else 50.dp, Pal.Card, Pal.Border, onClick = { sendService(ctx, PlayerService.ACTION_NEXT) }) {
                TransportIcon(2, Pal.Text, 20.dp)
            }
            CircleBtn(if (np.ver >= 10) 46.dp else 50.dp, Pal.Card, if (fav) Pal.Amber else Pal.Border, onClick = {
                if (fav) {
                    Prefs.removeFavorite(np.seed, np.ver, np.seg)
                } else {
                    val sub = if (np.stream) "${np.bpm}BPM · ${np.progName}" else np.genre
                    Prefs.addFavorite(np.seed, np.ver, np.title, sub, np.seg, np.mask, if (np.ver >= 10) Engine.currentLog() else "")
                }
                fav = !fav
            }) {
                Text(if (fav) "★" else "☆", color = if (fav) Pal.Amber else Pal.Muted, fontSize = 24.sp)
            }
            if (np.ver >= 10) {
                val st = if (rev >= 0) Learn.allState() else 0
                CircleBtn(42.dp, if (st < 0) Pal.Purple.copy(alpha = 0.3f) else Pal.Card, if (st < 0) Pal.Purple else Pal.Border, onClick = { Engine.rateAll(-1) }) {
                    Text("👎", fontSize = 18.sp)
                }
                CircleBtn(42.dp, if (st > 0) Pal.Mint.copy(alpha = 0.3f) else Pal.Card, if (st > 0) Pal.Mint else Pal.Border, onClick = { Engine.rateAll(1) }) {
                    Text("👍", fontSize = 18.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            CircleBtn(44.dp, Pal.Card, Pal.Border, onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "設定", tint = Pal.Muted)
            }
        }
        Text(
            "版 ${BuildConfig.VERSION_NAME}",
            color = Pal.Muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun MainCard(np: NowPlaying, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Pal.Card)
            .border(1.dp, Pal.Border, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (np.ver >= 10) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                DjCharacter(np.beatPhase, np.bar, Modifier.size(130.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(np.progAlt, color = Pal.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    AiLine()
                    OverallUndo()
                }
            }
            LaneList(np, Modifier.fillMaxWidth().weight(1f))
            return@Column
        }
        if (np.ver >= 8) {
            Text(np.progAlt, color = Pal.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SeqView(np, Modifier.fillMaxWidth().weight(1f).heightIn(min = 60.dp))
            DjCharacter(np.beatPhase, np.bar, Modifier.size(130.dp).align(Alignment.CenterHorizontally))
            return@Column
        }
        // コードのカード（多いときは、いまのコードを含む 8 個だけ）
        val all = np.chords.withIndex().toList()
        val pageStart = if (all.size <= 8) 0 else (maxOf(np.chordIndex, 0) / 8) * 8
        val shown = all.drop(pageStart).take(8)
        for (row in shown.chunked(4)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (iv in row) {
                    ChordCard(iv.value, iv.index == np.chordIndex, np.chordFrac, Modifier.weight(1f).alpha(if (np.drumsOnly) 0.28f else 1f))
                }
                for (k in row.size until 4) Spacer(Modifier.weight(1f))
            }
        }

        // いまのコード（コンパクトに 2 行）
        val cur = np.chords.getOrNull(np.chordIndex)
        if (np.drumsOnly) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ドラムだけ", color = Pal.Amber, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Tag("DRUMS ONLY", Pal.Amber)
            }
            Text("コードもベースもお休み中", color = Pal.Muted, fontSize = 12.sp, maxLines = 1)
        } else if (cur != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cur.symbol, color = Pal.Mint, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(cur.degree, color = Pal.Purple, fontSize = 14.sp, maxLines = 1)
                Text(
                    cur.func, color = Pal.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (np.bassPc >= 0) Tag("BASS " + Theory.noteName(np.bassPc, np.flats), Pal.Amber)
                Text("TONES", color = Pal.Muted, fontSize = 10.sp)
                for (pc in np.tonesPc) Tag(Theory.noteName(pc, np.flats), Pal.Mint)
            }
        }

        // 余った高さはスペクトルと鍵盤で分け合う
        DjCharacter(np.beatPhase, np.bar, Modifier.size(130.dp).align(Alignment.CenterHorizontally))
        Piano(np, Modifier.fillMaxWidth().weight(1f).heightIn(min = 40.dp))
    }
}

/** v8：ステップシーケンサー風の表示（16 ステップ × 鳴っている層。いまのステップを明るく） */
@Composable
fun SeqView(np: NowPlaying, modifier: Modifier) {
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.LEFT
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    Canvas(modifier) {
        val rows = np.seqNames.size
        if (rows == 0) return@Canvas
        val w = this.size.width
        val h = this.size.height
        val labelW = 46.dp.toPx()
        val gap = 2.dp.toPx()
        val cw = (w - labelW - gap * 15) / 16f
        val rh = (h - gap * (rows - 1)) / rows
        paint.textSize = (rh * 0.6f).coerceAtMost(11.sp.toPx())
        paint.color = Pal.Muted.toArgb()
        for (r in 0 until rows) {
            val y = r * (rh + gap)
            drawIntoCanvas { it.nativeCanvas.drawText(np.seqNames[r], 0f, y + rh * 0.75f, paint) }
            for (s in 0 until 16) {
                val v = np.seqSteps.getOrElse(r * 16 + s) { 0 }
                val cur = s == np.step
                val base = if (r == 0) Pal.Amber else if (r == 1) Pal.Purple else Pal.Mint
                val col = if (v == 2) (if (cur) Color.White else base)
                else if (v == 1) base.copy(alpha = 0.25f)
                else if (cur) Pal.Border else Pal.Card2
                drawRoundRect(
                    color = col,
                    topLeft = Offset(labelW + s * (cw + gap), y),
                    size = Size(cw, rh),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun ChordCard(c: ChordUi, current: Boolean, frac: Float, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (current) Pal.Mint.copy(alpha = 0.16f) else Pal.Card2)
            .border(1.dp, if (current) Pal.Mint else Pal.Border, shape)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            c.symbol,
            color = if (current) Pal.Mint else Pal.Text,
            fontSize = if (c.symbol.length > 5) 12.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(c.degree, color = Pal.Muted, fontSize = 10.sp, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(Pal.Border)) {
            if (current) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Pal.Mint))
            }
        }
    }
}

/** 1 ビットのドット絵の DJ を置く四角い場所（24×24 の格子を最近傍で拡大）。いまは仮の絵：サングラスのお豆腐が拍ごとに 1 ドット弾む */
@Composable
fun DjCharacter(beatPhase: Float, bar: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Color.Black)) {
        val n = 24
        val cell = (minOf(this.size.width, this.size.height) / n).toInt().coerceAtLeast(1)
        val ox = ((this.size.width - cell * n) / 2f).toInt().toFloat()
        val oy = ((this.size.height - cell * n) / 2f).toInt().toFloat()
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

@Composable
fun Piano(np: NowPlaying, modifier: Modifier) {
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    val whiteCol = Color(0xFFE5E7EB)
    val blackCol = Color(0xFF1B1F27)
    Canvas(modifier) {
        val w = this.size.width
        val h = this.size.height
        val whites = intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val nW = 14
        val kw = w / nW
        paint.textSize = 11.sp.toPx()
        paint.color = Pal.Bg.toArgb()
        for (i in 0 until nW) {
            val pc = whites[i % 7]
            val oct = i / 7
            val isBass = np.bassPc == pc && oct == 0
            val isTone = np.tonesPc.contains(pc)
            val col = if (isBass) Pal.Amber else if (isTone) Pal.Mint else whiteCol
            drawRect(col, Offset(i * kw + 1f, 0f), Size(kw - 2f, h))
            if (isBass || isTone) {
                val name = Theory.noteName(pc, np.flats)
                drawIntoCanvas { it.nativeCanvas.drawText(name, i * kw + kw / 2f, h - 8.dp.toPx(), paint) }
            }
        }
        for (i in 0 until nW - 1) {
            val m = i % 7
            if (m == 2 || m == 6) continue
            val pc = whites[m] + 1
            val oct = i / 7
            val isBass = np.bassPc == pc && oct == 0
            val isTone = np.tonesPc.contains(pc)
            val col = if (isBass) Pal.Amber else if (isTone) Pal.Mint else blackCol
            val bw = kw * 0.6f
            val x = (i + 1) * kw - bw / 2f
            drawRect(col, Offset(x, 0f), Size(bw, h * 0.6f))
            if (isBass || isTone) {
                val name = Theory.noteName(pc, np.flats)
                drawIntoCanvas { it.nativeCanvas.drawText(name, x + bw / 2f, h * 0.6f - 8.dp.toPx(), paint) }
            }
        }
    }
}

/** AI の一言（オンのときだけ） */
@Composable
fun AiLine() {
    val intent by AiDj.intent.collectAsState()
    if (Prefs.aiOn && intent.isNotEmpty()) {
        Text("AI：$intent", color = Pal.Purple, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 全体への評価の直後だけ出る「元に戻す」（5 秒） */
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
        Text(
            "元に戻す ↩",
            color = Pal.Amber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Pal.Amber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable { Engine.undoRating(m.rid) }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** 層の一覧（高い音が上）。行をタップすると、その行のとなりに 👎 苦手・👍 好き が出る */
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (l in np.lanes) {
            LaneRow(
                l, np.step, tick, sel == l.key, if (rev >= 0) Learn.laneState(l.key) else 0, mark,
                onTap = { sel = if (sel == l.key) "" else l.key },
                modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 26.dp, max = 46.dp)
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
    val bandTxt = if (l.band == 2) "高" else if (l.band == 1) "中" else "低"
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) Pal.Card2 else Color.Transparent)
            .clickable(onClick = onTap)
            .alpha(if (l.on) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(Modifier.width(66.dp)) {
            Text(l.ja, color = Pal.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(l.en, color = Pal.Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(bandTxt, color = bandCol, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (l.note.isNotEmpty()) Text(l.note, color = Pal.Muted, fontSize = 8.sp, maxLines = 1)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp)) {
            val t = tick
            val lvArr = Engine.laneLevels()
            val lvv = if (lvArr != null && l.slot < lvArr.size) lvArr[l.slot] else 0f
            val w = this.size.width
            val gap = 2.dp.toPx()
            val cw = (w - gap * 15) / 16f
            for (s in 0 until 16) {
                val v = l.steps[s]
                val cur = s == step
                val col = if (v == 2) (if (cur) Color.White else bandCol)
                else if (v == 1) bandCol.copy(alpha = 0.25f)
                else if (cur) Pal.Border else Pal.Card2
                drawRoundRect(
                    color = col,
                    topLeft = Offset(s * (cw + gap), 0f),
                    size = Size(cw, this.size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
            if (lvv > 0.55f && t >= 0) {
                drawRect(bandCol.copy(alpha = (lvv - 0.5f) * 0.4f), Offset(0f, 0f), Size(w, this.size.height))
            }
        }
        if (selected) {
            if (mark != null && mark.target == l.key) {
                Text(
                    "元に戻す ↩",
                    color = Pal.Amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { Engine.undoRating(mark.rid) }.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            LaneAct("👎", "苦手", state < 0, Pal.Purple) { Engine.rateLane(l, -1) }
            LaneAct("👍", "好き", state > 0, Pal.Mint) { Engine.rateLane(l, 1) }
        } else {
            Canvas(Modifier.width(8.dp).fillMaxHeight().padding(vertical = 3.dp)) {
                val t = tick
                val lvArr = Engine.laneLevels()
                val lvv = if (lvArr != null && l.slot < lvArr.size) lvArr[l.slot] else 0f
                drawRoundRect(Pal.Card2, Offset(0f, 0f), Size(this.size.width, this.size.height), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                val h = this.size.height * lvv.coerceIn(0f, 1f)
                if (t >= 0) drawRoundRect(bandCol, Offset(0f, this.size.height - h), Size(this.size.width, h), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
            }
        }
    }
}

@Composable
fun LaneAct(icon: String, word: String, on: Boolean, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .clip(shape)
            .background(if (on) color.copy(alpha = 0.3f) else Color.Transparent)
            .border(1.dp, if (on) color else Pal.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 14.sp)
        Text(word, color = Pal.Muted, fontSize = 8.sp)
    }
}
