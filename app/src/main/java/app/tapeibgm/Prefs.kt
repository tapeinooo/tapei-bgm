package app.tapeibgm

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 設定とお気に入りの保存（SharedPreferences） */
object Prefs {
    private var sp: SharedPreferences? = null

    /**
     * ver は曲の作り方の版（保存されていなければ 1＝最初の版）。同じ seed でも ver が違えば別の曲。
     * seg は v3 の流れの何区間目か（保存されていなければ 0）、mask は流れが使うジャンルの bit 集合（なければ -1＝全部）。
     * v1・v2 の曲では seg・mask は使わない。
     */
    data class Fav(
        val seed: Long, val title: String, val genre: String, val date: String, val ver: Int = 1,
        val seg: Int = 0, val mask: Long = -1L, val log: String = "", val name: String = ""
    )

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("tapeibgm", Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences = sp ?: throw IllegalStateException("Prefs.init が呼ばれていません")

    fun rawGet(key: String): String? = p().getString(key, null)

    fun rawPut(key: String, v: String) {
        p().edit().putString(key, v).apply()
    }

    // ---- AI のDJ（端末の中だけに保存。キーはアプリの外へは出さない） ----
    var aiOn: Boolean
        get() = p().getBoolean("ai_on", false)
        set(v) = p().edit().putBoolean("ai_on", v).apply()

    var aiKey: String
        get() = p().getString("ai_key", "") ?: ""
        set(v) = p().edit().putString("ai_key", v.trim()).apply()

    var aiModel: String
        get() = p().getString("ai_model", "gemini-2.5-flash-lite") ?: "gemini-2.5-flash-lite"
        set(v) = p().edit().putString("ai_model", v).apply()

    /** 設定で最後に開いたタブ */
    var settingsTab: Int
        get() = p().getInt("settings_tab", 0)
        set(v) = p().edit().putInt("settings_tab", v).apply()

    /** ホーム画面のダッシュボードを開いているか */
    var dashOpen: Boolean
        get() = p().getBoolean("dash_open2", true)
        set(v) = p().edit().putBoolean("dash_open2", v).apply()

    // ---- 参考曲ライブラリ（覚えた型） ----
    private const val REF_MAX = 60

    /** 型の一覧が変わるたびに増える（設定画面が見る） */
    val refRev = MutableStateFlow(0)

    /** 新しい曲を覚えた型から作る割合 0〜100 %（曲作りで使うのは、これからの版） */
    var refShare: Int
        get() = p().getInt("ref_share", 50).coerceIn(0, 100)
        set(v) = p().edit().putInt("ref_share", v.coerceIn(0, 100)).apply()

    /** 参考曲の型を曲作りに使うか（オフは割合 0 と同じ） */
    var refOn: Boolean
        get() = p().getBoolean("ref_on", true)
        set(v) = p().edit().putBoolean("ref_on", v).apply()

    /** 覚えた順（古いものが先） */
    @Synchronized
    fun refStyles(): List<RefStyle> {
        val s = p().getString("ref_styles", null) ?: return emptyList()
        val out = ArrayList<RefStyle>()
        try {
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(RefStyle.fromJson(o) ?: continue)
            }
        } catch (e: Exception) {
            // 読めなければ空として扱う
        }
        return out
    }

    private fun saveRefStyles(list: List<RefStyle>) {
        val arr = JSONArray()
        for (r in list) arr.put(r.toJson())
        p().edit().putString("ref_styles", arr.toString()).apply()
        refRev.value = refRev.value + 1
    }

    /** 足す。同じ動画の同じ場所は入れ替え。60 を超えたら、オフの古いものから（なければ古いものから）外す */
    @Synchronized
    fun addRefStyles(added: List<RefStyle>) {
        val list = refStyles().filter { old -> added.none { it.url == old.url && it.startSec == old.startSec } }.toMutableList()
        list.addAll(added)
        while (list.size > REF_MAX) {
            val off = list.indexOfFirst { !it.enabled }
            list.removeAt(if (off >= 0) off else 0)
        }
        saveRefStyles(list)
    }

