package com.spotifly.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.common.util.concurrent.ListenableFuture
import com.spotifly.app.data.FavoritesStore
import com.spotifly.app.data.MusicRepository
import com.spotifly.app.model.Song
import com.spotifly.app.player.toMediaItem
import com.spotifly.app.player.toSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private enum class Tab { HOME, SEARCH, LIBRARY }

    private data class Category(
        val labelRes: Int,
        val query: String?,
        val trending: Boolean = false
    )

    private val categories = listOf(
        Category(R.string.trending, null, trending = true),
        Category(R.string.bollywood, "bollywood hits"),
        Category(R.string.punjabi, "punjabi hits"),
        Category(R.string.english, "english hits 2026"),
        Category(R.string.chill, "lofi chill"),
        Category(R.string.focus, "focus instrumental")
    )

    private lateinit var repository: MusicRepository
    private lateinit var favorites: FavoritesStore
    private lateinit var adapter: SongAdapter

    private lateinit var subtitleText: TextView
    private lateinit var searchInput: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var chipGroup: ChipGroup
    private lateinit var sectionTitle: TextView
    private lateinit var songList: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyState: LinearLayout
    private lateinit var emptyText: TextView
    private lateinit var btnRetry: Button
    private lateinit var miniPlayer: LinearLayout
    private lateinit var playerArt: ImageView
    private lateinit var playerTitle: TextView
    private lateinit var playerArtist: TextView
    private lateinit var btnMiniPlay: ImageButton
    private lateinit var btnMiniPrev: ImageButton
    private lateinit var btnMiniNext: ImageButton
    private lateinit var miniProgress: ProgressBar
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var btnImport: ImageButton

    private val categoryChips = mutableMapOf<Category, Chip>()
    private var selectedCategory: Category = categories.first()
    private var currentTab: Tab = Tab.HOME
    private var homeCategory: Category? = null
    private var homeItems: List<Song> = emptyList()
    private var homeLoaded = false
    private var searchItems: List<Song> = emptyList()
    private var lastSearchQuery = ""
    private var requestSeq = 0
    private var suppressNav = false

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var pendingPlay: Pair<List<Song>, Int>? = null

    private val handler = Handler(Looper.getMainLooper())
    private var pendingSearch: Runnable? = null

    private val progressTicker = object : Runnable {
        override fun run() {
            updateMiniPlayer()
            handler.postDelayed(this, 500L)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateMiniPlayer()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = MusicRepository.createDefault()
        favorites = FavoritesStore(this)

        subtitleText = findViewById(R.id.subtitleText)
        searchInput = findViewById(R.id.searchInput)
        btnClearSearch = findViewById(R.id.btnClearSearch)
        chipGroup = findViewById(R.id.chipGroup)
        sectionTitle = findViewById(R.id.sectionTitle)
        songList = findViewById(R.id.songList)
        progressBar = findViewById(R.id.progressBar)
        emptyState = findViewById(R.id.emptyState)
        emptyText = findViewById(R.id.emptyText)
        btnRetry = findViewById(R.id.btnRetry)
        miniPlayer = findViewById(R.id.miniPlayer)
        playerArt = findViewById(R.id.playerArt)
        playerTitle = findViewById(R.id.playerTitle)
        playerArtist = findViewById(R.id.playerArtist)
        btnMiniPlay = findViewById(R.id.btnPlay)
        btnMiniPrev = findViewById(R.id.btnPrev)
        btnMiniNext = findViewById(R.id.btnNext)
        miniProgress = findViewById(R.id.miniProgress)
        bottomNav = findViewById(R.id.bottomNav)
        btnImport = findViewById(R.id.btnImport)

        adapter = SongAdapter { _, position ->
            val list = adapter.getItems()
            if (position in list.indices) playSongs(list, position)
        }
        songList.layoutManager = LinearLayoutManager(this)
        songList.adapter = adapter

        setupChips()
        setupSearch()
        setupListeners()
        requestNotificationPermission()

        switchTab(Tab.HOME, focusSearch = false)
    }

    private fun setupChips() {
        val pairs = listOf(
            findViewById<Chip>(R.id.chipTrending) to categories[0],
            findViewById<Chip>(R.id.chipBollywood) to categories[1],
            findViewById<Chip>(R.id.chipPunjabi) to categories[2],
            findViewById<Chip>(R.id.chipEnglish) to categories[3],
            findViewById<Chip>(R.id.chipChill) to categories[4],
            findViewById<Chip>(R.id.chipFocus) to categories[5]
        )
        pairs.forEach { (chip, category) ->
            categoryChips[category] = chip
            chip.setOnClickListener { onCategoryClicked(category) }
        }
    }

    private fun setupSearch() {
        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val query = searchInput.text.toString().trim()
                if (query.isNotEmpty()) {
                    cancelPendingSearch()
                    runSearch(query)
                    hideKeyboard()
                }
                true
            } else {
                false
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim().orEmpty()
                btnClearSearch.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                cancelPendingSearch()
                if (query.length >= 2 && currentTab == Tab.SEARCH) {
                    val runnable = Runnable {
                        val current = searchInput.text.toString().trim()
                        if (current.length >= 2 && current != lastSearchQuery && currentTab == Tab.SEARCH) {
                            runSearch(current)
                        }
                    }
                    pendingSearch = runnable
                    handler.postDelayed(runnable, 700L)
                }
            }
        })

        btnClearSearch.setOnClickListener {
            cancelPendingSearch()
            lastSearchQuery = ""
            searchInput.setText("")
            searchItems = emptyList()
            if (currentTab == Tab.SEARCH) showSearchState()
        }
    }

    private fun setupListeners() {
        btnImport.setOnClickListener { showImportDialog() }

        btnRetry.setOnClickListener {
            when (currentTab) {
                Tab.HOME -> loadHomeCategory(selectedCategory, force = true)
                Tab.SEARCH -> {
                    val query = searchInput.text.toString().trim()
                    if (query.isNotEmpty()) runSearch(query) else showSearchState()
                }
                Tab.LIBRARY -> showLibrary()
            }
        }

        bottomNav.setOnItemSelectedListener { item ->
            if (suppressNav) return@setOnItemSelectedListener true
            when (item.itemId) {
                R.id.nav_home -> { switchTab(Tab.HOME, focusSearch = false); true }
                R.id.nav_search -> { switchTab(Tab.SEARCH, focusSearch = true); true }
                R.id.nav_library -> { switchTab(Tab.LIBRARY, focusSearch = false); true }
                else -> false
            }
        }

        miniPlayer.setOnClickListener {
            val current = controller?.currentMediaItem
            if (current != null) {
                startActivity(Intent(this, PlayerActivity::class.java))
            } else if (adapter.getItems().isNotEmpty()) {
                playSongs(adapter.getItems(), 0)
            } else {
                Toast.makeText(this, R.string.select_song, Toast.LENGTH_SHORT).show()
            }
        }

        btnMiniPlay.setOnClickListener {
            val player = controller ?: return@setOnClickListener
            when {
                player.isPlaying -> player.pause()
                player.mediaItemCount == 0 -> {
                    val list = adapter.getItems()
                    if (list.isNotEmpty()) playSongs(list, 0)
                }
                else -> player.play()
            }
        }

        btnMiniNext.setOnClickListener {
            controller?.seekToNext()
        }

        btnMiniPrev.setOnClickListener {
            controller?.seekToPrevious()
        }
    }

    private fun switchTab(tab: Tab, focusSearch: Boolean) {
        currentTab = tab
        cancelPendingSearch()
        val targetNavId = when (tab) {
            Tab.HOME -> R.id.nav_home
            Tab.SEARCH -> R.id.nav_search
            Tab.LIBRARY -> R.id.nav_library
        }
        if (bottomNav.selectedItemId != targetNavId) {
            suppressNav = true
            bottomNav.selectedItemId = targetNavId
            suppressNav = false
        }

        when (tab) {
            Tab.HOME -> {
                chipGroup.visibility = View.VISIBLE
                categoryChips[selectedCategory]?.let { chipGroup.check(it.id) }
                subtitleText.text = getString(R.string.good_evening)
                showHomeCached()
            }
            Tab.SEARCH -> {
                chipGroup.visibility = View.VISIBLE
                subtitleText.text = getString(R.string.search_subtitle)
                if (focusSearch) {
                    searchInput.requestFocus()
                    showKeyboard()
                }
                showSearchState()
            }
            Tab.LIBRARY -> {
                chipGroup.visibility = View.GONE
                subtitleText.text = getString(R.string.library_subtitle)
                showLibrary()
            }
        }
    }

    private fun onCategoryClicked(category: Category) {
        when (currentTab) {
            Tab.SEARCH -> {
                val query = if (category.trending) "top hits 2026" else category.query.orEmpty()
                cancelPendingSearch()
                searchInput.setText(query)
                searchInput.setSelection(query.length)
                runSearch(query, titleOverride = getString(category.labelRes))
            }
            Tab.HOME -> loadHomeCategory(category)
            Tab.LIBRARY -> {
                switchTab(Tab.HOME, focusSearch = false)
                loadHomeCategory(category)
            }
        }
    }

    private fun showHomeCached() {
        sectionTitle.text = getString(selectedCategory.labelRes)
        if (homeLoaded && homeCategory == selectedCategory && homeItems.isNotEmpty()) {
            adapter.submit(homeItems)
            showLoading(false)
            showEmpty(false, "", false)
        } else {
            loadHomeCategory(selectedCategory)
        }
    }

    private fun loadHomeCategory(category: Category, force: Boolean = false) {
        selectedCategory = category
        categoryChips[category]?.let { chipGroup.check(it.id) }
        sectionTitle.text = getString(category.labelRes)
        if (!force && homeLoaded && homeCategory == category && homeItems.isNotEmpty()) {
            adapter.submit(homeItems)
            showLoading(false)
            showEmpty(false, "", false)
            return
        }

        adapter.submit(emptyList())
        showLoading(true)
        showEmpty(false, "", false)
        val seq = ++requestSeq
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) {
                if (category.trending) {
                    repository.trending()
                } else {
                    repository.search(category.query.orEmpty())
                }
            }
            if (seq != requestSeq || currentTab != Tab.HOME) return@launch
            showLoading(false)
            homeItems = items
            homeLoaded = true
            homeCategory = category
            adapter.submit(items)
            if (items.isEmpty()) {
                showEmpty(true, getString(R.string.network_error), true)
            } else {
                showEmpty(false, "", false)
                songList.scrollToPosition(0)
            }
        }
    }

    private fun showSearchState() {
        showLoading(false)
        val query = searchInput.text.toString().trim()
        sectionTitle.text = if (query.isEmpty()) {
            getString(R.string.search_title)
        } else {
            getString(R.string.results_for, query.take(40))
        }
        if (searchItems.isNotEmpty()) {
            adapter.submit(searchItems)
            showEmpty(false, "", false)
        } else {
            adapter.submit(emptyList())
            val message = if (query.isEmpty()) {
                getString(R.string.search_prompt)
            } else {
                getString(R.string.search_prompt_q)
            }
            showEmpty(true, message, false)
        }
    }

    private fun runSearch(
        query: String,
        titleOverride: String? = null,
        useCollectionLink: Boolean = false
    ) {
        val q = query.trim()
        if (q.isEmpty()) return
        lastSearchQuery = q
        cancelPendingSearch()
        if (currentTab != Tab.SEARCH) switchTab(Tab.SEARCH, focusSearch = false)
        showLoading(true)
        showEmpty(false, "", false)
        sectionTitle.text = titleOverride ?: getString(R.string.results_for, q.take(40))
        val seq = ++requestSeq
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) {
                if (useCollectionLink || repository.isCollectionLink(q)) {
                    repository.collection(q)
                } else {
                    repository.search(q)
                }
            }
            if (seq != requestSeq || currentTab != Tab.SEARCH) return@launch
            showLoading(false)
            searchItems = items
            adapter.submit(items)
            if (items.isEmpty()) {
                showEmpty(true, getString(R.string.no_results_retry), true)
            } else {
                showEmpty(false, "", false)
                songList.scrollToPosition(0)
            }
        }
    }

    private fun showLibrary() {
        showLoading(false)
        val liked = favorites.getAll()
        sectionTitle.text = getString(R.string.liked_songs_title)
        adapter.submit(liked)
        if (liked.isEmpty()) {
            showEmpty(true, getString(R.string.library_empty), false)
        } else {
            showEmpty(false, "", false)
            songList.scrollToPosition(0)
        }
    }

    private fun showLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
    }

    private fun showEmpty(show: Boolean, message: String, showRetry: Boolean) {
        emptyState.visibility = if (show) View.VISIBLE else View.GONE
        if (show) emptyText.text = message
        btnRetry.visibility = if (showRetry) View.VISIBLE else View.GONE
    }

    private fun playSongs(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        val index = startIndex.coerceIn(0, songs.lastIndex)
        val player = controller
        if (player == null) {
            pendingPlay = songs.toList() to index
            return
        }
        player.setMediaItems(songs.map { it.toMediaItem() }, index, 0L)
        player.prepare()
        player.play()
    }

    private fun showImportDialog() {
        val input = EditText(this)
        input.hint = getString(R.string.import_hint)
        input.setSingleLine(true)
        val container = FrameLayout(this)
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(48, 16, 48, 0)
        container.addView(input, params)

        AlertDialog.Builder(this)
            .setTitle(R.string.import_title)
            .setMessage(R.string.import_message)
            .setView(container)
            .setPositiveButton(R.string.import_action) { _, _ ->
                val text = input.text.toString().trim()
                if (text.isEmpty()) {
                    Toast.makeText(this, R.string.import_empty, Toast.LENGTH_SHORT).show()
                } else {
                    importPlaylist(text)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------
    // Backend-backed recommendation / import
    // ------------------------------------------------------------------

    private lateinit var recommendationService: RecommendationService

    private fun ensureRecommendationService() {
        if (!::recommendationService.isInitialized) {
            val api = BackendApiClient(BackendConfig.url(this))
            recommendationService = RecommendationService(api, BackendConfig.userId(this))
        }
    }

    private fun importPlaylist(text: String) {
        // If it looks like a JioSaavn/Saavn collection link, use the local path
        val collection = repository.isCollectionLink(text)
        if (collection) {
            searchInput.setText(text)
            searchInput.setSelection(text.length)
            runSearch(
                text,
                titleOverride = getString(R.string.imported_title, "Playlist"),
                useCollectionLink = true
            )
            Toast.makeText(this, R.string.import_link_loaded, Toast.LENGTH_SHORT).show()
            return
        }

        // Otherwise try the backend playlist import (demo playlist ids: p1, p2)
        val playlistId = when {
            text.matches(Regex("(?i).*(late night|drive).*")) -> "p1"
            text.matches(Regex("(?i).*(study|focus|lofi).*")) -> "p2"
            text.startsWith("p") && text.length in 2..3 -> text
            else -> "p1"
        }

        ensureRecommendationService()
        lifecycleScope.launch {
            showLoading(true)
            showEmpty(false, "", false)
            val imported = withContext(Dispatchers.IO) {
                recommendationService.importPlaylist(playlistId).orEmpty().mapNotNull { item ->
                    val t = item.track
                    val query = "${t.title} ${t.artist}".trim()
                    repository.search(query, 5).firstOrNull()
                }
            }
            showLoading(false)
            if (imported.isEmpty()) {
                // Fallback to local search
                runSearch(text, titleOverride = getString(R.string.imported_title, text.take(28)))
            } else {
                searchItems = imported
                adapter.submit(imported)
                sectionTitle.text = getString(R.string.imported_title, "Playlist")
                showEmpty(false, "", false)
                songList.scrollToPosition(0)
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST
            )
        }
    }

    private fun showKeyboard() {
        searchInput.post {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return@post
            imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
    }

    private fun cancelPendingSearch() {
        pendingSearch?.let { handler.removeCallbacks(it) }
        pendingSearch = null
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
                pendingPlay?.let { (songs, index) ->
                    pendingPlay = null
                    playSongs(songs, index)
                }
                updateMiniPlayer()
            } catch (_: Exception) {
                controller = null
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun updateMiniPlayer() {
        val player = controller
        val song = player?.currentMediaItem?.toSong()
        if (player != null && song != null && song.title.isNotBlank()) {
            playerTitle.text = song.title
            playerArtist.text = song.artist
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
            btnMiniPlay.setImageResource(
                if (player.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )
            val duration = if (player.duration > 0) player.duration else song.durationMs
            val position = player.currentPosition.coerceAtLeast(0L)
            miniProgress.max = 1000
            miniProgress.progress = if (duration > 0) {
                ((position.coerceAtMost(duration) * 1000L) / duration).toInt().coerceIn(0, 1000)
            } else {
                0
            }
        } else {
            playerTitle.text = getString(R.string.not_playing)
            playerArtist.text = getString(R.string.select_song)
            Glide.with(this).clear(playerArt)
            playerArt.setImageResource(R.drawable.ic_music)
            btnMiniPlay.setImageResource(R.drawable.ic_play)
            miniProgress.progress = 0
        }
    }

    override fun onStart() {
        super.onStart()
        connectController()
        handler.removeCallbacks(progressTicker)
        handler.post(progressTicker)
    }

    override fun onStop() {
        handler.removeCallbacks(progressTicker)
        cancelPendingSearch()
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { future ->
            controllerFuture = null
            MediaController.releaseFuture(future)
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (currentTab == Tab.LIBRARY) showLibrary()
    }

    override fun onDestroy() {
        handler.removeCallbacks(progressTicker)
        cancelPendingSearch()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_PERMISSION_REQUEST = 1001
    }
}
