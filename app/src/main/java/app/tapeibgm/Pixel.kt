package app.tapeibgm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ピクセルフォント（Silkscreen、OFL。font-licenses/silkscreen-OFL.txt）。日本語の字は無いので画面には英語だけを出す */
val PixelFont = FontFamily(
    Font(R.font.silkscreen_regular, FontWeight.Normal),
    Font(R.font.silkscreen_bold, FontWeight.Bold)
)

/** すべての文字スタイルをピクセルフォントにした Typography */
fun pixelTypography(): Typography {
    val b = Typography()
    fun f(t: TextStyle): TextStyle = t.copy(fontFamily = PixelFont, letterSpacing = 0.sp)
    return Typography(
        displayLarge = f(b.displayLarge), displayMedium = f(b.displayMedium), displaySmall = f(b.displaySmall),
        headlineLarge = f(b.headlineLarge), headlineMedium = f(b.headlineMedium), headlineSmall = f(b.headlineSmall),
        titleLarge = f(b.titleLarge), titleMedium = f(b.titleMedium), titleSmall = f(b.titleSmall),
        bodyLarge = f(b.bodyLarge), bodyMedium = f(b.bodyMedium), bodySmall = f(b.bodySmall),
        labelLarge = f(b.labelLarge), labelMedium = f(b.labelMedium), labelSmall = f(b.labelSmall)
    )
}

/** 画面に出す英語の言葉（元は日本語の表示を、短い英語に置き換える） */
object PixText {
    /** 味の名前（Fl10.ids と同じ並び） */
    val flavour = arrayOf("MICRO", "DEEP", "DUB", "CLICK", "JACK", "ROLL", "PERC", "ACID")

    /** 流れの小さな出来事の表示（元は日本語）→ 英語。知らないものは空（出さない） */
    fun tag(ja: String): String {
        if (ja.isEmpty() || ja.contains("×")) return ""
        // v14：もう英語の表示（例「PHASE 5/16 · Am7」）はそのまま出す
        if (ja.all { it.code < 256 }) return ja
        return when (ja) {
            "パーカッション追加" -> "ADD PERC"
            "パーカッション抜け" -> "DROP PERC"
            "パーカッション入れ替え中" -> "SWAPPING PERC"
            "パーカッション総入れ替え", "パーカッション総入れ替え（後半）" -> "NEW PERCS"
            "パーカッション変化" -> "PERC CHANGE"
            "キック変化" -> "KICK CHANGE"
            "ベース変化" -> "BASS CHANGE"
            "スタブ変化" -> "STAB CHANGE"
            "ブレイクダウン" -> "BREAKDOWN"
            "ストリップ（キックと 1 本だけ）" -> "STRIPPED"
            "キー移動" -> "KEY CHANGE"
            "キックのリズム変化" -> "KICK RHYTHM"
            "すかすか：キックだけ" -> "KICK ONLY"
            "すかすか：キックとクリック" -> "KICK + CLICK"
            "すかすか：ベースだけ" -> "BASS ONLY"
            "すかすか：パルスだけ" -> "PULSE ONLY"
            "テンポ上げ" -> "TEMPO UP"
            "テンポ下げ" -> "TEMPO DOWN"
            "リム抜け" -> "DROP RIM"
            "ベース入れ替え中" -> "SWAPPING BASS"
            "ベース入れ替え中 · キー移動" -> "SWAPPING BASS + KEY"
            "スタブ入れ替え中" -> "SWAPPING STAB"
            "スタブ抜け" -> "DROP STAB"
            else -> ""
        }
    }

    /** 層の名前（キーの頭文字から）。パーカッションは種類の英語名 */
    fun laneName(l: LaneUi): String = when (l.key.firstOrNull()) {
        'K' -> "KICK"
        'B' -> "BASS"
        'S' -> "STAB"
        'U' -> "PULSE"
        'N' -> "FX"
        'M', 'C' -> if (l.id == 9001) "CELL 2" else "CELL"
        'W' -> "KICK"
        'V' -> "RUMBLE"
        'A' -> "BASS"
        'E' -> "PERC"
        'J' -> "HOOK"
        'I' -> "ATMO"
        else -> l.en
    }

    fun laneDesign(l: LaneUi): String = when (l.key.firstOrNull()) {
        'P', 'U' -> ""
        else -> l.en
    }

    /** お気に入りの題（「ダブ・ミニマル寄り · Am」など）を英語にする。分からなければ SAVED MIX */
    fun favTitle(title: String): String {
        val parts = title.split(" · ")
        val head = parts.firstOrNull() ?: return "SAVED MIX"
        val key = parts.getOrNull(1)?.takeIf { it.all { c -> c.code < 128 } } ?: ""
        var name = ""
        for (i in 0 until Fl10.N) {
            if (head.startsWith(Fl10.shortJa[i])) {
                name = flavour[i] + (if (head.endsWith("寄り")) " LEAN" else "")
                break
            }
        }
        if (name.isEmpty() && head.startsWith("ミニマル・ミックス")) name = "MIX"
        if (name.isEmpty()) name = if (head.all { it.code < 128 }) head.uppercase() else "SAVED MIX"
        return if (key.isEmpty()) name else "$name · $key"
    }

