package app.pauta.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.pauta.data.local.dao.AbsenceRecordDao
import app.pauta.data.local.dao.AcademicEventDao
import app.pauta.data.local.dao.AcademicTermDao
import app.pauta.data.local.dao.ClassScheduleDao
import app.pauta.data.local.dao.ClassSessionOverrideDao
import app.pauta.data.local.dao.CourseOfferingDao
import app.pauta.data.local.dao.GradeUnitDao
import app.pauta.data.local.dao.IndicatorSnapshotDao
import app.pauta.data.local.dao.InstitutionalCalendarDao
import app.pauta.data.local.entity.AbsenceRecordEntity
import app.pauta.data.local.entity.AcademicEventEntity
import app.pauta.data.local.entity.AcademicTermEntity
import app.pauta.data.local.entity.ClassScheduleEntity
import app.pauta.data.local.entity.ClassSessionOverrideEntity
import app.pauta.data.local.entity.CourseOfferingEntity
import app.pauta.data.local.entity.GradeUnitEntity
import app.pauta.data.local.entity.IndicatorSnapshotEntity
import app.pauta.data.local.entity.InstitutionalCalendarMetaEntity
import app.pauta.data.local.entity.InstitutionalEventEntity

@Database(
    entities = [
        AcademicTermEntity::class,
        CourseOfferingEntity::class,
        GradeUnitEntity::class,
        ClassScheduleEntity::class,
        ClassSessionOverrideEntity::class,
        AbsenceRecordEntity::class,
        AcademicEventEntity::class,
        IndicatorSnapshotEntity::class,
        InstitutionalCalendarMetaEntity::class,
        InstitutionalEventEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PautaDatabase : RoomDatabase() {
    abstract fun termDao(): AcademicTermDao
    abstract fun courseDao(): CourseOfferingDao
    abstract fun gradeUnitDao(): GradeUnitDao
    abstract fun scheduleDao(): ClassScheduleDao
    abstract fun classOverrideDao(): ClassSessionOverrideDao
    abstract fun absenceDao(): AbsenceRecordDao
    abstract fun eventDao(): AcademicEventDao
    abstract fun indicatorDao(): IndicatorSnapshotDao
    abstract fun institutionalCalendarDao(): InstitutionalCalendarDao

    companion object {
        const val NAME = "pauta.db"

        /**
         * Migração não destrutiva v1 → v2 (Fase 02):
         * - Adiciona suporte a séries recorrentes e exceções em `academic_events`.
         * - Cria tabelas locais do catálogo oficial do calendário institucional da UFRN.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE academic_events ADD COLUMN recurrence_group_id TEXT")
                db.execSQL("ALTER TABLE academic_events ADD COLUMN recurrence_days_mask TEXT")
                db.execSQL("ALTER TABLE academic_events ADD COLUMN recurrence_until TEXT")
                db.execSQL("ALTER TABLE academic_events ADD COLUMN is_recurrence_exception INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_academic_events_recurrence_group_id ON academic_events (recurrence_group_id)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS institutional_calendar_meta (
                        id INTEGER NOT NULL PRIMARY KEY,
                        calendar_version TEXT NOT NULL,
                        source_title TEXT NOT NULL,
                        source_resolution TEXT NOT NULL,
                        source_publication TEXT NOT NULL,
                        reference_period TEXT NOT NULL,
                        campus TEXT NOT NULL,
                        verified_at TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS institutional_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        calendar_version TEXT NOT NULL,
                        term_code TEXT,
                        category TEXT NOT NULL,
                        title TEXT NOT NULL,
                        start_date TEXT NOT NULL,
                        end_date TEXT,
                        campus TEXT,
                        suspends_classes INTEGER NOT NULL,
                        description TEXT
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_institutional_events_start_date ON institutional_events (start_date)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_institutional_events_term_code ON institutional_events (term_code)",
                )
            }
        }

        /**
         * Migração não destrutiva v2 → v3 (Fase 02.1):
         * - Adiciona `class_session_overrides` para cancelamentos, alterações, remarcações e reposições pontuais.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS class_session_overrides (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        course_id INTEGER NOT NULL,
                        schedule_id INTEGER,
                        type TEXT NOT NULL,
                        original_date TEXT,
                        new_date TEXT,
                        start_time TEXT,
                        end_time TEXT,
                        location TEXT,
                        note TEXT,
                        origin TEXT NOT NULL,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL,
                        FOREIGN KEY(course_id) REFERENCES course_offerings(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(schedule_id) REFERENCES class_schedules(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_class_session_overrides_course_id ON class_session_overrides (course_id)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_class_session_overrides_schedule_id ON class_session_overrides (schedule_id)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_class_session_overrides_original_date ON class_session_overrides (original_date)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_class_session_overrides_new_date ON class_session_overrides (new_date)",
                )
            }
        }

        fun build(context: Context): PautaDatabase =
            Room.databaseBuilder(context.applicationContext, PautaDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
