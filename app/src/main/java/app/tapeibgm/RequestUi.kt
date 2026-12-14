package app.tapeibgm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun MiniChip(text: String, selected: Boolean, color: Color = Pal.Mint, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        color = if (selected) Pal.Bg else Pal.Text,
        fontSize = 12.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) color else Color.Transparent)
            .border(1.dp, if (selected) color else Pal.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    )
}

/** v11：DJ へのリクエスト（1 行）と、🎛 で開くつまみ・AI へのひとこと（ダイアログなし） */
@Composable
fun RequestBar(np: NowPlaying) {
    var sel by remember { mutableIntStateOf(Prefs.request) }
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val aiReady = Prefs.aiOn && Prefs.aiKey.isNotEmpty()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0..5) {
                MiniChip((if (i == 0) Req10.icons[0] else "") + Req10.names[i], sel == i) {
                    sel = i
                    Engine.setRequest(i)
                }
            }
            MiniChip("🎛", open, Pal.Purple) { open = !open }
        }
        if (sel == 0 && np.reqEff in 1..5) {
            Text(
                "おまかせ：いまは${Req10.names[np.reqEff]}",
                color = Pal.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (open) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniChip("🔉 もっと静かに", false) { Engine.nudgeReq(0) }
                MiniChip("🔊 もっと動きを", false) { Engine.nudgeReq(1) }
                MiniChip("♩↑ テンポ", false) { Engine.nudgeReq(2) }
                MiniChip("♩↓ テンポ", false) { Engine.nudgeReq(3) }
            }
            if (aiReady) {
                val shape = RoundedCornerShape(50)
                val send = {
                    val t = text.trim()
                    if (t.isNotEmpty()) {
                        Engine.aiSay(t)
                        text = ""
                    }
                }
                Row(
                    Modifier.fillMaxWidth().imePadding(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(80) },
                        singleLine = true,
                        textStyle = TextStyle(color = Pal.Text, fontSize = 13.sp),
                        cursorBrush = SolidColor(Pal.Mint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(Pal.Card)
                            .border(1.dp, Pal.Border, shape)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        decorationBox = { inner ->
                            Box {
                                if (text.isEmpty()) Text("DJにひとこと（例：もっとダブっぽく）", color = Pal.Muted, fontSize = 12.sp, maxLines = 1)
                                inner()
                            }
                        }
                    )
                    MiniChip("➤", text.isNotBlank()) { send() }
                }
            }
        }
    }
}
