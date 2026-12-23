package pt.aguiarvieira.tromba.core.data

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "account")
internal class AccountRow(
    @PrimaryKey val key: String,
    val handle: String,
    val displayName: String,
    val avatarUrl: String?,
    val profileId: String,
    /** The credentials as JSON, encrypted by [SecretBox]. */
    val credentials: ByteArray,
    val capabilities: String,
    /** The account with the highest value is the active one. */
    val lastActive: Long
)

/** The sign-in waiting for the browser to come back. Persisted because Android may kill the app meanwhile. */
@Entity(tableName = "pending_login")
internal class PendingLoginRow(@PrimaryKey val id: Int, val payload: ByteArray)

/** @property entry a [TimelineEntry] as JSON. */
@Entity(
    tableName = "home_entry",
    primaryKeys = ["accountKey", "position"],
    foreignKeys = [
        ForeignKey(
            entity = AccountRow::class,
            parentColumns = ["key"],
            childColumns = ["accountKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal class HomeEntryRow(val accountKey: String, val position: Int, val entry: String)

@Entity(
    tableName = "read_position",
    foreignKeys = [
        ForeignKey(
            entity = AccountRow::class,
            parentColumns = ["key"],
            childColumns = ["accountKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal class ReadPositionRow(@PrimaryKey val accountKey: String, val entryKey: String, val offset: Int)

@Dao
internal interface AccountDao {
    @Query("SELECT * FROM account ORDER BY lastActive DESC")
    fun all(): Flow<List<AccountRow>>

    @Upsert
    suspend fun save(account: AccountRow)

    @Query("UPDATE account SET lastActive = (SELECT MAX(lastActive) FROM account) + 1 WHERE `key` = :key")
    suspend fun activate(key: String)

    @Query("SELECT COALESCE(MAX(lastActive), 0) FROM account")
    suspend fun newestActivation(): Long

    @Query(
        "UPDATE account SET displayName = :displayName, avatarUrl = :avatarUrl, capabilities = :capabilities " +
            "WHERE `key` = :key"
    )
    suspend fun update(key: String, displayName: String, avatarUrl: String?, capabilities: String)

    @Query("DELETE FROM account WHERE `key` = :key")
    suspend fun delete(key: String)

    @Upsert
    suspend fun savePending(login: PendingLoginRow)

    @Query("SELECT * FROM pending_login WHERE id = 0")
    suspend fun pending(): PendingLoginRow?

    @Query("DELETE FROM pending_login")
    suspend fun clearPending()
}

@Dao
internal interface HomeDao {
    @Query("SELECT entry FROM home_entry WHERE accountKey = :accountKey ORDER BY position")
    suspend fun entries(accountKey: String): List<String>

    @Query("DELETE FROM home_entry WHERE accountKey = :accountKey")
    suspend fun clear(accountKey: String)

    @Insert
    suspend fun insert(entries: List<HomeEntryRow>)

    @Transaction
    suspend fun replace(accountKey: String, entries: List<HomeEntryRow>) {
        clear(accountKey)
        insert(entries)
    }

    @Query("SELECT * FROM read_position WHERE accountKey = :accountKey")
    suspend fun position(accountKey: String): ReadPositionRow?

    @Upsert
    suspend fun savePosition(position: ReadPositionRow)
}

@Database(
    entities = [AccountRow::class, PendingLoginRow::class, HomeEntryRow::class, ReadPositionRow::class],
    version = 1
)
internal abstract class TrombaDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao

    abstract fun home(): HomeDao
}
