package pt.aguiarvieira.tromba.core.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Installed apps update from any version, and must not lose their accounts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun create(name: String, version: Int) {
        val schema = File("schemas/${TrombaDatabase::class.java.name}/$version.json").readText()
        val database = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val connection = AndroidSQLiteDriver().open(file.path)
        database.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
            val table = entity.getValue("tableName").jsonPrimitive.content
            val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            (listOf(entity) + indices).forEach {
                connection.execSQL(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
        database.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
        connection.execSQL("INSERT INTO account VALUES ('k', '@me', 'Me', NULL, '1', x'00', '{}', 1)")
        connection.execSQL("PRAGMA user_version = $version")
        connection.close()
    }

    @Test
    fun `version 1 keeps its accounts and gains drafts`() = runBlocking {
        create("old.db", version = 1)
        val database = Room.databaseBuilder<TrombaDatabase>(context, "old.db")
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        assertEquals(listOf("Me"), database.accounts().all().first().map { it.displayName })
        database.drafts().save("d", "k", "{}", 0)
        assertEquals("{}", database.drafts().content("d"))
        database.close()
    }

    @Test
    fun `version 2 keeps its accounts and gains notification state`() = runBlocking {
        create("older.db", version = 2)
        val database = Room.databaseBuilder<TrombaDatabase>(context, "older.db")
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        assertEquals(listOf("Me"), database.accounts().all().first().map { it.displayName })
        database.delivery().saveAnnounced("k", "[]")
        assertEquals("[]", database.delivery().announced("k"))
        database.delivery().savePushed("k")
        assertEquals(listOf("k"), database.delivery().pushed().first())
        database.close()
    }
}
