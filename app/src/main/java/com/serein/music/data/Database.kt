package com.serein.music.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val uri: String,
    val source: String,
    val pageUrl: String = "",
    val license: String = "",
    val licenseUrl: String = "",
    val attribution: String = "",
    val canDownload: Boolean = false,
    val localPath: String? = null,
    val favorite: Boolean = false,
    val lastPlayed: Long = 0L
)
@Entity(tableName = "playlists") data class Playlist(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)
@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"], foreignKeys = [ForeignKey(entity = Playlist::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = Track::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE)], indices = [Index("trackId")])
data class PlaylistTrack(val playlistId: Long, val trackId: String, val addedAt: Long = System.currentTimeMillis())
@Entity(tableName = "downloads") data class DownloadRecord(@PrimaryKey val trackId: String, val status: String, val progress: Int = 0, val error: String = "")

@Dao interface MusicDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE") fun tracks(): Flow<List<Track>>
    @Query("SELECT * FROM tracks WHERE id=:id") suspend fun track(id: String): Track?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(track: Track): Long
    @Query("UPDATE tracks SET title=:title, artist=:artist, uri=:uri, pageUrl=:pageUrl, license=:license, licenseUrl=:licenseUrl, attribution=:attribution, canDownload=:canDownload WHERE id=:id")
    suspend fun updateMetadata(id: String, title: String, artist: String, uri: String, pageUrl: String, license: String, licenseUrl: String, attribution: String, canDownload: Boolean)
    @Transaction suspend fun saveTrack(t: Track) {
        if (insert(t) == -1L) updateMetadata(t.id,t.title,t.artist,t.uri,t.pageUrl,t.license,t.licenseUrl,t.attribution,t.canDownload)
    }
    @Query("UPDATE tracks SET favorite=:favorite WHERE id=:id") suspend fun favorite(id: String, favorite: Boolean)
    @Query("UPDATE tracks SET lastPlayed=:at WHERE id=:id") suspend fun markPlayed(id: String, at: Long)
    @Query("UPDATE tracks SET localPath=:path WHERE id=:id") suspend fun localPath(id: String, path: String?)
    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE") fun playlists(): Flow<List<Playlist>>
    @Insert suspend fun addPlaylist(p: Playlist): Long
    @Delete suspend fun deletePlaylist(p: Playlist)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addToPlaylist(p: PlaylistTrack)
    @Query("SELECT tracks.* FROM tracks INNER JOIN playlist_tracks ON tracks.id=playlist_tracks.trackId WHERE playlist_tracks.playlistId=:id ORDER BY playlist_tracks.addedAt") fun playlistTracks(id: Long): Flow<List<Track>>
    @Query("DELETE FROM playlist_tracks WHERE playlistId=:playlistId AND trackId=:trackId") suspend fun removeFromPlaylist(playlistId: Long, trackId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun download(record: DownloadRecord)
    @Query("SELECT * FROM downloads") fun downloads(): Flow<List<DownloadRecord>>
    @Query("DELETE FROM downloads WHERE trackId=:id") suspend fun deleteDownload(id: String)
}
@Database(entities = [Track::class, Playlist::class, PlaylistTrack::class, DownloadRecord::class], version = 1, exportSchema = false)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun dao(): MusicDao
    companion object {
        @Volatile private var instance: MusicDatabase? = null
        fun get(context: Context): MusicDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, MusicDatabase::class.java, "serein.db").build().also { instance = it }
        }
    }
}