    /** お気に入りの 2 行目（BPM だけ拾う） */
    fun favSub(genre: String, date: String): String {
        val bpm = genre.substringBefore(" · ", "")
        val b = if (bpm.endsWith("BPM") && bpm.all { it.code < 128 }) "$bpm · " else ""
        return b + date
    }
}

/** 7×7 ほどの小さなドット絵（X が点） */
object Px {
    val play = arrayOf("X......", "XX.....", "XXX....", "XXXX...", "XXX....", "XX.....", "X......")
    val pause = arrayOf("XXX.XXX", "XXX.XXX", "XXX.XXX", "XXX.XXX", "XXX.XXX", "XXX.XXX", "XXX.XXX")
    val next = arrayOf("X.....X", "XX....X", "XXX...X", "XXXX..X", "XXX...X", "XX....X", "X.....X")
    val stop = arrayOf("XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX", "XXXXXXX")
    val starOn = arrayOf("...X...", "...X...", "XXXXXXX", ".XXXXX.", "..XXX..", ".XX.XX.", "XX...XX")
    val starOff = arrayOf("...X...", "..X.X..", "XXX.XXX", ".X...X.", "..X.X..", ".X...X.", "X.....X")
    val gear = arrayOf("...X...", ".XXXXX.", ".XX.XX.", "XX...XX", ".XX.XX.", ".XXXXX.", "...X...")
    val thumb = arrayOf("....X..", "...XX..", "XX.XXX.", "XX.XXXX", "XX.XXXX", "XX.XXX.", "XX.XX..")
    val chevR = arrayOf("X....", "XX...", "XXX..", "XX...", "X....")
    val chevD = arrayOf("XXXXXXX", ".XXXXX.", "..XXX..", "...X...")
    val back = arrayOf("..X....", ".XX....", "XXXXXXX", ".XX....", "..X....")
    val check = arrayOf("....X", "...XX", "X.XX.", ".XX..", "..X..")
    val cross = arrayOf("X...X", ".X.X.", "..X..", ".X.X.", "X...X")
}

/** ドット絵を Canvas に描く。1 ドットはちょうど整数ピクセルにして、くっきり見せる */
@Composable
fun PixIcon(rows: Array<String>, color: Color, dp: Dp, flipY: Boolean = false) {
    val nr = rows.size
    val nc = rows[0].length
    Canvas(Modifier.size(dp)) {
        val cell = Math.floor(minOf(this.size.width / nc, this.size.height / nr).toDouble()).toFloat().coerceAtLeast(1f)
        val ox = ((this.size.width - cell * nc) / 2f).toInt().toFloat()
        val oy = ((this.size.height - cell * nr) / 2f).toInt().toFloat()
        val cs = Size(cell, cell)
        for (r in 0 until nr) {
            val line = rows[if (flipY) nr - 1 - r else r]
            for (c in 0 until nc) {
                if (line[c] == 'X') drawRect(color, Offset(ox + c * cell, oy + r * cell), cs)
            }
        }
    }
}

/** 四角い押しボタン（ripple なし。押している間だけ色が変わる） */
@Composable
fun PxBtn(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color = Pal.Black,
    border: Color = Pal.Border,
    content: @Composable BoxScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier
            .background(if (pressed) border.copy(alpha = 0.45f) else bg)
            .border(1.dp, border)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** 文字だけのボタン／選択肢 */
@Composable
fun PxChip(text: String, selected: Boolean, color: Color = Pal.Mint, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) {
    PxBtn(
        onClick, modifier,
        bg = if (selected) color else Pal.Black,
        border = if (selected) color else Pal.Border
    ) {
        Text(
            text,
            color = if (selected) Pal.Bg else Pal.Text,
            fontSize = if (small) 8.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = if (small) 6.dp else 8.dp)
        )
    }
}

/** ON / OFF のスイッチ */
@Composable
fun PxSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    PxChip(if (on) "ON" else "OFF", on, Pal.Mint) { onChange(!on) }
}

/** 黒い枠つきの面（細い 1px の線。見出しは小さく） */
@Composable
fun PxPanel(title: String?, modifier: Modifier = Modifier, accent: Color = Pal.Mint, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Pal.Black)
            .border(1.dp, Pal.Border)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(6.dp).background(accent))
                Text(title, color = accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        content()
    }
}

/** 横に伸びるメーター（四角） */
@Composable
fun PxBar(frac: Float, color: Color, modifier: Modifier = Modifier, h: Dp = 6.dp) {
    val f = if (frac.isNaN()) 0f else frac.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(h).background(Pal.Card2)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(h).background(color))
    }
}

/** 四角い目盛りのスライダー（0〜1） */
@Composable
fun PxSlider(value: Float, onChange: (Float) -> Unit, color: Color = Pal.Mint, height: Dp = 30.dp) {
    var w by remember { mutableIntStateOf(1) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { w = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) { detectTapGestures { onChange((it.x / w).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onChange((change.position.x / w).coerceIn(0f, 1f))
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val n = 20
            val gap = 2.dp.toPx()
            val cw = (this.size.width - gap * (n - 1)) / n
            val lit = Math.round(value * n)
            for (i in 0 until n) {
                val hh = this.size.height * (0.4f + 0.6f * (i + 1) / n)
                drawRect(
                    if (i < lit) color else Pal.Card2,
                    Offset(i * (cw + gap), this.size.height - hh),
                    Size(cw, hh)
                )
            }
        }
    }
}
