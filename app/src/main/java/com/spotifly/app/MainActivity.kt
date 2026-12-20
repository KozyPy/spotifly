package com.spotifly.app

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import retrofit2.*
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class Song(
    val title: String,
    val artist: String,
    val artwork: String,
    val previewUrl: String,
    val durationMs: Long = 30000L
)

data class ITunesResponse(val results: List<ITunesTrack>)
data class ITunesTrack(
    val trackName: String?,
    val artistName: String?,
    val artworkUrl100: String?,
    val previewUrl: String?,
    val trackTimeMillis: Long?
)

interface ITunesApi {
    @GET("search")
    fun search(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("limit") limit: Int = 25
    ): Call<ITunesResponse>
}

class SongAdapter(
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<SongAdapter.VH>() {
    private val items = mutableListOf<Song>()

    fun submit(list: List<Song>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun getItems(): List<Song> = items

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val art: ImageView = v.findViewById(R.id.songArt)
        val title: TextView = v.findViewById(R.id.songTitle)
        val artist: TextView = v.findViewById(R.id.songArtist)
        val duration: TextView = v.findViewById(R.id.songDuration)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = items[position]
        holder.title.text = s.title
        holder.artist.text = s.artist
        holder.duration.text = formatMs(s.durationMs)
        if (s.artwork.isNotBlank()) {
            Glide.with(holder.art).load(s.artwork).placeholder(R.drawable.ic_music).into(holder.art)
        } else {
            holder.art.setImageResource(R.drawable.ic_music)
        }
        holder.itemView.setOnClickListener { onClick(position) }
    }

    override fun getItemCount(): Int = items.size
}

fun formatMs(ms: Long): String {
    val total = (ms / 1000).toInt()
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: SongAdapter
    private lateinit var playerTitle: TextView
    private lateinit var playerArtist: TextView
    private lateinit var playerArt: ImageView
    private lateinit var btnPlay: ImageButton
    private lateinit var seekBar: SeekBar
    private lateinit var searchInput: EditText
    private lateinit var sectionTitle: TextView
    private lateinit var subtitleText: TextView

    private var mediaPlayer: MediaPlayer? = null
    private var currentIndex = -1
    private var isPlaying = false
    private val handler = Handler(Looper.getMainLooper())

    private val api: ITunesApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://itunes.apple.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ITunesApi::class.java)
    }

    private val allSongs = mutableListOf<Song>()
    private val trendingSongs = listOf(
        Song("Blinding Lights", "The Weeknd", "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/6f/bc/e6/6fbce6c4-c38c-72d8-4fd0-66cfff32f679/20UMGIM12176.rgb.jpg/100x100bb.jpg", "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/d6/87/41/d687410c-4714-af1d-e055-3296d4777226/mzaf_3899967882325561494.plus.aac.p.m4a"),
        Song("Shape of You", "Ed Sheeran", "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/9c/99/1a/9c991a65-9d55-67f4-8a87-9d5a7a0f2393/190295851286.jpg/100x100bb.jpg", "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview211/v4/3f/8e/0d/3f8e0d57-6a05-1f26-8812-27d32a5e4b39/mzaf_16104964514526405636.plus.aac.p.m4a"),
        Song("Levitating", "Dua Lipa", "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/00/3d/f4/003df4d5-0a67-9e04-7c5b-4975b6d26c20/190295092665.jpg/100x100bb.jpg", "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/0a/3e/58/0a3e58fe-7d0e-0f0a-40b3-998e2f7a1d6e/mzaf_17009444573905321921.plus.aac.p.m4a"),
        Song("As It Was", "Harry Styles", "https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/2a/19/fb/2a19fb85-2f70-9e44-f2a9-82abe679b88e/886449990061.jpg/100x100bb.jpg", "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/4f/6f/7a/4f6f7a9a-f1f9-7fb6-8b9e-6f0c6e7f3d6b/mzaf_11317877039488364853.plus.aac.p.m4a"),
        Song("Stay", "The Kid LAROI & Justin Bieber", "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/18/f1/54/18f15459-31e2-22f2-4fb2-2a9e5f6c9e76/886449473663.jpg/100x100bb.jpg", "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/4d/56/36/4d5636be-0e73-97a7-1fc8-951b5c8ac3e8/mzaf_11245828735905225488.plus.aac.p.m4a")
    )

    private val progressRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null && isPlaying) {
                val dur = mp.duration.coerceAtLeast(1)
                seekBar.progress = ((mp.currentPosition * 100f) / dur).toInt()
                handler.postDelayed(this, 500)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        playerTitle = findViewById(R.id.playerTitle)
        playerArtist = findViewById(R.id.playerArtist)
        playerArt = findViewById(R.id.playerArt)
        btnPlay = findViewById(R.id.btnPlay)
        seekBar = findViewById(R.id.seekBar)
        searchInput = findViewById(R.id.searchInput)
        sectionTitle = findViewById(R.id.sectionTitle)
        subtitleText = findViewById(R.id.subtitleText)

        val songList = findViewById<RecyclerView>(R.id.songList)
        adapter = SongAdapter { index -> playSong(index) }
        songList.layoutManager = LinearLayoutManager(this)
        songList.adapter = adapter

        allSongs.addAll(trendingSongs)
        adapter.submit(allSongs.toList())

        findViewById<ImageButton>(R.id.btnPlay).setOnClickListener { togglePlay() }
        findViewById<ImageButton>(R.id.btnNext).setOnClickListener { nextSong() }
        findViewById<ImageButton>(R.id.btnPrev).setOnClickListener { prevSong() }
        findViewById<ImageButton>(R.id.btnImport).setOnClickListener { showImportDialog() }

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val q = searchInput.text.toString().trim()
                if (q.isNotEmpty()) searchSongs(q)
                true
            } else false
        }

        findViewById<Chip>(R.id.chipAll).setOnClickListener { showLocal(allSongs, "All songs") }
        findViewById<Chip>(R.id.chipTrending).setOnClickListener { showLocal(trendingSongs, "Trending now") }
        findViewById<Chip>(R.id.chipChill).setOnClickListener { searchSongs("lofi chill") }
        findViewById<Chip>(R.id.chipFocus).setOnClickListener { searchSongs("focus instrumental") }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNav)
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> { showLocal(allSongs, "Trending now"); subtitleText.text = "Good evening"; true }
                R.id.nav_search -> { searchInput.requestFocus(); subtitleText.text = "Find your vibe"; true }
                R.id.nav_library -> { showLocal(allSongs, "Your Library"); subtitleText.text = "Your saved music"; true }
                else -> false
            }
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {}
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val mp = mediaPlayer ?: return
                val dur = mp.duration
                mp.seekTo((dur * (sb?.progress ?: 0)) / 100)
            }
        })

        // Load initial recommendations from open API
        searchSongs("top hits 2024")
    }

    private fun showLocal(list: List<Song>, title: String) {
        sectionTitle.text = title
        adapter.submit(list.toList())
    }

    private fun searchSongs(query: String) {
        sectionTitle.text = "Results for \"$query\""
        api.search(query).enqueue(object : Callback<ITunesResponse> {
            override fun onResponse(call: Call<ITunesResponse>, response: Response<ITunesResponse>) {
                val tracks = response.body()?.results.orEmpty()
                    .filter { !it.previewUrl.isNullOrBlank() && !it.trackName.isNullOrBlank() }
                    .map {
                        Song(
                            title = it.trackName ?: "Unknown",
                            artist = it.artistName ?: "Unknown artist",
                            artwork = (it.artworkUrl100 ?: "").replace("100x100bb", "300x300bb"),
                            previewUrl = it.previewUrl ?: "",
                            durationMs = it.trackTimeMillis ?: 30000L
                        )
                    }
                if (tracks.isNotEmpty()) {
                    adapter.submit(tracks)
                    // keep as current list for next/prev
                    allSongs.clear()
                    allSongs.addAll(tracks)
                } else {
                    Toast.makeText(this@MainActivity, "No results found", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onFailure(call: Call<ITunesResponse>, t: Throwable) {
                Toast.makeText(this@MainActivity, "Network error. Showing local picks.", Toast.LENGTH_SHORT).show()
                showLocal(trendingSongs, "Trending now")
            }
        })
    }

    private fun playSong(index: Int) {
        val list = adapter.getItems()
        if (index < 0 || index >= list.size) return
        val song = list[index]
        if (song.previewUrl.isBlank()) {
            Toast.makeText(this, "No preview available for this track", Toast.LENGTH_SHORT).show()
            return
        }
        currentIndex = index
        playerTitle.text = song.title
        playerArtist.text = song.artist
        if (song.artwork.isNotBlank()) {
            Glide.with(this).load(song.artwork).placeholder(R.drawable.ic_music).into(playerArt)
        } else {
            playerArt.setImageResource(R.drawable.ic_music)
        }

        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            try {
                setDataSource(song.previewUrl)
                setOnPreparedListener {
                    start()
                    this@MainActivity.isPlaying = true
                    btnPlay.setImageResource(R.drawable.ic_pause)
                    handler.post(progressRunnable)
                }
                setOnCompletionListener {
                    this@MainActivity.isPlaying = false
                    btnPlay.setImageResource(R.drawable.ic_play)
                    seekBar.progress = 0
                }
                setOnErrorListener { _, _, _ ->
                    this@MainActivity.isPlaying = false
                    btnPlay.setImageResource(R.drawable.ic_play)
                    Toast.makeText(this@MainActivity, "Could not play this preview", Toast.LENGTH_SHORT).show()
                    true
                }
                prepareAsync()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Could not play this preview", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun togglePlay() {
        val mp = mediaPlayer ?: run {
            if (adapter.getItems().isNotEmpty()) playSong(0)
            return
        }
        if (isPlaying) {
            mp.pause()
            isPlaying = false
            btnPlay.setImageResource(R.drawable.ic_play)
        } else {
            mp.start()
            isPlaying = true
            btnPlay.setImageResource(R.drawable.ic_pause)
            handler.post(progressRunnable)
        }
    }

    private fun nextSong() {
        val list = adapter.getItems()
        if (list.isEmpty()) return
        val next = if (currentIndex + 1 < list.size) currentIndex + 1 else 0
        playSong(next)
    }

    private fun prevSong() {
        val list = adapter.getItems()
        if (list.isEmpty()) return
        val prev = if (currentIndex - 1 >= 0) currentIndex - 1 else list.lastIndex
        playSong(prev)
    }

    private fun showImportDialog() {
        val input = EditText(this)
        input.hint = "Paste Spotify playlist name or link"
        input.setPadding(48, 32, 48, 16)
        AlertDialog.Builder(this)
            .setTitle("Import Playlist")
            .setMessage("Demo import: enter a name/link and Spotifly will create a local imported mix. (Real Spotify OAuth can be added with your client ID.)")
            .setView(input)
            .setPositiveButton("Import") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "My Playlist" }
                val imported = listOf(
                    Song("Imported • $name Mix 1", "Spotifly", "", "", 210000),
                    Song("Imported • $name Mix 2", "Spotifly", "", "", 185000),
                    Song("Imported • $name Mix 3", "Spotifly", "", "", 200000)
                )
                val merged = imported + adapter.getItems()
                allSongs.clear()
                allSongs.addAll(merged)
                adapter.submit(allSongs.toList())
                sectionTitle.text = "Imported: $name"
                Toast.makeText(this, "Playlist imported (demo)", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(progressRunnable)
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
    }
}
