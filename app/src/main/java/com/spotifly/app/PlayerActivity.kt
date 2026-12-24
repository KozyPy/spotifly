package com.spotifly.app

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.common.util.concurrent.ListenableFuture
import com.spotifly.app.data.FavoritesStore
import com.spotifly.app.data.LyricsRepository
import com.spotifly.app.data.MusicRepository
import com.spotifly.app.model.Song
import com.spotifly.app.player.toMediaItem
import com.spotifly.app.player.toSong
import com.spotifly.app.util.formatMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerActivity : AppCompatActivity() {

    private lateinit var favorites: FavoritesStore
    private lateinit var repository: MusicRepository
    private val lyricsRepository by lazy { LyricsRepository() }

    private lateinit var playerRoot: View
    private lateinit var topBar: View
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
    private lateinit var btnLyrics: ImageButton
    private lateinit var btnQueue: ImageButton
    private lateinit var btnSpeed: ImageButton
    private lateinit var btnTimer: ImageButton
    private lateinit var btnMore: ImageButton
    private lateinit var playerSource: TextView

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var currentSong: Song? = null
    private var isSeeking = false
    private var lastPlaying: Boolean? = null
    private var playbackSpeed = 1.0f
    private var sleepRunnable: Runnable? = null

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
        repository = MusicRepository.createDefault()

        playerRoot = findViewById(R.id.playerRoot)
        topBar = findViewById(R.id.topBar)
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
        btnLyrics = findViewById(R.id.btnLyrics)
        btnQueue = findViewById(R.id.btnQueue)
        btnSpeed = findViewById(R.id.btnSpeed)
        btnTimer = findViewById(R.id.btnTimer)
        btnMore = findViewById(R.id.btnMore)
        playerSource = findViewById(R.id.playerSource)

        setupSwipeToDismiss()
        animateEntrance()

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

        btnPrev.setOnClickListener {
            controller?.seekToPrevious()
            pulse(btnPrev)
        }
        btnNext.setOnClickListener {
            controller?.seekToNext()
            pulse(btnNext)
        }

        btnShuffle.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            player.shuffleModeEnabled = !player.shuffleModeEnabled
            pulse(btnShuffle)
        }

        btnRepeat.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            val nextMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            player.repeatMode = nextMode
            pulse(btnRepeat)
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
            pulse(btnFavorite)
            updateFavoriteIcon()
            Toast.makeText(
                this,
                if (added) R.string.added_to_liked else R.string.removed_from_liked,
                Toast.LENGTH_SHORT
            ).show()
        }

        btnLyrics.setOnClickListener {
            pulse(btnLyrics)
            showLyrics()
        }
        btnQueue.setOnClickListener {
            pulse(btnQueue)
            showQueue()
        }
        btnSpeed.setOnClickListener {
            pulse(btnSpeed)
            showSpeedDialog()
        }
        btnTimer.setOnClickListener {
            pulse(btnTimer)
            showSleepTimerDialog()
        }
        btnMore.setOnClickListener {
            pulse(btnMore)
            showMoreDialog()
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

    private fun setupSwipeToDismiss() {
        val listener = object : View.OnTouchListener {
            private var startY = 0f
            private var dragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = event.rawY
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = event.rawY - startY
                        if (dy > dp(8) && (playerRoot.height == 0 || dy < playerRoot.height * 0.85f)) {
                            dragging = true
                            playerRoot.translationY = dy
                            val alpha = 1f - dy / (playerRoot.height.coerceAtLeast(1) * 1.5f)
                            playerRoot.alpha = alpha.coerceIn(0.35f, 1f)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (dragging && playerRoot.translationY > dp(120)) {
                            dismissWithSlide()
                        } else {
                            playerRoot.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .setDuration(220L)
                                .start()
                        }
                        dragging = false
                    }
                    else -> return false
                }
                return true
            }
        }
        playerArt.setOnTouchListener(listener)
        topBar.setOnTouchListener(listener)
    }

    private fun animateEntrance() {
        playerRoot.alpha = 0f
        playerRoot.translationY = dp(24).toFloat()
        playerRoot.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(320L)
            .start()
    }

    private fun dismissWithSlide() {
        playerRoot.animate()
            .translationY(playerRoot.height.toFloat())
            .alpha(0.2f)
            .setDuration(240L)
            .withEndAction { finish() }
            .start()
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
                animateSongChange(song)
            }

            val playing = player.isPlaying
            if (lastPlaying != playing) {
                lastPlaying = playing
                animatePlayPause(playing)
                playerArt.animate()
                    .scaleX(if (playing) 1.025f else 1f)
                    .scaleY(if (playing) 1.025f else 1f)
                    .setDuration(650L)
                    .start()
            }

            playerLoading.visibility =
                if (player.playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
            tintIcon(btnShuffle, if (player.shuffleModeEnabled) R.color.green else R.color.muted)
            tintIcon(btnRepeat, if (player.repeatMode != Player.REPEAT_MODE_OFF) R.color.green else R.color.muted)
            tintIcon(btnSpeed, if (playbackSpeed != 1.0f) R.color.green else R.color.muted)
            tintIcon(btnTimer, if (sleepRunnable != null) R.color.green else R.color.muted)
            updateFavoriteIcon()
            updateProgress()
        } else {
            currentSong = null
            lastPlaying = null
            playerTitle.text = getString(R.string.not_playing)
            playerArtist.text = getString(R.string.select_song)
            playerSource.text = ""
            playerLoading.visibility = View.GONE
            btnPlay.setImageResource(R.drawable.ic_play)
            updateFavoriteIcon()
        }
    }

    private fun animateSongChange(song: Song) {
        if (song.artwork.isNotBlank()) {
            Glide.with(this)
                .load(song.artwork)
                .placeholder(R.drawable.ic_music)
                .error(R.drawable.ic_music)
                .centerCrop()
                .transition(DrawableTransitionOptions.withCrossFade(350))
                .into(playerArt)
        } else {
            Glide.with(this).clear(playerArt)
            playerArt.setImageResource(R.drawable.ic_music)
        }
        playerTitle.animate().cancel()
        playerArtist.animate().cancel()
        playerTitle.alpha = 0f
        playerTitle.translationY = dp(14).toFloat()
        playerTitle.animate().alpha(1f).translationY(0f).setDuration(280L).start()
        playerArtist.alpha = 0f
        playerArtist.translationY = dp(10).toFloat()
        playerArtist.animate().alpha(1f).translationY(0f).setDuration(320L).start()
        if (lastPlaying == true || controller?.isPlaying == true) {
            playerArt.animate().cancel()
            playerArt.scaleX = 0.94f
            playerArt.scaleY = 0.94f
            playerArt.animate().scaleX(1.025f).scaleY(1.025f).setDuration(380L).start()
        }
    }

    private fun animatePlayPause(playing: Boolean) {
        btnPlay.animate().cancel()
        btnPlay.animate()
            .scaleX(0.82f)
            .scaleY(0.82f)
            .setDuration(80L)
            .withEndAction {
                btnPlay.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
                btnPlay.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
            }
            .start()
    }

    private fun pulse(view: View) {
        view.animate().cancel()
        view.animate()
            .scaleX(0.86f)
            .scaleY(0.86f)
            .setDuration(70L)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
            }
            .start()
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

    // ---------------------------------------------------------------- lyrics

    private fun showLyrics() {
        val song = currentSong ?: return
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        val title = TextView(this).apply {
            text = getString(R.string.lyrics_title) + " · " + song.title
            setTextColor(ContextCompat.getColor(context, R.color.white))
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val progress = ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.green)
            )
            setPadding(0, dp(18), 0, dp(18))
        }
        val body = TextView(this).apply {
            text = getString(R.string.lyrics_loading)
            setTextColor(ContextCompat.getColor(context, R.color.white))
            textSize = 15f
            setLineSpacing(dp(5).toFloat(), 1f)
            setTextIsSelectable(true)
            alpha = 0.85f
        }
        container.addView(title)
        container.addView(progress)
        container.addView(body)
        val scroll = ScrollView(this).apply { addView(container) }
        dialog.setContentView(scroll)
        dialog.behavior.peekHeight = dp(460)
        dialog.show()

        lifecycleScope.launch {
            val lyrics = withContext(Dispatchers.IO) {
                lyricsRepository.fetch(song.title, song.artist, song.durationMs)
            }
            progress.visibility = View.GONE
            val text = lyrics?.displayText()
            body.text = text ?: getString(R.string.lyrics_unavailable)
            body.alpha = 0f
            body.animate().alpha(1f).setDuration(300L).start()
        }
    }

    // ---------------------------------------------------------------- queue

    private fun showQueue() {
        val player = controller ?: return
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(26))
        }
        val header = TextView(this).apply {
            text = getString(R.string.queue_title) + "  •  " + player.mediaItemCount
            setTextColor(ContextCompat.getColor(context, R.color.white))
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(6), 0, dp(6), dp(14))
        }
        container.addView(header)

        if (player.mediaItemCount == 0) {
            val empty = TextView(this).apply {
                text = getString(R.string.queue_empty)
                setTextColor(ContextCompat.getColor(context, R.color.muted))
                textSize = 14f
                setPadding(dp(6), dp(8), dp(6), dp(8))
            }
            container.addView(empty)
        } else {
            val currentIndex = player.currentMediaItemIndex
            for (i in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(i)
                val song = item.toSong()
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = ContextCompat.getDrawable(this@PlayerActivity, R.drawable.bg_queue_row)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }
                val isCurrent = i == currentIndex
                val number = TextView(this).apply {
                    text = if (isCurrent) "›" else (i + 1).toString()
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (isCurrent) R.color.green else R.color.muted
                        )
                    )
                    textSize = 15f
                    width = dp(28)
                }
                val column = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val titleView = TextView(this).apply {
                    text = song?.title ?: getString(R.string.empty_default)
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (isCurrent) R.color.green else R.color.white
                        )
                    )
                    textSize = 14f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                val artistView = TextView(this).apply {
                    text = song?.artist ?: ""
                    setTextColor(ContextCompat.getColor(context, R.color.muted))
                    textSize = 12f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                column.addView(titleView)
                column.addView(artistView)
                row.addView(number)
                row.addView(column)
                row.setOnClickListener {
                    player.seekTo(i, 0L)
                    if (!player.isPlaying) player.play()
                    dialog.dismiss()
                }
                container.addView(row)
            }
        }
        val scroll = ScrollView(this).apply { addView(container) }
        dialog.setContentView(scroll)
        dialog.behavior.peekHeight = dp(500)
        dialog.show()
    }

    // ---------------------------------------------------------------- speed / timer / more

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val labels = arrayOf("0.5x", "0.75x", "1x (Normal)", "1.25x", "1.5x", "2x")
        val checked = speeds.indexOfFirst { it == playbackSpeed }.coerceAtLeast(2)
        AlertDialog.Builder(this)
            .setTitle(R.string.playback_speed)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                playbackSpeed = speeds[which]
                controller?.setPlaybackSpeed(speeds[which])
                dialog.dismiss()
                updateUi()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showSleepTimerDialog() {
        val minutes = intArrayOf(5, 15, 30, 60)
        val labels = mutableListOf(
            getString(R.string.minutes_5),
            getString(R.string.minutes_15),
            getString(R.string.minutes_30),
            getString(R.string.minutes_60)
        )
        if (sleepRunnable != null) labels.add(getString(R.string.sleep_timer_off))
        AlertDialog.Builder(this)
            .setTitle(R.string.sleep_timer_title)
            .setItems(labels.toTypedArray()) { dialog, which ->
                sleepRunnable?.let { handler.removeCallbacks(it) }
                sleepRunnable = null
                if (which < minutes.size) {
                    val mins = minutes[which]
                    val runnable = Runnable {
                        if (!isFinishing) {
                            controller?.pause()
                            sleepRunnable = null
                            updateUi()
                        }
                    }
                    sleepRunnable = runnable
                    handler.postDelayed(runnable, mins * 60_000L)
                    Toast.makeText(this, getString(R.string.sleep_timer_set, mins), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.sleep_timer_cancelled, Toast.LENGTH_SHORT).show()
                }
                updateUi()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showMoreDialog() {
        val options = arrayOf(
            getString(R.string.add_to_playlist),
            getString(R.string.share_song),
            getString(R.string.related_songs)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.more)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> currentSong?.let { PlaylistDialogs.showAddToPlaylist(this, it) }
                    1 -> shareCurrentSong()
                    2 -> showRelatedSongs()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun shareCurrentSong() {
        val song = currentSong ?: run {
            Toast.makeText(this, R.string.nothing_to_share, Toast.LENGTH_SHORT).show()
            return
        }
        val text = "I'm listening to \"${song.title}\" by ${song.artist} on Spotifly 🎵"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_song)))
    }

    private fun showRelatedSongs() {
        val song = currentSong ?: return
        val player = controller ?: run {
            Toast.makeText(this, R.string.no_player, Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.related_loading)
            .create()
        dialog.show()
        lifecycleScope.launch {
            val songs = withContext(Dispatchers.IO) {
                runCatching { repository.search(song.artist, 15) }.getOrDefault(emptyList())
                    .filter { it.key != song.key }
                    .take(10)
            }
            dialog.dismiss()
            if (songs.isEmpty()) {
                Toast.makeText(this@PlayerActivity, R.string.network_error, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val labels = songs.map { "${it.title} — ${it.artist}" }.toTypedArray()
            AlertDialog.Builder(this@PlayerActivity)
                .setTitle(R.string.related_songs)
                .setItems(labels) { _, which ->
                    val selected = songs[which]
                    val currentIndex = player.currentMediaItemIndex
                    val insertAt = if (player.mediaItemCount == 0) 0 else (currentIndex + 1).coerceAtMost(player.mediaItemCount)
                    player.addMediaItem(insertAt, selected.toMediaItem())
                    Toast.makeText(this@PlayerActivity, R.string.related_added, Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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

    override fun onDestroy() {
        sleepRunnable?.let { handler.removeCallbacks(it) }
        sleepRunnable = null
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.fade_in, R.anim.slide_down_out)
    }
}
