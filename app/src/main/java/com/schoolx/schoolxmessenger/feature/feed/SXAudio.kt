package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-29] One voice at a time in the whole app.
// Every player (the voice cards in Today / Inbox / Sent / compose, the parent Voice Messages list, the voice
// broadcast history and recording previews) calls SXAudio.willPlay(owner) { pause me } right before it
// starts. The player that was playing before is paused (its place is kept, so it continues from there).
// Main thread only (all players call it from click / prepared listeners).
object SXAudio {
    private var owner: Any? = null
    private var pauseOwner: (() -> Unit)? = null

    fun willPlay(newOwner: Any, pause: () -> Unit) {
        val old = pauseOwner
        if (owner !== newOwner) old?.invoke()
        owner = newOwner; pauseOwner = pause
    }

    /** the player is gone (screen closed): forget it */
    fun released(gone: Any) {
        if (owner === gone) { owner = null; pauseOwner = null }
    }
}
