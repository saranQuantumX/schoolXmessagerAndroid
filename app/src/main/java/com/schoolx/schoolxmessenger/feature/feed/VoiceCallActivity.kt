package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-16] The call screen of a voice message (Android side of the iPhone's SXCallScreen):
//  - opened full screen by the ringing call (lock screen) -> Answer / Decline
//  - opened by Answer on the call notification -> starts playing at once
// Playing: the recording on the loudspeaker (the microphone is never used), time heard / length, End.
// It hangs up by itself 1 s after the recording ends. Reports go through SXVoiceCalls (answered / ended + seconds heard).

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schoolx.schoolxmessenger.core.service.SXRing
import com.schoolx.schoolxmessenger.core.service.SXVoiceCalls

class VoiceCallActivity : ComponentActivity() {

    private var ring: SXRing? = null
    private var stage by mutableStateOf("incoming")   // incoming | connecting | playing | ended
    private var heard by mutableIntStateOf(0)
    private var length by mutableIntStateOf(0)
    private var note by mutableStateOf<String?>(null)
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var reported = false
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            player?.let { p -> runCatching { heard = maxOf(heard, p.currentPosition / 1000) } }
            ticker.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        ring = SXRing.fromJson(intent.getStringExtra(SXVoiceCalls.EXTRA_RING))
        val r = ring ?: return finish()
        length = r.voiceSec
        volumeControlStream = AudioManager.STREAM_MUSIC
        // the ring is already over (declined / missed / answered on another screen): nothing to do
        if (savedInstanceState == null) {
            if (SXVoiceCalls.current(this)?.callId != r.callId) { stage = "ended"; note = "This call has ended."; ticker.postDelayed({ finish() }, 1500) }
            else if (intent.action == SXVoiceCalls.ACTION_ANSWER) answer()
        }
        setContent { CallScreen(r) }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun answer() {
        val r = ring ?: return
        if (stage != "incoming") return
        if (!SXVoiceCalls.answered(this, r.callId)) { stage = "ended"; note = "This call has ended."; ticker.postDelayed({ finish() }, 1500); return }
        stage = "connecting"
        play(r)
    }

    private fun play(r: SXRing) {
        if (r.voiceUrl.isEmpty()) { hangUp("no_audio"); return }
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val am = getSystemService(AudioManager::class.java)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build().also { am?.requestAudioFocus(it) }
        player = MediaPlayer().apply {
            setAudioAttributes(attrs)
            setOnPreparedListener { mp ->
                if (isFinishing) return@setOnPreparedListener
                if (mp.duration > 0) length = mp.duration / 1000
                stage = "playing"; mp.start(); ticker.post(tick)
            }
            setOnCompletionListener { heard = maxOf(heard, length); ticker.postDelayed({ hangUp(null) }, 1000) }
            setOnErrorListener { _, _, _ -> note = "The recording could not be played. Open the message in the app."; ticker.postDelayed({ hangUp("no_audio") }, 2500); true }
            runCatching { setDataSource(r.voiceUrl); prepareAsync() }.onFailure { hangUp("no_audio") }
        }
    }

    private fun decline() {
        val r = ring ?: return finish()
        SXVoiceCalls.declined(this, r.callId)
        reported = true
        finish()
    }

    private fun hangUp(reason: String?) {
        val r = ring ?: return finish()
        if (!reported && stage != "incoming" && stage != "ended") {
            reported = true
            player?.let { p -> runCatching { heard = maxOf(heard, p.currentPosition / 1000) } }
            SXVoiceCalls.ended(this, r.callId, minOf(heard, if (length > 0) length else heard), reason)
        }
        stopAudio()
        stage = "ended"
        finish()
    }

    private fun stopAudio() {
        ticker.removeCallbacks(tick)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        focus?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        // the screen closed while playing (swiped away, another app took over): the call ends with what was heard
        if (!reported && (stage == "connecting" || stage == "playing")) {
            ring?.let { r ->
                player?.let { p -> runCatching { heard = maxOf(heard, p.currentPosition / 1000) } }
                SXVoiceCalls.ended(this, r.callId, heard, "closed")
            }
            reported = true
        }
        stopAudio()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- screen

    @Composable
    private fun CallScreen(r: SXRing) {
        BackHandler { if (stage == "incoming") moveTaskToBack(true) else hangUp(null) }
        val bg = if (r.emergency) listOf(Color(0xFF7F1D1D), Color(0xFF1F0A0A)) else listOf(Color(0xFF312E81), Color(0xFF0F0D24))
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(bg)).statusBarsPadding().navigationBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Box(Modifier.size(96.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(if (r.emergency) "Emergency voice message" else "Voice message", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            Text(r.school, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(r.title, color = Color.White.copy(alpha = 0.9f), fontSize = 17.sp, textAlign = TextAlign.Center, maxLines = 3)
            if (r.sender.isNotEmpty()) Text("from ${r.sender}", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.weight(1f))
            when (stage) {
                "incoming" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton(Icons.Filled.CallEnd, "Decline", Color(0xFFDC2626)) { decline() }
                    RoundButton(Icons.Filled.Call, "Answer", Color(0xFF16A34A)) { answer() }
                }
                "connecting", "playing" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (stage == "connecting") Text("Connecting…", color = Color.White, fontSize = 15.sp)
                    else {
                        LinearProgressIndicator(progress = { if (length > 0) (heard.toFloat() / length).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
                        Spacer(Modifier.height(8.dp))
                        Text("${mmss(heard)} / ${mmss(length)}", color = Color.White, fontSize = 15.sp)
                    }
                    note?.let { Text(it, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)) }
                    Spacer(Modifier.height(36.dp))
                    RoundButton(Icons.Filled.CallEnd, "End", Color(0xFFDC2626)) { hangUp(null) }
                }
                else -> Text(note ?: "Call ended", color = Color.White, fontSize = 15.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    @Composable
    private fun RoundButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(color).clickable(onClick = onClick).semantics { contentDescription = label },
                contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
            Spacer(Modifier.height(8.dp))
            Text(label, color = Color.White, fontSize = 14.sp)
        }
    }

    private fun mmss(s: Int) = "%d:%02d".format(s / 60, s % 60)
}
