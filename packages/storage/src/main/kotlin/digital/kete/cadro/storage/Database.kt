package digital.kete.cadro.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A project as one document. [previous] is the document before the last edit: that is the undo. */
@Entity(tableName = "projects")
internal data class ProjectRow(@PrimaryKey val id: String, val updatedAt: Long, val document: String, val previous: String?)

@Entity(tableName = "templates")
internal data class TemplateRow(@PrimaryKey val id: String, val createdAt: Long, val document: String)

@Dao
internal interface Documents {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun projects(): Flow<List<ProjectRow>>
    @Query("SELECT * FROM projects") suspend fun allProjects(): List<ProjectRow>
    @Query("SELECT * FROM projects WHERE id = :id") fun project(id: String): Flow<ProjectRow?>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun read(id: String): ProjectRow?
    @Upsert suspend fun put(row: ProjectRow)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun drop(id: String)
    @Query("SELECT * FROM templates ORDER BY createdAt DESC") fun templates(): Flow<List<TemplateRow>>
    @Upsert suspend fun put(row: TemplateRow)
    @Query("DELETE FROM templates WHERE id = :id") suspend fun dropTemplate(id: String)
}

@Database(entities = [ProjectRow::class, TemplateRow::class], version = 1)
internal abstract class CadroDatabase : RoomDatabase() {
    abstract fun documents(): Documents
}
