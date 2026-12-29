package digital.kete.cadro.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** A project as one document. [previous] is the document before the last edit: that is the undo. */
@Entity(tableName = "projects")
internal data class ProjectRow(@PrimaryKey val id: String, val updatedAt: Long, val document: String, val previous: String?)

@Entity(tableName = "templates")
internal data class TemplateRow(@PrimaryKey val id: String, val createdAt: Long, val document: String)

@Entity(tableName = "ideas")
internal data class IdeaRow(@PrimaryKey val id: String, val createdAt: Long, val text: String)

@Entity(tableName = "brands")
internal data class BrandRow(@PrimaryKey val id: String, val createdAt: Long, val document: String)

@Dao
internal interface Documents {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun projects(): Flow<List<ProjectRow>>
    @Query("SELECT * FROM projects") suspend fun allProjects(): List<ProjectRow>
    @Query("SELECT * FROM projects WHERE id = :id") fun project(id: String): Flow<ProjectRow?>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun read(id: String): ProjectRow?
    @Upsert suspend fun put(row: ProjectRow)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun drop(id: String)
    @Query("SELECT * FROM templates ORDER BY createdAt DESC") fun templates(): Flow<List<TemplateRow>>
    @Query("SELECT * FROM templates") suspend fun allTemplates(): List<TemplateRow>
    @Upsert suspend fun put(row: TemplateRow)
    @Query("DELETE FROM templates WHERE id = :id") suspend fun dropTemplate(id: String)
    @Query("SELECT * FROM ideas ORDER BY createdAt DESC") fun ideas(): Flow<List<IdeaRow>>
    @Upsert suspend fun put(row: IdeaRow)
    @Query("DELETE FROM ideas WHERE id = :id") suspend fun dropIdea(id: String)
    @Query("SELECT * FROM brands ORDER BY createdAt DESC") fun brands(): Flow<List<BrandRow>>
    @Query("SELECT * FROM brands") suspend fun allBrands(): List<BrandRow>
    @Query("SELECT * FROM brands WHERE id = :id") suspend fun brand(id: String): BrandRow?
    @Upsert suspend fun put(row: BrandRow)
    @Query("DELETE FROM brands WHERE id = :id") suspend fun dropBrand(id: String)
}

@Database(entities = [ProjectRow::class, TemplateRow::class, IdeaRow::class, BrandRow::class], version = 3)
internal abstract class CadroDatabase : RoomDatabase() {
    abstract fun documents(): Documents
}

/** Ideas came with the second version. */
internal val IDEAS = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("CREATE TABLE IF NOT EXISTS `ideas` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`id`))")
}

/** Brands came with the third version. */
internal val BRANDS = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("CREATE TABLE IF NOT EXISTS `brands` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `document` TEXT NOT NULL, PRIMARY KEY(`id`))")
}
