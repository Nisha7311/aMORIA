package com.twoverse.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.twoverse.app.data.sync.Item
import com.twoverse.app.data.sync.ItemStore
import com.twoverse.app.data.sync.Op
import com.twoverse.app.data.sync.Upload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "snapshot")
data class SnapshotRow(@PrimaryKey val userId: String, val json: String, val savedAt: Long)

@Entity(tableName = "item", primaryKeys = ["space", "id"])
data class ItemRow(val space: String, val id: String, val json: String)

@Entity(tableName = "op")
data class OpRow(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val space: String,
    val opId: String,
    val json: String,
)

@Entity(tableName = "upload", primaryKeys = ["space", "fileId"])
data class UploadRow(val space: String, val fileId: String, val mime: String)

@Entity(tableName = "cursor")
data class CursorRow(@PrimaryKey val space: String, val rev: Long)

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM snapshot WHERE userId = :userId")
    suspend fun get(userId: String): SnapshotRow?

    @Query("SELECT * FROM snapshot ORDER BY savedAt DESC LIMIT 1")
    suspend fun latest(): SnapshotRow?

    @Upsert
    suspend fun put(row: SnapshotRow)

    @Query("DELETE FROM snapshot WHERE userId = :userId")
    suspend fun delete(userId: String)
}

@Dao
interface ContentDao {
    @Query("SELECT * FROM item WHERE space = :space")
    suspend fun items(space: String): List<ItemRow>

    @Upsert
    suspend fun putItems(rows: List<ItemRow>)

    @Query("SELECT rev FROM cursor WHERE space = :space")
    suspend fun cursor(space: String): Long?

    @Upsert
    suspend fun putCursor(row: CursorRow)

    @Query("SELECT * FROM op WHERE space = :space ORDER BY seq")
    suspend fun ops(space: String): List<OpRow>

    @Insert
    suspend fun addOp(row: OpRow)

    @Query("DELETE FROM op WHERE space = :space AND opId IN (:ids)")
    suspend fun removeOps(space: String, ids: List<String>)

    @Query("UPDATE op SET json = :json WHERE space = :space AND opId = :opId")
    suspend fun updateOp(space: String, opId: String, json: String)

    @Query("SELECT * FROM upload WHERE space = :space")
    suspend fun uploads(space: String): List<UploadRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addUpload(row: UploadRow)

    @Query("DELETE FROM upload WHERE space = :space AND fileId = :fileId")
    suspend fun removeUpload(space: String, fileId: String)

    @Query("DELETE FROM item WHERE space = :space")
    suspend fun wipeItems(space: String)

    @Query("DELETE FROM op WHERE space = :space")
    suspend fun wipeOps(space: String)

    @Query("DELETE FROM upload WHERE space = :space")
    suspend fun wipeUploads(space: String)

    @Query("DELETE FROM cursor WHERE space = :space")
    suspend fun wipeCursor(space: String)
}

@Database(
    entities = [SnapshotRow::class, ItemRow::class, OpRow::class, UploadRow::class, CursorRow::class],
    version = 2,
    exportSchema = false,
)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun snapshots(): SnapshotDao
    abstract fun content(): ContentDao

    companion object {
        /** Version 1 held only the snapshot; it is kept as is. */
        private val ADD_CONTENT = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `item` (`space` TEXT NOT NULL, `id` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`space`, `id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `op` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `space` TEXT NOT NULL, `opId` TEXT NOT NULL, `json` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `upload` (`space` TEXT NOT NULL, `fileId` TEXT NOT NULL, `mime` TEXT NOT NULL, PRIMARY KEY(`space`, `fileId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `cursor` (`space` TEXT NOT NULL, `rev` INTEGER NOT NULL, PRIMARY KEY(`space`))")
            }
        }

        fun open(context: Context): LocalDatabase =
            Room.databaseBuilder(context, LocalDatabase::class.java, "twoverse.db")
                .addMigrations(ADD_CONTENT)
                .build()
    }
}

private val json = Json { ignoreUnknownKeys = true }

class RoomSnapshotCache(database: LocalDatabase) : SnapshotCache {
    private val dao = database.snapshots()

    override suspend fun load(userId: String): Snapshot? = decode(dao.get(userId))

    override suspend fun latest(): Snapshot? = decode(dao.latest())

    override suspend fun save(snapshot: Snapshot) =
        dao.put(SnapshotRow(snapshot.userId, json.encodeToString(snapshot), System.currentTimeMillis()))

    override suspend fun delete(userId: String) = dao.delete(userId)

    private fun decode(row: SnapshotRow?): Snapshot? = row?.let {
        runCatching { json.decodeFromString<Snapshot>(it.json) }.getOrNull()
    }
}

class RoomItemStore(database: LocalDatabase) : ItemStore {
    private val dao = database.content()

    override suspend fun items(space: String) =
        dao.items(space).mapNotNull { runCatching { json.decodeFromString<Item>(it.json) }.getOrNull() }

    override suspend fun saveItems(space: String, items: List<Item>) =
        dao.putItems(items.map { ItemRow(space, it.id, json.encodeToString(it)) })

    override suspend fun cursor(space: String) = dao.cursor(space) ?: 0L

    override suspend fun setCursor(space: String, cursor: Long) = dao.putCursor(CursorRow(space, cursor))

    override suspend fun ops(space: String) = dao.ops(space).map { json.decodeFromString<Op>(it.json) }

    override suspend fun addOp(space: String, op: Op) =
        dao.addOp(OpRow(space = space, opId = op.opId, json = json.encodeToString(op)))

    override suspend fun removeOps(space: String, opIds: List<String>) {
        opIds.chunked(500).forEach { dao.removeOps(space, it) }
    }

    override suspend fun failOp(space: String, opId: String, error: String) {
        val op = ops(space).firstOrNull { it.opId == opId } ?: return
        dao.updateOp(space, opId, json.encodeToString(op.copy(error = error)))
    }

    override suspend fun uploads(space: String) = dao.uploads(space).map { Upload(it.fileId, it.mime) }

    override suspend fun addUpload(space: String, upload: Upload) =
        dao.addUpload(UploadRow(space, upload.fileId, upload.mime))

    override suspend fun removeUpload(space: String, fileId: String) = dao.removeUpload(space, fileId)

    override suspend fun wipe(space: String) {
        dao.wipeItems(space)
        dao.wipeOps(space)
        dao.wipeUploads(space)
        dao.wipeCursor(space)
    }
}
