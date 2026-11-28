package uz.musiqa.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var allSongs: List<Song> = emptyList()
    private var selectedPlaylist: String = "Barchasi"
    private var searchQuery: String = ""
    private var activeTab: Int = 0

    private lateinit var dynamicIsland: DynamicIslandView
    private lateinit var playlistRow: LinearLayout
    private lateinit var songListContainer: LinearLayout
    private lateinit var miniTitleTv: TextView
    private lateinit var miniArtistTv: TextView
    private lateinit var miniDisc: DiscView
    private lateinit var miniPlayBtn: Ic
    private lateinit var miniNextBtn: Ic
    private lateinit var tabLibraryLabel: TextView
    private lateinit var tabListenLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestAudioPermissionIfNeeded()
        ContextCompat.startForegroundService(this, Intent(this, PlayerService::class.java))

        allSongs = Library.loadSongs(contentResolver)
        Player.setQueue(allSongs, 0, selectedPlaylist)

        buildIosMusicGlassUI()
        renderApplePlaylists()
        renderSongs()
        observePlayerState()
    }

    private fun requestAudioPermissionIfNeeded() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(perm), 301)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 301) {
            allSongs = Library.loadSongs(contentResolver)
            Player.setQueue(allSongs, 0, selectedPlaylist)
            renderSongs()
        }
    }

    private fun toggleCurrentFavorite() {
        val song = Player.state.value.currentSong ?: return
        Player.toggleFavorite(song.id)
        renderSongs()
    }

    private fun buildIosMusicGlassUI() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(G.bgPure)
        }

        val ambientAura = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#38FA2D48"),
                    Color.parseColor("#285E5CE6"),
                    Color.parseColor("#00050507")
                )
            )
        }
        root.addView(
            ambientAura,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, G.dp(this, 310f))
        )

        val contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                G.dp(this@MainActivity, 18f),
                G.dp(this@MainActivity, 12f),
                G.dp(this@MainActivity, 18f),
                G.dp(this@MainActivity, 148f)
            )
        }

        dynamicIsland = DynamicIslandView(this).apply {
            setControls(
                onHeartClick = { toggleCurrentFavorite() },
                onPlayPauseClick = { Player.togglePlayPause(this@MainActivity) },
                onNextClick = { Player.next(this@MainActivity) }
            )
        }
        contentColumn.addView(
            dynamicIsland,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = G.dp(this@MainActivity, 14f)
            }
        )

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val largeTitle = TextView(this).apply {
            text = "Kutubxona"
            setTextColor(G.textPrimary)
            textSize = 32f
            paint.isFakeBoldText = true
        }
        headerRow.addView(largeTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val shufflePill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = G.applePinkGlass(this@MainActivity, 18f)
            setPadding(G.dp(this@MainActivity, 14f), G.dp(this@MainActivity, 9f), G.dp(this@MainActivity, 14f), G.dp(this@MainActivity, 9f))
            val shIcon = Ic(this@MainActivity, symbol = SfSymbolType.SHUFFLE, tintColor = Color.WHITE)
            addView(shIcon, LinearLayout.LayoutParams(G.dp(this@MainActivity, 18f), G.dp(this@MainActivity, 18f)))
            val shText = TextView(this@MainActivity).apply {
                text = "Aralash"
                setTextColor(Color.WHITE)
                textSize = 13f
                paint.isFakeBoldText = true
                setPadding(G.dp(this@MainActivity, 6f), 0, 0, 0)
            }
            addView(shText)
            setOnClickListener {
                Player.toggleShuffle()
                shIcon.setActive(Player.state.value.shuffle)
                if (Player.state.value.queue.isNotEmpty()) {
                    Player.next(this@MainActivity)
                    dynamicIsland.setExpanded(true)
                }
            }
        }
        headerRow.addView(shufflePill)
        contentColumn.addView(headerRow)

        val searchContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = G.liquidGlass(this@MainActivity, 16f)
            setPadding(G.dp(this@MainActivity, 14f), G.dp(this@MainActivity, 4f), G.dp(this@MainActivity, 14f), G.dp(this@MainActivity, 4f))
        }
        val searchIcon = Ic(this, symbol = SfSymbolType.SEARCH_GLASS, tintColor = G.textSecondary)
        searchContainer.addView(searchIcon, LinearLayout.LayoutParams(G.dp(this, 18f), G.dp(this, 18f)))

        val searchInput = EditText(this).apply {
            hint = "Ios-Music kutubxonasidan qidirish"
            setHintTextColor(G.textSecondary)
            setTextColor(G.textPrimary)
            textSize = 14f
            background = null
            singleLine = true
            setPadding(G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 10f), 0, G.dp(this@MainActivity, 10f))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString().orEmpty().trim()
                    renderSongs()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        searchContainer.addView(searchInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        contentColumn.addView(
            searchContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = G.dp(this@MainActivity, 14f)
                bottomMargin = G.dp(this@MainActivity, 16f)
            }
        )

        val plHeader = TextView(this).apply {
            text = "Pleylistlar"
            setTextColor(G.textPrimary)
            textSize = 19f
            paint.isFakeBoldText = true
        }
        contentColumn.addView(plHeader)

        val plScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        playlistRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, G.dp(this@MainActivity, 10f), 0, G.dp(this@MainActivity, 16f))
        }
        plScroll.addView(playlistRow)
        contentColumn.addView(plScroll)

        val songsHeader = TextView(this).apply {
            text = "Qo'shiqlar"
            setTextColor(G.textPrimary)
            textSize = 19f
            paint.isFakeBoldText = true
            setPadding(0, 0, 0, G.dp(this@MainActivity, 10f))
        }
        contentColumn.addView(songsHeader)

        val listScroll = ScrollView(this)
        songListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listScroll.addView(songListContainer)
        contentColumn.addView(listScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(contentColumn)

        val bottomStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(G.dp(this@MainActivity, 14f), 0, G.dp(this@MainActivity, 14f), G.dp(this@MainActivity, 12f))
        }

        val floatingMiniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = G.liquidGlass(
                this@MainActivity,
                radiusDp = 22f,
                fill = G.glassDock,
                border = G.glassSpecular,
                borderWidthDp = 1.1f
            )
            elevation = G.dp(this@MainActivity, 16f).toFloat()
            setPadding(G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 8f), G.dp(this@MainActivity, 12f), G.dp(this@MainActivity, 8f))
            setOnClickListener { dynamicIsland.setExpanded(true) }
        }

        miniDisc = DiscView(this)
        floatingMiniPlayer.addView(miniDisc, LinearLayout.LayoutParams(G.dp(this, 42f), G.dp(this, 42f)))

        val miniTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(G.dp(this@MainActivity, 12f), 0, G.dp(this@MainActivity, 8f), 0)
        }
        miniTitleTv = TextView(this).apply {
            text = "Liquid Horizon"
            setTextColor(G.textPrimary)
            textSize = 14f
            paint.isFakeBoldText = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        miniArtistTv = TextView(this).apply {
            text = "Ios-Music Lossless"
            setTextColor(G.textSecondary)
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        miniTextCol.addView(miniTitleTv)
        miniTextCol.addView(miniArtistTv)
        floatingMiniPlayer.addView(miniTextCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        miniPlayBtn = Ic(this, symbol = SfSymbolType.PLAY_PAUSE, tintColor = Color.WHITE).apply {
            setOnClickListener { Player.togglePlayPause(this@MainActivity) }
        }
        floatingMiniPlayer.addView(miniPlayBtn, LinearLayout.LayoutParams(G.dp(this, 34f), G.dp(this, 34f)))

        miniNextBtn = Ic(this, symbol = SfSymbolType.FORWARD_END, tintColor = Color.WHITE).apply {
            setOnClickListener { Player.next(this@MainActivity) }
        }
        floatingMiniPlayer.addView(miniNextBtn, LinearLayout.LayoutParams(G.dp(this, 34f), G.dp(this, 34f)))

        bottomStack.addView(
            floatingMiniPlayer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, G.dp(this, 60f)).apply {
                bottomMargin = G.dp(this@MainActivity, 8f)
            }
        )

        val iosTabPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = G.liquidGlass(this@MainActivity, radiusDp = 24f, fill = G.glassDock, border = G.glassSubtleBorder)
            setPadding(G.dp(this@MainActivity, 16f), G.dp(this@MainActivity, 6f), G.dp(this@MainActivity, 16f), G.dp(this@MainActivity, 6f))
        }

        val tab1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val ic1 = Ic(this@MainActivity, symbol = SfSymbolType.LIBRARY_TAB, tintColor = G.applePink)
            addView(ic1, LinearLayout.LayoutParams(G.dp(this@MainActivity, 22f), G.dp(this@MainActivity, 22f)))
            tabLibraryLabel = TextView(this@MainActivity).apply {
                text = "Kutubxona"
                setTextColor(G.applePink)
                textSize = 10.5f
                paint.isFakeBoldText = true
            }
            addView(tabLibraryLabel)
            setOnClickListener {
                activeTab = 0
                selectedPlaylist = "Barchasi"
                tabLibraryLabel.setTextColor(G.applePink)
                tabListenLabel.setTextColor(G.textSecondary)
                renderApplePlaylists()
                renderSongs()
            }
        }
        iosTabPill.addView(tab1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val tab2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val ic2 = Ic(this@MainActivity, symbol = SfSymbolType.LISTEN_TAB, tintColor = G.textSecondary)
            addView(ic2, LinearLayout.LayoutParams(G.dp(this@MainActivity, 22f), G.dp(this@MainActivity, 22f)))
            tabListenLabel = TextView(this@MainActivity).apply {
                text = "Saralanganlar"
                setTextColor(G.textSecondary)
                textSize = 10.5f
                paint.isFakeBoldText = true
            }
            addView(tabListenLabel)
            setOnClickListener {
                activeTab = 1
                selectedPlaylist = "Saralanganlar"
                tabListenLabel.setTextColor(G.applePink)
                tabLibraryLabel.setTextColor(G.textSecondary)
                renderApplePlaylists()
                renderSongs()
            }
        }
        iosTabPill.addView(tab2, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        bottomStack.addView(
            iosTabPill,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, G.dp(this, 50f))
        )

        root.addView(
            bottomStack,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )

        setContentView(root)
    }

    private fun renderApplePlaylists() {
        playlistRow.removeAllViews()
        for (card in Library.applePlaylists) {
            val isSelected = card.title == selectedPlaylist
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = G.liquidGlass(
                    this@MainActivity,
                    radiusDp = 20f,
                    fill = if (isSelected) Color.parseColor("#33FA2D48") else G.glassCard,
                    border = if (isSelected) G.applePink else G.glassSubtleBorder,
                    borderWidthDp = if (isSelected) 1.5f else 1f
                )
                setPadding(G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 10f))
            }

            val artCover = FrameLayout(this).apply {
                background = G.artworkGradient(this@MainActivity, card.startColor, card.endColor, 14f)
                val note = Ic(this@MainActivity, symbol = SfSymbolType.MUSIC_NOTE_ART, tintColor = Color.WHITE)
                addView(note, FrameLayout.LayoutParams(G.dp(this@MainActivity, 32f), G.dp(this@MainActivity, 32f), Gravity.CENTER))
            }
            box.addView(artCover, LinearLayout.LayoutParams(G.dp(this, 108f), G.dp(this, 78f)))

            val titleTv = TextView(this).apply {
                text = card.title
                setTextColor(G.textPrimary)
                textSize = 13.5f
                paint.isFakeBoldText = true
                maxLines = 1
                setPadding(0, G.dp(this@MainActivity, 8f), 0, 0)
            }
            box.addView(titleTv)

            val subTv = TextView(this).apply {
                text = card.subtitle
                setTextColor(G.textSecondary)
                textSize = 11f
                maxLines = 1
            }
            box.addView(subTv)

            box.setOnClickListener {
                selectedPlaylist = card.title
                renderApplePlaylists()
                renderSongs()
            }

            playlistRow.addView(
                box,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = G.dp(this@MainActivity, 12f)
                }
            )
        }
    }

    private fun filteredSongs(): List<Song> {
        val currentQueue = Player.state.value.queue
        val source = if (currentQueue.isNotEmpty()) currentQueue else allSongs
        return source.filter { song ->
            val matchesPl = when (selectedPlaylist) {
                "Saralanganlar" -> song.isFavorite
                else -> true
            }
            val matchesSearch = searchQuery.isEmpty() ||
                song.title.contains(searchQuery, ignoreCase = true) ||
                song.artist.contains(searchQuery, ignoreCase = true)
            matchesPl && matchesSearch
        }
    }

    private fun renderSongs() {
        songListContainer.removeAllViews()
        val list = filteredSongs()
        val activeSongId = Player.state.value.currentSong?.id

        for (song in list) {
            val isCurrent = song.id == activeSongId
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = G.liquidGlass(
                    this@MainActivity,
                    radiusDp = 18f,
                    fill = if (isCurrent) Color.parseColor("#2EFA2D48") else G.glassCard,
                    border = if (isCurrent) G.glassSpecular else G.glassSubtleBorder
                )
                setPadding(G.dp(this@MainActivity, 10f), G.dp(this@MainActivity, 9f), G.dp(this@MainActivity, 12f), G.dp(this@MainActivity, 9f))
            }

            val coverSquare = FrameLayout(this).apply {
                background = G.artworkGradient(this@MainActivity, song.accentStart, song.accentEnd, 12f)
                val sym = if (isCurrent) {
                    Ic(this@MainActivity, symbol = SfSymbolType.WAVEFORM, tintColor = Color.WHITE).apply {
                        setActive(Player.state.value.isPlaying)
                    }
                } else {
                    Ic(this@MainActivity, symbol = SfSymbolType.MUSIC_NOTE_ART, tintColor = Color.WHITE)
                }
                addView(sym, FrameLayout.LayoutParams(G.dp(this@MainActivity, 22f), G.dp(this@MainActivity, 22f), Gravity.CENTER))
            }
            row.addView(coverSquare, LinearLayout.LayoutParams(G.dp(this, 48f), G.dp(this, 48f)))

            val meta = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(G.dp(this@MainActivity, 12f), 0, G.dp(this@MainActivity, 8f), 0)
            }
            val titleTv = TextView(this).apply {
                text = song.title
                setTextColor(if (isCurrent) G.applePink else G.textPrimary)
                textSize = 15f
                paint.isFakeBoldText = true
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val artistTv = TextView(this).apply {
                text = "${song.artist} — ${song.album}"
                setTextColor(G.textSecondary)
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            meta.addView(titleTv)
            meta.addView(artistTv)
            row.addView(meta, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val favBtn = Ic(this, symbol = SfSymbolType.HEART_FILL, tintColor = G.textSecondary).apply {
                setLiked(song.isFavorite)
                setOnClickListener {
                    Player.toggleFavorite(song.id)
                    renderSongs()
                }
            }
            row.addView(favBtn, LinearLayout.LayoutParams(G.dp(this, 28f), G.dp(this, 28f)))

            row.setOnClickListener {
                Player.playSong(this@MainActivity, song, list)
                dynamicIsland.setExpanded(true)
            }

            songListContainer.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = G.dp(this@MainActivity, 9f)
                }
            )
        }
    }

    private fun observePlayerState() {
        lifecycleScope.launch {
            Player.state.collect { state ->
                val song = state.currentSong
                if (song != null) {
                    miniTitleTv.text = song.title
                    miniArtistTv.text = song.artist
                    dynamicIsland.updateTrack(song.title, song.artist, state.isPlaying, song.isFavorite)
                }
                miniPlayBtn.setActive(state.isPlaying)
                miniDisc.setRotating(state.isPlaying)
                renderSongs()
            }
        }
    }
}
