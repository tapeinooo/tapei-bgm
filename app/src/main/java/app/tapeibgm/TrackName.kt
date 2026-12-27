package app.tapeibgm

/**
 * ロック画面・通知に出す、曲ごとの架空の曲名（例 "Cold Signal"）。
 * 曲の種と曲の番号だけから決めるので、★で同じ曲を流すと同じ名前になる。表示だけで、音には関係しない。
 * 参考にしたチャンネルの名前に使われている言葉（void / noir / vanta / pulse）は入れない。
 */
object TrackName {
    private val ADJ = arrayOf(
        "Cold", "Hollow", "Silent", "Distant", "Low", "Deep", "Dim", "Grey",
        "Iron", "Static", "Slow", "Late", "Faint", "Narrow", "Steady", "Quiet",
        "Hidden", "Black", "Blue", "Pale", "Lunar", "Inner", "Outer", "Concrete",
        "Electric", "Magnetic", "Mono", "Parallel", "Endless", "Frozen", "Liquid", "Velvet",
        "Midnight", "Analog", "Shadow", "Wired", "Phantom", "Empty", "Soft", "Heavy",
        "Dark", "Night", "Mirror", "Rotating", "Sunken", "Remote", "Neon", "Lost"
    )
    private val NOUN = arrayOf(
        "Signal", "Circuit", "Motion", "Current", "Orbit", "Tunnel", "Engine", "Line",
        "Frequency", "Room", "Machine", "Corridor", "Station", "Drift", "Echo", "Grid",
        "Shift", "Loop", "Field", "Phase", "System", "Transit", "Ritual", "Code",
        "Sector", "Horizon", "Pattern", "Theory", "District", "Hours", "Light", "Rain",
        "City", "Factory", "Garden", "Matter", "Pressure", "Structure", "Tide", "Vector",
        "Voltage", "Dial", "Monolith", "Element", "Frame", "Habit", "Season", "Weather"
    )

    private fun mix(x: Long): Long {
        var z = x + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** seed：流れの種。track：その流れの中で曲を見分ける番号（曲の始まりの小節など） */
    fun of(seed: Long, track: Long): String {
        val h = mix(mix(seed) + track)
        val a = ADJ[((h ushr 1) % ADJ.size).toInt()]
        val n = NOUN[((h ushr 33) % NOUN.size).toInt()]
        return "$a $n"
    }
}
