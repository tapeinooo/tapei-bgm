package android.content

/** headless 用の最小スタブ。SharedPreferences はメモリ内だけ（＝アプリの初期値がそのまま使われる） */
open class Context {
    open val applicationContext: Context get() = this
    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences = MemPrefs
    companion object { const val MODE_PRIVATE = 0 }
}

interface SharedPreferences {
    fun contains(k: String): Boolean
    fun getString(k: String, d: String?): String?
    fun getBoolean(k: String, d: Boolean): Boolean
    fun getInt(k: String, d: Int): Int
    fun getFloat(k: String, d: Float): Float
    fun getStringSet(k: String, d: Set<String>?): Set<String>?
    fun edit(): Editor
    interface Editor {
        fun putString(k: String, v: String?): Editor
        fun putBoolean(k: String, v: Boolean): Editor
        fun putInt(k: String, v: Int): Editor
        fun putFloat(k: String, v: Float): Editor
        fun putStringSet(k: String, v: Set<String>?): Editor
        fun apply()
    }
}

object MemPrefs : SharedPreferences, SharedPreferences.Editor {
    private val m = HashMap<String, Any?>()
    override fun contains(k: String) = m.containsKey(k)
    override fun getString(k: String, d: String?) = m[k] as String? ?: d
    override fun getBoolean(k: String, d: Boolean) = m[k] as Boolean? ?: d
    override fun getInt(k: String, d: Int) = m[k] as Int? ?: d
    override fun getFloat(k: String, d: Float) = m[k] as Float? ?: d
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(k: String, d: Set<String>?) = m[k] as Set<String>? ?: d
    override fun edit(): SharedPreferences.Editor = this
    override fun putString(k: String, v: String?) = apply { m[k] = v }
    override fun putBoolean(k: String, v: Boolean) = apply { m[k] = v }
    override fun putInt(k: String, v: Int) = apply { m[k] = v }
    override fun putFloat(k: String, v: Float) = apply { m[k] = v }
    override fun putStringSet(k: String, v: Set<String>?) = apply { m[k] = v }
    override fun apply() {}
}
