package io.github.twinportgames.zeroranger

/**
 * The current track's title, kept on the companion for as long as the track plays (ADR 0012: the user's approved lasting copy of text the game shows briefly).
 * The game names its tracks itself: music_show opens a strip at the foot of the screen and the_controller types ": " plus music_get_name's answer
 * ("????" for a track it still hides) into global.bgms_show, one letter a step, while global.bgms_phase runs 1 (opening), 2 and 3 (typing), 4 to 99
 * (typed out, held), then back to 0 with the text cleared. Nothing but that text is read, so the companion never names a track the game has not named.
 * music_show leaves at once while global.bgmshow (the game's BGM DISPLAY option) is 0 or global.music_volume is 0; then the companion shows nothing either.
 */
class ZrSong {
    var title: String? = null
        private set

    /** Feed every snapshot; returns the title to show, or null for none. Unreadable values (NaN, null) change nothing. */
    fun update(bgmShow: Double, musicVolume: Double, musicPlaying: Double, phase: Double, show: String?): String? {
        if (bgmShow == 0.0 || musicVolume <= 0.0 || musicPlaying < 0.0) { title = null; return null }
        if (phase >= TYPED_OUT && phase <= HELD_UNTIL && show != null) fromPopup(show)?.let { title = it }
        return title
    }

    companion object {
        /** global.bgms_phase once the whole title is typed, and the last value before the strip closes. */
        const val TYPED_OUT = 4.0; const val HELD_UNTIL = 99.0

        /** The popup's text without the ": " the game puts in front; null when nothing is left. */
        fun fromPopup(show: String): String? = show.removePrefix(":").trim().takeIf { it.isNotEmpty() }

        /** The two parts the game's popup draws in two colours: up to and including the first " -" (global.fb_fire), and what follows it (global.fb_lightfire). */
        fun parts(title: String): Pair<String, String?> {
            val i = title.indexOf(" - ")
            return if (i < 0) title to null else title.substring(0, i + 2) to title.substring(i + 3)
        }
    }
}