    @Synchronized
    fun setRefEnabled(id: String, on: Boolean) {
        saveRefStyles(refStyles().map { if (it.id == id) it.copy(enabled = on) else it })
    }

    @Synchronized
    fun removeRefStyle(id: String) {
        saveRefStyles(refStyles().filter { it.id != id })
    }

    /** この型から作った曲に 👍👎 が付いたとき（👎 は 0 より下へ、-5 まで） */
    @Synchronized
    fun likeRefStyle(id: String, delta: Int = 1) {
        saveRefStyles(refStyles().map { if (it.id == id) it.copy(likes = maxOf(-5, it.likes + delta)) else it })
    }

    /** 内蔵の型を曲作りに使うか */
    var refPresetsOn: Boolean
        get() = p().getBoolean("ref_presets_on", true)
        set(v) = p().edit().putBoolean("ref_presets_on", v).apply()

    /** 内蔵の型の点（型の番号 → 点） */
    @Synchronized
    fun presetLikes(): Map<String, Int> {
        val s = p().getString("ref_preset_likes", null) ?: return emptyMap()
        val out = HashMap<String, Int>()
        try {
            val o = JSONObject(s)
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = o.optInt(k, 0)
            }
        } catch (e: Exception) {
            // 読めなければ空
        }
        return out
    }

    /** 型の点を足す（覚えた型でも内蔵の型でも。-5 より下げない） */
    @Synchronized
    fun likeRef(id: String, delta: Int) {
        if (refStyles().any { it.id == id }) {
            likeRefStyle(id, delta)
            return
        }
        if (!id.startsWith("p")) return
        val o = JSONObject()
        for ((k, v) in presetLikes()) o.put(k, v)
        o.put(id, maxOf(-5, o.optInt(id, 0) + delta))
        p().edit().putString("ref_preset_likes", o.toString()).apply()
    }

    // ---- お気に入り ----
    fun favorites(): List<Fav> {
        val s = p().getString("favs", null) ?: return emptyList()
        val out = ArrayList<Fav>()
        try {
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    Fav(
                        o.getLong("seed"), o.optString("title"), o.optString("genre"), o.optString("date"), o.optInt("ver", 1),
                        o.optInt("seg", 0), o.optLong("mask", -1L), o.optString("log", ""), o.optString("nm", "")
                    )
                )
            }
        } catch (e: Exception) {
            // 読めなければ空として扱う
        }
        return out
    }

    private fun saveFavs(list: List<Fav>) {
        val arr = JSONArray()
        for (f in list) {
            val o = JSONObject()
            o.put("seed", f.seed)
            o.put("title", f.title)
            o.put("genre", f.genre)
            o.put("date", f.date)
            o.put("ver", f.ver)
            o.put("seg", f.seg)
            o.put("mask", f.mask)
            if (f.log.isNotEmpty()) o.put("log", f.log)
            if (f.name.isNotEmpty()) o.put("nm", f.name)
            arr.put(o)
        }
        p().edit().putString("favs", arr.toString()).apply()
    }

    /** v10 のお気に入りの、指示のログ（なければ空） */
    fun favLog(seed: Long, ver: Int, seg: Int): String =
        favorites().firstOrNull { it.seed == seed && it.ver == ver && it.seg == seg }?.log ?: ""

    /** お気に入りの名前を付け直す（AI が付けたとき）。なければ何もしない */
    fun setFavName(seed: Long, ver: Int, seg: Int, name: String) {
        val list = favorites()
        var hit = false
        val out = ArrayList<Fav>()
        for (f in list) {
            if (f.seed == seed && f.ver == ver && f.seg == seg) {
                hit = true
                out.add(f.copy(name = name))
            } else out.add(f)
        }
        if (hit) saveFavs(out)
    }

    fun isFavorite(seed: Long, ver: Int, seg: Int = 0): Boolean =
        favorites().any { it.seed == seed && it.ver == ver && it.seg == seg }

    fun addFavorite(seed: Long, ver: Int, title: String, genre: String, seg: Int = 0, mask: Long = -1L, log: String = "", name: String = "") {
        val list = favorites().toMutableList()
        if (list.any { it.seed == seed && it.ver == ver && it.seg == seg }) return
        val date = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).format(Date())
        list.add(0, Fav(seed, title, genre, date, ver, seg, mask, log, name))
        saveFavs(list)
    }

    fun removeFavorite(seed: Long, ver: Int, seg: Int = 0) {
        saveFavs(favorites().filter { !(it.seed == seed && it.ver == ver && it.seg == seg) })
    }

    /** 元に戻す用：位置を指定して入れ直す */
    fun insertFavorite(index: Int, fav: Fav) {
        val list = favorites().toMutableList()
        if (list.any { it.seed == fav.seed && it.ver == fav.ver && it.seg == fav.seg }) return
        list.add(if (index in 0..list.size) index else list.size, fav)
        saveFavs(list)
    }

    // ---- 設定 ----
    fun enabledGenres(): Set<String> {
        val s = p().getStringSet("genres", null)
        if (s == null) {
            val all = HashSet(Styles.all.map { it.id })
            for (g in Genres6.all) all.add(g.id)
            p().edit().putBoolean("genres_v2_added", true).putBoolean("genres_v6_added", true).apply()
            return all
        }
        val cur = HashSet(s)
        // v6 で増えたジャンルは、以前に設定を保存していても最初はオンにする（一度だけ）
        if (!p().getBoolean("genres_v6_added", false)) {
            for (g in Genres6.all) cur.add(g.id)
            p().edit().putStringSet("genres", cur).putBoolean("genres_v6_added", true).apply()
        }
        // v2 で増えたジャンルは、以前に設定を保存していても最初はオンにする（一度だけ）
        if (!p().getBoolean("genres_v2_added", false)) {
            for (i in Styles.V1_COUNT until Styles.all.size) cur.add(Styles.all[i].id)
            p().edit().putStringSet("genres", cur).putBoolean("genres_v2_added", true).apply()
        }
        return cur
    }

    fun setGenreEnabled(id: String, on: Boolean) {
        val cur = HashSet(enabledGenres())
        if (on) cur.add(id) else cur.remove(id)
        p().edit().putStringSet("genres", cur).apply()
    }

    /** 使うジャンルの番号（空なら全部） */
    fun enabledGenreIdx(): List<Int> {
        val en = enabledGenres()
        val out = ArrayList<Int>()
        for (i in Styles.all.indices) if (en.contains(Styles.all[i].id)) out.add(i)
        if (out.isEmpty()) for (i in Styles.all.indices) out.add(i)
        return out
    }

    /** v7 のジャンル（設定でオンのもの）。保存がなければ全部オン */
    fun enabledGenres7(): Set<String> {
        val s = p().getStringSet("genres7", null)
        if (s == null) return HashSet(Genres7.all.map { it.id })
        return HashSet(s)
    }

    fun setGenre7Enabled(id: String, on: Boolean) {
        val cur = HashSet(enabledGenres7())
        if (on) cur.add(id) else cur.remove(id)
        p().edit().putStringSet("genres7", cur).apply()
    }

    /** 新しい流れ（v7）が使うジャンルの bit 集合（Genres7 の並び順の番号。設定でオンのもの） */
    fun streamMask(): Long = Fl9.maskOf(enabledFlavours8())

    /** v8 のミニマルの味（設定でオンのもの）。保存がなければ全部オン */
    fun enabledFlavours8(): Set<String> {
        val s = p().getStringSet("flavours8", null)
        if (s == null) return HashSet(Fl9.ids.toList())
        val cur = HashSet(s)
        if (!p().getBoolean("flavours9_added", false)) {
            // v9 で足した味は、一度だけオンにする
            cur.add("rolling")
            cur.add("percussive")
            cur.add("acid")
            p().edit().putStringSet("flavours8", cur).putBoolean("flavours9_added", true).apply()
        }
        return cur
    }

    fun setFlavour8Enabled(id: String, on: Boolean) {
        val cur = HashSet(enabledFlavours8())
        if (on) cur.add(id) else cur.remove(id)
        p().edit().putStringSet("flavours8", cur).apply()
    }

    /** v11：DJ へのリクエスト 0=おまかせ 1=集中 2=ノリ 3=チル 4=ディープ 5=おやすみ */
    var request: Int
        get() = p().getInt("request", 0).coerceIn(0, 5)
        set(v) = p().edit().putInt("request", v.coerceIn(0, 5)).apply()

    /** 曲の長さ 0=短め 1=ふつう 2=長め */
    var songLength: Int
        get() = p().getInt("length", 1)
        set(v) = p().edit().putInt("length", v).apply()

    /** v15：主旋律（メロディの層）を入れるか。次の場面から効く */
    var melodyOn: Boolean
        get() = p().getBoolean("melodyOn", true)
        set(v) = p().edit().putBoolean("melodyOn", v).apply()

    /** v15：場面の長さ 0=短め（約 45〜90 秒）1=ふつう（約 1.5〜2.5 分）2=長め（約 3〜4 分） */
    var sceneLen: Int
        get() = p().getInt("sceneLen", 1).coerceIn(0, 2)
        set(v) = p().edit().putInt("sceneLen", v.coerceIn(0, 2)).apply()

    /** v15：使うレシピ（12 ビット。すべて入りが初期値） */
    var recipeMask: Int
        get() = p().getInt("recipeMask", 0xFFF) and 0xFFF
        set(v) = p().edit().putInt("recipeMask", v and 0xFFF).apply()

    /** v16：使うレシピ（22 ビット。0〜9=テクノのレシピ・10〜21=インタールード。テクノだけオンが初期値） */
    var recipeMask16: Int
        get() = p().getInt("recipeMask16", 0x3FF) and 0x3FFFFF
        set(v) = p().edit().putInt("recipeMask16", v and 0x3FFFFF).apply()

    /** v18：使うフックの種類（ビット 0=DUB STAB 1=HYPNOTIC SEQ 2=METAL PING 3=DARK ARP。初期は全部オン） */
    var hookMask18: Int
        get() = p().getInt("hookMask18", 0xF) and 0xF
        set(v) = p().edit().putInt("hookMask18", if ((v and 0xF) == 0) 0xF else (v and 0xF)).apply()

    /** v17：使うレシピ（26 ビット。0〜9=テクノ・10〜21=インタールード・22〜25=暗い新しいレシピ）。初めて開くときは v16 の選びを引き継ぎ、新しい 4 つはオン */
    var recipeMask17: Int
        get() = if (p().contains("recipeMask17")) p().getInt("recipeMask17", 0x3C003FF) and 0x3FFFFFF else (recipeMask16 or 0x3C00000)
        set(v) = p().edit().putInt("recipeMask17", v and 0x3FFFFFF).apply()

    var sleepMinutes: Int
        get() = p().getInt("sleep", 0)
        set(v) = p().edit().putInt("sleep", v).apply()

    var volume: Float
        get() = p().getFloat("volume", 0.8f)
        set(v) = p().edit().putFloat("volume", v).apply()

    /** 低音の強さ 0=控えめ … 4=強め（LowMaster）。そのとき聞こえ方がすぐ変わるだけで、曲の再現には関わらない */
    var bassLevel: Int
        get() = p().getInt("bassLevel", LowMaster.DEFAULT)
        set(v) = p().edit().putInt("bassLevel", v.coerceIn(0, 4)).apply()

    var crossfade: Boolean
        get() = p().getBoolean("crossfade", true)
        set(v) = p().edit().putBoolean("crossfade", v).apply()

    /** 通知の許可をたずねたか */
    var askedNotif: Boolean
        get() = p().getBoolean("askedNotif", false)
        set(v) = p().edit().putBoolean("askedNotif", v).apply()
}
