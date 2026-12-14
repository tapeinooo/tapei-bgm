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

/** 設定：上に UPDATE、その下にタブ（PLAY / TASTE / AI / SAVED / APP）。最後に開いたタブを覚える */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPlaySeed: (Long, Int, Int, Long) -> Unit) {
    var tab by remember { mutableIntStateOf(Prefs.settingsTab.coerceIn(0, 4)) }
    var favs by remember { mutableStateOf(Prefs.favorites()) }
    var enabled by remember { mutableStateOf(Prefs.enabledFlavours8()) }
    var length by remember { mutableIntStateOf(Prefs.songLength) }
    var xfade by remember { mutableStateOf(Prefs.crossfade) }
    var sleepMin by remember { mutableIntStateOf(Prefs.sleepMinutes) }
    var vol by remember { mutableFloatStateOf(Prefs.volume) }
    var mood by remember { mutableIntStateOf(Prefs.request) }
    var removed by remember { mutableStateOf<Pair<Int, Prefs.Fav>?>(null) }
    val sleepEnd by Engine.sleepEnd.collectAsState()
    val rev by Learn.rev.collectAsState()
    val aiStatus by AiDj.status.collectAsState()
    val modelLine by AiDj.modelLine.collectAsState()
    val usageLine by AiDj.usageLine.collectAsState()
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
    LaunchedEffect(tab) { if (tab != 1) Engine.stopPreview() }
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
            Text("SETTINGS", color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        UpdateSection()

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val names = listOf("PLAY", "TASTE", "AI", "SAVED", "APP")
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
                    PxPanel("MOOD") {
                        for (row in (0..5).chunked(3)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (i in row) {
                                    PxChip(Req10.en[i], mood == i, Pal.Mint, Modifier.weight(1f)) {
                                        mood = i
                                        Engine.setRequest(i)
                                    }
                                }
                            }
                        }
                        Hint("START MOOD. AUTO LETS THE DJ CHOOSE.")
                    }

                    PxPanel("FLAVOURS", accent = Pal.Purple) {
                        for (row in (0 until Fl9.N).chunked(4)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (k in row) {
                                    val id = Fl9.ids[k]
                                    PxChip(PixText.flavour[k], enabled.contains(id), Pal.Purple, Modifier.weight(1f)) {
                                        val on = enabled.contains(id)
                                        if (!(on && enabled.count { Fl9.has(it) } <= 1)) {
                                            Prefs.setFlavour8Enabled(id, !on)
                                            enabled = Prefs.enabledFlavours8()
                                        }
                                    }
                                }
                            }
                        }
                        Hint("OFF FLAVOURS STOP AT THE NEXT NEXT OR RESTART.")
                    }

                    PxPanel("SLEEP TIMER", accent = Pal.Amber) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (m in listOf(0, 15, 30, 60, 90)) {
                                PxChip(if (m == 0) "OFF" else "${m}M", sleepMin == m, Pal.Amber, Modifier.weight(1f)) {
                                    sleepMin = m
                                    Prefs.sleepMinutes = m
                                    Engine.setSleepMinutes(m)
                                    now = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                        if (sleepEnd > 0L) {
                            val sec = ((sleepEnd - now) / 1000L).coerceAtLeast(0L)
                            Text("LEFT ${sec / 60L}:${(sec % 60L).toString().padStart(2, '0')}", color = Pal.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    PxPanel("VOLUME") {
                        PxSlider(vol, {
                            vol = it
                            Engine.setVolume(it)
                        })
                    }

                    PxPanel("OLD SONGS", accent = Pal.Muted) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val labels = listOf("SHORT", "NORMAL", "LONG")
                            for (i in labels.indices) {
                                PxChip(labels[i], length == i, Pal.Mint, Modifier.weight(1f)) {
                                    length = i
                                    Prefs.songLength = i
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("CROSSFADE", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(xfade) {
                                xfade = it
                                Prefs.crossfade = it
                            }
                        }
                    }
                }

                1 -> {
                    val sm = if (rev >= 0) Learn.summaryEn() else Pair<List<String>, List<String>>(emptyList(), emptyList())
                    val pool = if (rev >= 0) Learn.pool() else emptyList()
                    PxPanel("LEARNED") {
                        if (sm.first.isEmpty() && sm.second.isEmpty()) Hint("TAP LIKE OR DISLIKE TO TEACH THE DJ.")
                        if (sm.first.isNotEmpty()) Text("LIKES: " + sm.first.joinToString(", "), color = Pal.Mint, fontSize = 8.sp)
                        if (sm.second.isNotEmpty()) Text("DISLIKES: " + sm.second.joinToString(", "), color = Pal.Purple, fontSize = 8.sp)
                    }

                    val u = poolUndo
                    if (u != null) {
                        Row(
                            Modifier.fillMaxWidth().background(Pal.Card2).border(1.dp, Pal.Border).padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("CHANGED " + Names10.en(u.key), color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconSq(Px.cross, Pal.Muted, { poolUndo = null })
                            IconSq(Px.check, Pal.Mint, {
                                clearKey(u.key)
                                if (u.wasRated) Engine.rateKey(u.key, u.prevSign)
                                poolUndo = null
                            }, on = true)
                        }
                    }

                    if (!np.playing) Hint("PRESS PLAY ON HOME TO HEAR PREVIEWS.", Pal.Amber)
                    val liked = pool.filter { it.score > 0f }
                    val disliked = pool.filter { it.score < 0f }
                    for (grp in 0..1) {
                        val items = if (grp == 0) liked else disliked
                        PxPanel(if (grp == 0) "LIKED" else "DISLIKED", accent = if (grp == 0) Pal.Mint else Pal.Purple) {
                            if (items.isEmpty()) Hint("NOTHING YET")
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
                        PxPanel("RECENT RATINGS", accent = Pal.Amber) {
                            for (rc in recent) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val name = when (rc.kind) {
                                        "all" -> "ALL"
                                        "skip" -> "SKIPPED"
                                        else -> Names10.en(rc.target)
                                    }
                                    Text(name, color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (rc.kind != "skip") {
                                        Text(if (rc.sign > 0) "LIKE" else "DISLIKE", color = if (rc.sign > 0) Pal.Mint else Pal.Purple, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IconSq(Px.cross, Pal.Muted, { Engine.undoRating(rc.id) }, size = 24)
                                }
                            }
                        }
                    }

                    PxPanel("RESET LIKES", accent = Pal.Purple) {
                        if (confirmReset) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("FORGET EVERYTHING?", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                IconSq(Px.cross, Pal.Muted, { confirmReset = false }, size = 34)
                                IconSq(Px.check, Pal.Mint, {
                                    Learn.reset()
                                    confirmReset = false
                                    resetDone = true
                                }, on = true, size = 34)
                            }
                        } else if (resetDone) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("RESET DONE", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                PxChip("UNDO", true, Pal.Amber, small = true) {
                                    Learn.undoReset()
                                    resetDone = false
                                }
                            }
                        } else {
                            PxChip("RESET LIKES", false, Pal.Purple) { confirmReset = true }
                        }
                    }
                }

                2 -> {
                    PxPanel("AI DJ") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("AI DJ", color = Pal.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            PxSwitch(aiOn) {
                                aiOn = it
                                Prefs.aiOn = it
                            }
                        }
                        Text("API KEY", color = Pal.Muted, fontSize = 8.sp)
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
                    }
                    PxPanel("MODEL", accent = Pal.Purple) {
                        Text(modelLine, color = Pal.Text, fontSize = 8.sp)
                        if (aiStatus.isNotEmpty()) Text("LAST: $aiStatus", color = Pal.Muted, fontSize = 8.sp)
                        if (usageLine.isNotEmpty()) Text(usageLine, color = Pal.Muted, fontSize = 8.sp)
                        Hint("THE DJ PICKS MODELS BY ITSELF. BIG ONES ARE USED RARELY.")
                    }
                }

                3 -> {
                    PxPanel("FAVORITES", accent = Pal.Amber) {
                        if (favs.isEmpty()) Hint("TAP FAV ON HOME TO SAVE THE CURRENT MIX.")
                        for (f in favs) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconSq(Px.play, Pal.Mint, { onPlaySeed(f.seed, f.ver, f.seg, f.mask) }, on = true, size = 34)
                                Column(Modifier.weight(1f)) {
                                    Text(PixText.favTitle(f.title), color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(PixText.favSub(f.genre, f.date), color = Pal.Muted, fontSize = 8.sp, maxLines = 1)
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
                                Text("REMOVED " + PixText.favTitle(r.second.title), color = Pal.Text, fontSize = 8.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    PxPanel("ABOUT") {
                        Text("TAPEI DJ  v${BuildConfig.VERSION_NAME}", color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Hint("ENDLESS MINIMAL TECHNO. ALL SOUNDS ARE MADE ON THE DEVICE.")
                    }
                    PxPanel("FONT", accent = Pal.Purple) {
                        Hint("SILKSCREEN BY JASON KOTTKE, SIL OPEN FONT LICENSE 1.1.")
                    }
                    PxPanel("NETWORK", accent = Pal.Amber) {
                        Hint("THE APP ONLY USES THE NETWORK TO CHECK FOR UPDATES, AND FOR THE AI DJ IF IT IS ON. YOUR KEY STAYS ON THIS DEVICE.")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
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
            Text(Names10.en(item.key), color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
