package app.pauta.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import app.pauta.data.local.dao.AbsenceRecordDao
import app.pauta.data.local.dao.AcademicEventDao
import app.pauta.data.local.dao.AcademicTermDao
import app.pauta.data.local.dao.ClassScheduleDao
import app.pauta.data.local.dao.CourseOfferingDao
import app.pauta.data.local.dao.GradeUnitDao
import app.pauta.data.local.dao.IndicatorSnapshotDao
import app.pauta.data.local.entity.AbsenceRecordEntity
import app.pauta.data.local.entity.AcademicEventEntity
import app.pauta.data.local.entity.AcademicTermEntity
import app.pauta.data.local.entity.ClassScheduleEntity
import app.pauta.data.local.entity.CourseOfferingEntity
import app.pauta.data.local.entity.GradeUnitEntity
import app.pauta.data.local.entity.IndicatorSnapshotEntity

@Database(
    entities = [
        AcademicTermEntity::class,
        CourseOfferingEntity::class,
        GradeUnitEntity::class,
        ClassScheduleEntity::class,
        AbsenceRecordEntity::class,
        AcademicEventEntity::class,
        IndicatorSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PautaDatabase : RoomDatabase() {
    abstract fun termDao(): AcademicTermDao
    abstract fun courseDao(): CourseOfferingDao
    abstract fun gradeUnitDao(): GradeUnitDao
    abstract fun scheduleDao(): ClassScheduleDao
    abstract fun absenceDao(): AbsenceRecordDao
    abstract fun eventDao(): AcademicEventDao
    abstract fun indicatorDao(): IndicatorSnapshotDao

    companion object {
        const val NAME = "pauta.db"

        fun build(context: Context): PautaDatabase =
            Room.databaseBuilder(context.applicationContext, PautaDatabase::class.java, NAME)
                .build()
    }
}
