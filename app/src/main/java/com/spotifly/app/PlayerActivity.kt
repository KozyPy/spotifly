package com.spotifly.app

import android.content.ComponentName
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bumptech.glide.Glide
import com.google.common.util.concurrent.ListenableFuture
import com.spotifly.app.data.FavoritesStore
import com.spotifly.app.model.Song
import com.spotifly.app.player.toSong
import com.spotifly.app.util.formatMs

class PlayerActivity : AppCompatActivity() {

    private lateinit var favorites: FavoritesStore

    private lateinit var btnClose: ImageButton
    private lateinit var playerArt: ImageView
    private lateinit var playerLoading: ProgressBar
    private lateinit var playerTitle: TextView
    private lateinit var playerArtist: TextView
    private lateinit var btnFavorite: ImageButton
    private lateinit var seekBar: SeekBar
    private lateinit var currentTime: TextView
    private lateinit var totalTime: TextView
    private lateinit var btnShuffle: ImageButton
    private lateinit var btnPrev: ImageButton
    private lateinit var btnPlay: ImageButton
    private lateinit var btnNext: ImageButton
    private lateinit var btnRepeat: ImageButton
    private lateinit var playerSource: TextView

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var currentSong: Song? = null
    private var isSeeking = false

    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, if (controller?.isPlaying == true) 500L else 1000L)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        favorites = FavoritesStore(this)

        btnClose = findViewById(R.id.btnClose)
        playerArt = findViewById(R.id.playerArtLarge)
        playerLoading = findViewById(R.id.playerLoading)
        playerTitle = findViewById(R.id.playerTitle)
        playerArtist = findViewById(R.id.playerArtist)
        btnFavorite = findViewById(R.id.btnFavorite)
        seekBar = findViewById(R.id.seekBar)
        currentTime = findViewById(R.id.currentTime)
        totalTime = findViewById(R.id.totalTime)
        btnShuffle = findViewById(R.id.btnShuffle)
        btnPrev = findViewById(R.id.btnPrev)
        btnPlay = findViewById(R.id.btnPlay)
        btnNext = findViewById(R.id.btnNext)
        btnRepeat = findViewById(R.id.btnRepeat)
        playerSource = findViewById(R.id.playerSource)

        btnClose.setOnClickListener { finish() }

        btnPlay.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            when {
                player.isPlaying -> player.pause()
                player.playbackState == Player.STATE_ENDED -> {
                    player.seekTo(0L)
                    player.play()
                }
                player.mediaItemCount > 0 -> player.play()
            }
        }

        btnPrev.setOnClickListener { controller?.seekToPrevious() }
        btnNext.setOnClickListener { controller?.seekToNext() }

        btnShuffle.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            player.shuffleModeEnabled = !player.shuffleModeEnabled
        }

        btnRepeat.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            val nextMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            player.repeatMode = nextMode
            val message = when (nextMode) {
                Player.REPEAT_MODE_ALL -> R.string.repeat_all
                Player.REPEAT_MODE_ONE -> R.string.repeat_one
                else -> R.string.repeat_off
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

        btnFavorite.setOnClickListener {
            val song = currentSong ?: return@setOnClickListener
            val added = favorites.toggle(song)
            updateFavoriteIcon()
            Toast.makeText(
                this,
                if (added) R.string.added_to_liked else R.string.removed_from_liked,
                Toast.LENGTH_SHORT
            ).show()
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(sb: SeekBar?) {
                isSeeking = true
            }

            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || sb == null) return
                val duration = currentDuration()
                currentTime.text = formatMs((duration * progress) / 1000L)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                val player = controller
                if (player != null && sb != null) {
                    val duration = currentDuration()
                    if (duration > 0) player.seekTo((duration * sb.progress) / 1000L)
                }
                isSeeking = false
            }
        })
    }

    private fun currentDuration(): Long {
        val player = controller
        if (player != null && player.duration > 0) return player.duration
        return currentSong?.durationMs ?: 0L
    }

    private fun connectController() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerFuture !== future) return@addListener
            try {
                val player = future.get()
                controller = player
                player.addListener(playerListener)
                updateUi()
            } catch (_: Exception) {
                controller = null
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun updateUi() {
        val player = controller ?: return
        val song = player.currentMediaItem?.toSong()
        if (song != null && song.title.isNotBlank()) {
            val changed = currentSong?.key != song.key || playerTitle.text.toString() != song.title
            currentSong = song
            if (changed) {
                playerTitle.text = song.title
                playerArtist.text = song.artist
                playerSource.text = listOf(song.source, song.quality)
                    .filter { it.isNotBlank() }
                    .joinToString("  •  ")
                if (song.artwork.isNotBlank()) {
                    Glide.with(this)
                        .load(song.artwork)
                        .placeholder(R.drawable.ic_music)
                        .error(R.drawable.ic_music)
                        .centerCrop()
                        .into(playerArt)
                } else {
                    Glide.with(this).clear(playerArt)
                    playerArt.setImageResource(R.drawable.ic_music)
                }
            }
            btnPlay.setImageResource(
                if (player.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )
            playerLoading.visibility =
                if (player.playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
            tintIcon(btnShuffle, if (player.shuffleModeEnabled) R.color.green else R.color.muted)
            tintIcon(btnRepeat, if (player.repeatMode != Player.REPEAT_MODE_OFF) R.color.green else R.color.muted)
            updateFavoriteIcon()
            updateProgress()
        } else {
            currentSong = null
            playerTitle.text = getString(R.string.not_playing)
            playerArtist.text = getString(R.string.select_song)
            playerSource.text = ""
            playerLoading.visibility = View.GONE
            btnPlay.setImageResource(R.drawable.ic_play)
            updateFavoriteIcon()
        }
    }

    private fun tintIcon(view: ImageButton, colorRes: Int) {
        view.setColorFilter(ContextCompat.getColor(this, colorRes))
    }

    private fun updateFavoriteIcon() {
        val song = currentSong
        val liked = song != null && favorites.isFavorite(song)
        btnFavorite.setImageResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
        tintIcon(btnFavorite, if (liked) R.color.green else R.color.white)
    }

    private fun updateProgress() {
        val player = controller ?: return
        val duration = currentDuration()
        val position = player.currentPosition.coerceAtLeast(0L)
        if (!isSeeking && duration > 0) {
            seekBar.max = 1000
            seekBar.progress =
                ((position.coerceAtMost(duration) * 1000L) / duration).toInt().coerceIn(0, 1000)
        }
        currentTime.text = if (isSeeking) {
            formatMs((duration * seekBar.progress) / 1000L)
        } else {
            formatMs(position)
        }
        totalTime.text = formatMs(duration)
    }

    override fun onStart() {
        super.onStart()
        connectController()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { future ->
            controllerFuture = null
            MediaController.releaseFuture(future)
        }
        super.onStop()
    }
}
