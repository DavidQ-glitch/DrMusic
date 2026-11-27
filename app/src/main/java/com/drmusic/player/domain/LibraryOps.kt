package com.drmusic.player.domain

import java.text.Normalizer

/** Operaciones puras sobre la biblioteca (testeables sin Android). */
object LibraryOps {

    private val diacritics = "\\p{Mn}+".toRegex()

    /** Minúsculas y sin tildes, para búsqueda y orden. */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(diacritics, "").lowercase()

    fun sort(songs: List<Song>, sort: SongSort, descending: Boolean): List<Song> {
        val comparator: Comparator<Song> = when (sort) {
            SongSort.TITLE -> compareBy { normalize(it.title) }
            SongSort.ARTIST -> compareBy<Song> { normalize(it.artist) }.thenBy { normalize(it.album) }.thenBy { it.track }
            SongSort.DATE_ADDED -> compareBy { it.dateAddedSec }
            SongSort.DURATION -> compareBy { it.durationMs }
        }
        return songs.sortedWith(if (descending) comparator.reversed() else comparator)
    }

    /** Aplica carpetas excluidas y duración mínima. */
    fun filter(songs: List<Song>, excludedFolders: Set<String>, minDurationSec: Int): List<Song> {
        val minMs = minDurationSec * 1000L
        val excluded = excludedFolders.map { it.trimEnd('/') + "/" }
        return songs.filter { s ->
            s.durationMs >= minMs && excluded.none { (s.folder.trimEnd('/') + "/").startsWith(it) }
        }
    }

    fun search(songs: List<Song>, query: String): List<Song> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return songs
        val terms = q.split(' ').filter { it.isNotBlank() }
        return songs.filter { s ->
            val hay = normalize("${s.title} ${s.artist} ${s.album}")
            terms.all { hay.contains(it) }
        }
    }

    fun albums(songs: List<Song>): List<Album> =
        songs.groupBy { it.albumId }.map { (id, list) ->
            val sorted = list.sortedWith(compareBy({ it.track }, { normalize(it.title) }))
            Album(id, sorted.first().album, sorted.first().artist, sorted.maxOf { it.year }, sorted)
        }.sortedBy { normalize(it.title) }

    fun artists(songs: List<Song>): List<Artist> =
        songs.groupBy { it.artist }.map { (name, list) -> Artist(name, sort(list, SongSort.ARTIST, false)) }
            .sortedBy { normalize(it.name) }

    fun folders(songs: List<Song>): List<Folder> =
        songs.groupBy { it.folder }.map { (path, list) -> Folder(path, sort(list, SongSort.TITLE, false)) }
            .sortedBy { normalize(it.name) }

    fun genres(songs: List<Song>): List<Genre> =
        songs.groupBy { it.genre }.map { (name, list) -> Genre(name, sort(list, SongSort.TITLE, false)) }
            .sortedBy { normalize(it.name) }
}
