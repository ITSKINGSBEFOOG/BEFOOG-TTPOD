package com.befoog.music

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File

data class Song(val id: Long, val title: String, val artist: String, val path: String, val uri: Uri, val dateAdded: Long)

class MainActivity : AppCompatActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var allSongs = mutableListOf<Song>()
    private var currentList = mutableListOf<Song>()
    private var currentIndex = 0
    private var isPlaying = false
    private var currentFolder = "ALL SONGS"
    private var currentPlaylistName: String? = null
    private var currentFolderPath: String? = null

    private var isSelectionMode = false
    private var selectedPaths = mutableSetOf<String>()

    private var playlists = mutableMapOf<String, MutableList<String>>()
    private val playlistNames = listOf("BEFOOG 1", "BEFOOG 2", "BEFOOG 3", "BEFOOG 4", "BEFOOG 5", "BEFOOG 6")

    private lateinit var mainLayout: LinearLayout
    private lateinit var listLayout: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var selectionBar: LinearLayout
    private lateinit var selectionInfo: TextView
    private lateinit var playerTitle: TextView
    private lateinit var playBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadPlaylists()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(20, 30, 20, 20)
            setBackgroundColor(0xFF111111.toInt())
        }
        titleText = TextView(this).apply {
            text = "BEFOOG MUSIC"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val homeBtn = Button(this).apply { text = "Home" }
        val allBtn = Button(this).apply { text = "All Songs" }
        val folderBtn = Button(this).apply { text = "Folders" }
        homeBtn.setOnClickListener { exitSelectionMode(); showHome() }
        allBtn.setOnClickListener { showSongs("ALL SONGS", null, null) }
        folderBtn.setOnClickListener { exitSelectionMode(); showFolders() }
        topBar.addView(titleText)
        topBar.addView(homeBtn)
        topBar.addView(allBtn)
        topBar.addView(folderBtn)
        root.addView(topBar)

        selectionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFFFFC107.toInt())
            visibility = View.GONE
        }
        selectionInfo = TextView(this).apply {
            text = "0 Selected"
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val selectAllBtn = Button(this).apply { text = "Select All" }
        val addBtn = Button(this).apply { text = "Add to Playlist" }
        val shareBtn = Button(this).apply { text = "Share" }
        val deleteBtn = Button(this).apply { text = "Delete" }
        val cancelBtn = Button(this).apply { text = "X" }
        selectAllBtn.setOnClickListener { selectAllCurrent() }
        addBtn.setOnClickListener { showAddToPlaylistDialog() }
        shareBtn.setOnClickListener { shareSelected() }
        deleteBtn.setOnClickListener { deleteSelected() }
        cancelBtn.setOnClickListener { exitSelectionMode(); refreshCurrent() }
        selectionBar.addView(selectionInfo)
        selectionBar.addView(selectAllBtn)
        selectionBar.addView(addBtn)
        selectionBar.addView(shareBtn)
        selectionBar.addView(deleteBtn)
        selectionBar.addView(cancelBtn)
        root.addView(selectionBar)

        val scroll = ScrollView(this)
        mainLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 16, 16, 16) }
        mainLayout.addView(listLayout)
        scroll.addView(mainLayout)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val playerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFF222222.toInt())
            gravity = Gravity.CENTER_VERTICAL
        }
        playerTitle = TextView(this).apply {
            text = "No song playing"
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val prevBtn = Button(this).apply { text = "<<" }
        playBtn = Button(this).apply { text = "Play" }
        val nextBtn = Button(this).apply { text = ">>" }
        prevBtn.setOnClickListener { playPrev() }
        playBtn.setOnClickListener { togglePlay() }
        nextBtn.setOnClickListener { playNext() }
        playerBar.addView(playerTitle)
        playerBar.addView(prevBtn)
        playerBar.addView(playBtn)
        playerBar.addView(nextBtn)
        root.addView(playerBar)
        setContentView(root)
        checkPermission()
    }

    private fun checkPermission() {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(perm), 100)
        } else { loadSongs(); showHome() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) { loadSongs(); showHome() }
    }

    private fun loadSongs() {
        allSongs.clear()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED)
        val sort = MediaStore.Audio.Media.DATE_ADDED + " DESC"
        val cursor = contentResolver.query(uri, projection, null, null, sort)
        cursor?.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val dataCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                val title = it.getString(titleCol) ?: "Unknown"
                val artist = it.getString(artistCol) ?: "Unknown"
                val path = it.getString(dataCol) ?: ""
                val date = it.getLong(dateCol)
                if (File(path).exists()) {
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    allSongs.add(Song(id, title, artist, path, contentUri, date))
                }
            }
        }
    }

    private fun loadPlaylists() {
        val prefs = getSharedPreferences("BEFOOG", MODE_PRIVATE)
        for (name in playlistNames) {
            val saved = prefs.getStringSet(name, null)
            playlists[name] = if (saved != null) saved.toMutableList() else mutableListOf()
        }
    }

    private fun savePlaylists() {
        val prefs = getSharedPreferences("BEFOOG", MODE_PRIVATE)
        val edit = prefs.edit()
        for ((name, list) in playlists) { edit.putStringSet(name, list.toSet()) }
        edit.apply()
    }

    private fun getFolderName(path: String): String {
        return try { File(path).parentFile?.name ?: "Other" } catch (e: Exception) { "Other" }
    }

    private fun showHome() {
        currentFolder = "HOME"
        currentPlaylistName = null
        currentFolderPath = null
        titleText.text = "BEFOOG MUSIC - HOME"
        listLayout.removeAllViews()
        addHeader("Your Playlists - Tap to Open")
        for (name in playlistNames) {
            val count = playlists[name]?.size ?: 0
            val card = makeCard(name + " - " + count + " songs")
            card.setOnClickListener { showSongs(name, name, null) }
            listLayout.addView(card)
        }
        addHeader("Quick Actions")
        val allCard = makeCard("ALL SONGS - LATEST FIRST - " + allSongs.size + " songs")
        allCard.setOnClickListener { showSongs("ALL SONGS", null, null) }
        listLayout.addView(allCard)
        val folderCard = makeCard("FOLDERS - Download, WhatsApp, Audio, etc")
        folderCard.setOnClickListener { showFolders() }
        listLayout.addView(folderCard)
    }

    private fun showFolders() {
        currentFolder = "FOLDERS"
        currentPlaylistName = null
        currentFolderPath = null
        titleText.text = "FOLDERS"
        listLayout.removeAllViews()
        addHeader("All Folders for phone")
        val map = mutableMapOf<String, Int>()
        for (s in allSongs) {
            val f = getFolderName(s.path)
            map[f] = (map[f] ?: 0) + 1
        }
        if (map.isEmpty()) {
            val tv = TextView(this).apply { text = "No folders found"; setTextColor(0xFFFFFFFF.toInt()) }
            listLayout.addView(tv)
            return
        }
        val sorted = map.keys.sorted()
        for (folder in sorted) {
            val count = map[folder] ?: 0
            val card = makeCard("Folder: " + folder + " - " + count + " songs")
            card.setOnClickListener { showSongs("FOLDER:" + folder, null, folder) }
            listLayout.addView(card)
        }
    }

    private fun addHeader(text: String) {
        val tv = TextView(this).apply { this.text = text; textSize = 18f; setTextColor(0xFFFFFFFF.toInt()); setPadding(8, 24, 8, 12) }
        listLayout.addView(tv)
    }

    private fun makeCard(text: String): TextView {
        return TextView(this).apply {
            this.text = text; textSize = 17f; setTextColor(0xFF000000.toInt()); setBackgroundColor(0xFFFFFFFF.toInt()); setPadding(24, 28, 24, 28)
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            params.setMargins(0, 8, 0, 8); layoutParams = params
        }
    }

    private fun refreshCurrent() {
        if (currentFolder == "HOME") showHome()
        else if (currentFolder == "FOLDERS") showFolders()
        else showSongs(currentFolder, currentPlaylistName, currentFolderPath)
    }

    private fun showSongs(folder: String, playlistName: String?, folderName: String?) {
        currentFolder = folder
        currentPlaylistName = playlistName
        currentFolderPath = folderName
        var listToShow: List<Song> = allSongs
        if (playlistName != null) {
            val paths = playlists[playlistName] ?: emptyList()
            listToShow = allSongs.filter { paths.contains(it.path) }
            titleText.text = playlistName + " - " + listToShow.size + " songs"
        } else if (folderName != null) {
            listToShow = allSongs.filter { getFolderName(it.path) == folderName }
            titleText.text = "Folder: " + folderName + " - " + listToShow.size + " songs"
        } else {
            titleText.text = "ALL SONGS - LATEST FIRST - " + allSongs.size + " songs"
        }
        currentList.clear(); currentList.addAll(listToShow)
        listLayout.removeAllViews()
        if (listToShow.isEmpty()) {
            val empty = TextView(this).apply { text = "No songs here yet."; setTextColor(0xFFFFFFFF.toInt()); textSize = 16f }
            listLayout.addView(empty); return
        }
        for (song in listToShow) {
            val row = makeSongRow(song)
            listLayout.addView(row)
        }
        updateSelectionBar()
    }

    private fun makeSongRow(song: Song): LinearLayout {
        val isSelected = selectedPaths.contains(song.path)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 20, 16, 20)
            gravity = Gravity.CENTER_VERTICAL
            if (isSelected) setBackgroundColor(0xFFFFE082.toInt()) else setBackgroundColor(0xFF222222.toInt())
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            params.setMargins(0, 6, 0, 6); layoutParams = params
        }
        val check = TextView(this).apply {
            text = if (isSelected) "[X]" else "[ ]"; textSize = 20f; setTextColor(0xFFFFC107.toInt()); setPadding(0, 0, 16, 0)
            visibility = if (isSelectionMode) View.VISIBLE else View.GONE
        }
        val info = TextView(this).apply {
            text = song.title + "\n" + song.artist; textSize = 16f; setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(check); row.addView(info)
        row.setOnClickListener {
            if (isSelectionMode) toggleSelect(song) else playSong(song)
        }
        row.setOnLongClickListener {
            if (!isSelectionMode) {
                isSelectionMode = true; selectedPaths.clear(); selectedPaths.add(song.path)
                Toast.makeText(this, "Select Mode ON - Tap to select more", Toast.LENGTH_SHORT).show()
                refreshCurrent()
            } else toggleSelect(song)
            true
        }
        return row
    }

    private fun toggleSelect(song: Song) {
        if (selectedPaths.contains(song.path)) selectedPaths.remove(song.path) else selectedPaths.add(song.path)
        if (selectedPaths.isEmpty()) exitSelectionMode()
        refreshCurrent()
    }

    private fun exitSelectionMode() { isSelectionMode = false; selectedPaths.clear(); selectionBar.visibility = View.GONE }
    private fun updateSelectionBar() {
        if (isSelectionMode) { selectionBar.visibility = View.VISIBLE; selectionInfo.text = selectedPaths.size.toString() + " Selected" }
        else selectionBar.visibility = View.GONE
    }

    private fun selectAllCurrent() {
        if (!isSelectionMode) isSelectionMode = true
        selectedPaths.clear()
        for (s in currentList) selectedPaths.add(s.path)
        Toast.makeText(this, "All Selected: " + selectedPaths.size, Toast.LENGTH_SHORT).show()
        refreshCurrent()
    }

    private fun showAddToPlaylistDialog() {
        if (selectedPaths.isEmpty()) { Toast.makeText(this, "Select songs first", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this)
            .setTitle("Add " + selectedPaths.size + " songs to...")
            .setItems(playlistNames.toTypedArray()) { _, which ->
                val target = playlistNames[which]
                val list = playlists[target]!!
                var added = 0
                for (p in selectedPaths) { if (!list.contains(p)) { list.add(p); added++ } }
                savePlaylists()
                Toast.makeText(this, "Added " + added + " songs to " + target, Toast.LENGTH_SHORT).show()
                exitSelectionMode(); refreshCurrent()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun shareSelected() {
        if (selectedPaths.isEmpty()) return
        val uris = ArrayList<Uri>()
        for (song in allSongs) { if (selectedPaths.contains(song.path)) uris.add(song.uri) }
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { type = "audio/*"; putExtra(Intent.EXTRA_STREAM, uris[0]) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "audio/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(Intent.createChooser(intent, "Share Songs")) } catch (e: Exception) { Toast.makeText(this, "Cannot share: " + e.message, Toast.LENGTH_SHORT).show() }
    }

    private fun deleteSelected() {
        if (currentPlaylistName == null) { Toast.makeText(this, "Delete only works inside a Playlist.", Toast.LENGTH_LONG).show(); return }
        if (selectedPaths.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Delete " + selectedPaths.size + " songs from " + currentPlaylistName + "?")
            .setMessage("E go remove them from this Playlist only, not from phone.")
            .setPositiveButton("Delete") { _, _ ->
                val list = playlists[currentPlaylistName]!!
                list.removeAll(selectedPaths); savePlaylists()
                Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                exitSelectionMode(); refreshCurrent()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun playSong(song: Song) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply { setDataSource(this@MainActivity, song.uri); prepare(); start() }
            val idx = currentList.indexOfFirst { it.path == song.path }
            if (idx >= 0) currentIndex = idx
            isPlaying = true
            playerTitle.text = song.title + " - " + song.artist
            playBtn.text = "Pause"
            mediaPlayer?.setOnCompletionListener { playNext() }
        } catch (e: Exception) { Toast.makeText(this, "Cannot play: " + e.message, Toast.LENGTH_SHORT).show() }
    }

    private fun togglePlay() {
        if (mediaPlayer == null) return
        if (isPlaying) { mediaPlayer?.pause(); isPlaying = false; playBtn.text = "Play" }
        else { mediaPlayer?.start(); isPlaying = true; playBtn.text = "Pause" }
    }

    private fun playNext() {
        if (currentList.isEmpty()) return
        currentIndex = (currentIndex + 1) % currentList.size
        playSong(currentList[currentIndex])
    }

    private fun playPrev() {
        if (currentList.isEmpty()) return
        currentIndex = if (currentIndex - 1 < 0) currentList.size - 1 else currentIndex - 1
        playSong(currentList[currentIndex])
    }

    override fun onDestroy() { super.onDestroy(); mediaPlayer?.release() }
}
