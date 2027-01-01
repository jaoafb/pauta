package app.pauta.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.pauta.data.local.entity.AbsenceRecordEntity
import app.pauta.data.local.entity.AcademicEventEntity
import app.pauta.data.local.entity.AcademicTermEntity
import app.pauta.data.local.entity.ClassScheduleEntity
import app.pauta.data.local.entity.ClassSessionOverrideEntity
import app.pauta.data.local.entity.CourseOfferingEntity
import java.time.LocalDate
import app.pauta.data.local.entity.GradeUnitEntity
import app.pauta.data.local.entity.IndicatorSnapshotEntity
import app.pauta.data.local.entity.InstitutionalCalendarMetaEntity
import app.pauta.data.local.entity.InstitutionalEventEntity
import app.pauta.domain.model.UfrnCampus
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicTermDao {
    @Query("SELECT * FROM academic_terms ORDER BY code DESC")
    fun observeAll(): Flow<List<AcademicTermEntity>>

    @Query("SELECT * FROM academic_terms ORDER BY code DESC")
    suspend fun getAll(): List<AcademicTermEntity>

    @Query("SELECT * FROM academic_terms WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): AcademicTermEntity?

    @Query("SELECT * FROM academic_terms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AcademicTermEntity?

    @Query("SELECT COUNT(*) FROM academic_terms")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AcademicTermEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AcademicTermEntity>)

    @Update
    suspend fun update(entity: AcademicTermEntity)

    @Query("DELETE FROM academic_terms")
    suspend fun deleteAll()
}

@Dao
interface CourseOfferingDao {
    @Query("SELECT * FROM course_offerings ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CourseOfferingEntity>>

    @Query("SELECT * FROM course_offerings ORDER BY id ASC")
    suspend fun getAll(): List<CourseOfferingEntity>

    @Query("SELECT * FROM course_offerings WHERE id = :courseId LIMIT 1")
    fun observeById(courseId: Long): Flow<CourseOfferingEntity?>

    @Query("SELECT * FROM course_offerings WHERE id = :courseId LIMIT 1")
    suspend fun getById(courseId: Long): CourseOfferingEntity?

    @Query("SELECT * FROM course_offerings WHERE term_id = :termId ORDER BY name COLLATE NOCASE ASC")
    suspend fun getByTerm(termId: Long): List<CourseOfferingEntity>

    @Query("SELECT COUNT(*) FROM course_offerings")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CourseOfferingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<CourseOfferingEntity>)

    @Update
    suspend fun update(entity: CourseOfferingEntity)

    @Query("DELETE FROM course_offerings WHERE id = :courseId")
    suspend fun deleteById(courseId: Long)

    @Query("DELETE FROM course_offerings")
    suspend fun deleteAll()
}

@Dao
interface GradeUnitDao {
    @Query("SELECT * FROM grade_units WHERE course_id = :courseId ORDER BY unit_number ASC")
    fun observeForCourse(courseId: Long): Flow<List<GradeUnitEntity>>

    @Query("SELECT * FROM grade_units ORDER BY course_id ASC, unit_number ASC")
    fun observeAll(): Flow<List<GradeUnitEntity>>

    @Query("SELECT * FROM grade_units ORDER BY id ASC")
    suspend fun getAll(): List<GradeUnitEntity>

    @Query("SELECT * FROM grade_units WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GradeUnitEntity?

    @Query("SELECT COUNT(*) FROM grade_units")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<GradeUnitEntity>)

    @Update
    suspend fun update(entity: GradeUnitEntity)

    @Query("DELETE FROM grade_units")
    suspend fun deleteAll()
}

@Dao
interface ClassScheduleDao {
    @Query("SELECT * FROM class_schedules WHERE course_id = :courseId ORDER BY day_of_week ASC, start_time ASC")
    fun observeForCourse(courseId: Long): Flow<List<ClassScheduleEntity>>

    @Query("SELECT * FROM class_schedules ORDER BY day_of_week ASC, start_time ASC")
    fun observeAll(): Flow<List<ClassScheduleEntity>>

    @Query("SELECT * FROM class_schedules WHERE course_id = :courseId ORDER BY day_of_week ASC, start_time ASC")
    suspend fun getForCourse(courseId: Long): List<ClassScheduleEntity>

    @Query("SELECT * FROM class_schedules ORDER BY id ASC")
    suspend fun getAll(): List<ClassScheduleEntity>

    @Query("SELECT COUNT(*) FROM class_schedules")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ClassScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ClassScheduleEntity>)

    @Query("DELETE FROM class_schedules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM class_schedules")
    suspend fun deleteAll()
}

@Dao
interface ClassSessionOverrideDao {
    @Query("SELECT * FROM class_session_overrides ORDER BY COALESCE(new_date, original_date) ASC, start_time ASC, id ASC")
    fun observeAll(): Flow<List<ClassSessionOverrideEntity>>

    @Query("SELECT * FROM class_session_overrides ORDER BY id ASC")
    suspend fun getAll(): List<ClassSessionOverrideEntity>

    @Query("SELECT * FROM class_session_overrides WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ClassSessionOverrideEntity?

    @Query("SELECT * FROM class_session_overrides WHERE schedule_id = :scheduleId AND original_date = :originalDate LIMIT 1")
    suspend fun getByScheduleAndOriginalDate(scheduleId: Long, originalDate: LocalDate): ClassSessionOverrideEntity?

    @Query("SELECT COUNT(*) FROM class_session_overrides")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ClassSessionOverrideEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ClassSessionOverrideEntity>)

    @Update
    suspend fun update(entity: ClassSessionOverrideEntity)

    @Query("DELETE FROM class_session_overrides WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM class_session_overrides")
    suspend fun deleteAll()
}

@Dao
interface AbsenceRecordDao {
    @Query("SELECT * FROM absence_records WHERE course_id = :courseId ORDER BY date DESC, id DESC")
    fun observeForCourse(courseId: Long): Flow<List<AbsenceRecordEntity>>

    @Query("SELECT * FROM absence_records ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<AbsenceRecordEntity>>

    @Query("SELECT * FROM absence_records ORDER BY id ASC")
    suspend fun getAll(): List<AbsenceRecordEntity>

    @Query("SELECT * FROM absence_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AbsenceRecordEntity?

    @Query("SELECT COUNT(*) FROM absence_records")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AbsenceRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AbsenceRecordEntity>)

    @Update
    suspend fun update(entity: AbsenceRecordEntity)

    @Query("DELETE FROM absence_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM absence_records")
    suspend fun deleteAll()
}

@Dao
interface AcademicEventDao {
    @Query("SELECT * FROM academic_events WHERE course_id = :courseId ORDER BY date ASC, start_time ASC")
    fun observeForCourse(courseId: Long): Flow<List<AcademicEventEntity>>

    @Query("SELECT * FROM academic_events ORDER BY date ASC, start_time ASC")
    fun observeAll(): Flow<List<AcademicEventEntity>>

    @Query("SELECT * FROM academic_events ORDER BY id ASC")
    suspend fun getAll(): List<AcademicEventEntity>

    @Query("SELECT * FROM academic_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AcademicEventEntity?

    @Query("SELECT * FROM academic_events WHERE recurrence_group_id = :groupId ORDER BY date ASC, start_time ASC, id ASC")
    suspend fun getByRecurrenceGroup(groupId: String): List<AcademicEventEntity>

    @Query("DELETE FROM academic_events WHERE recurrence_group_id = :groupId")
    suspend fun deleteByRecurrenceGroup(groupId: String)

    @Query("SELECT COUNT(*) FROM academic_events")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AcademicEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AcademicEventEntity>)

    @Update
    suspend fun update(entity: AcademicEventEntity)

    @Query("DELETE FROM academic_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM academic_events")
    suspend fun deleteAll()
}

@Dao
interface IndicatorSnapshotDao {
    @Query("SELECT * FROM indicator_snapshots ORDER BY term_code ASC")
    fun observeAll(): Flow<List<IndicatorSnapshotEntity>>

    @Query("SELECT * FROM indicator_snapshots ORDER BY id ASC")
    suspend fun getAll(): List<IndicatorSnapshotEntity>

    @Query("SELECT COUNT(*) FROM indicator_snapshots")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: IndicatorSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<IndicatorSnapshotEntity>)

    @Query("DELETE FROM indicator_snapshots WHERE type = :type AND term_code = :termCode AND is_official = 1")
    suspend fun deleteOfficialByTypeAndTerm(type: app.pauta.domain.model.AcademicIndicatorType, termCode: String)

    @Query("DELETE FROM indicator_snapshots")
    suspend fun deleteAll()
}

@Dao
interface InstitutionalCalendarDao {
    @Query("SELECT * FROM institutional_calendar_meta WHERE id = 1 LIMIT 1")
    fun observeMeta(): Flow<InstitutionalCalendarMetaEntity?>

    @Query("SELECT * FROM institutional_calendar_meta WHERE id = 1 LIMIT 1")
    suspend fun getMeta(): InstitutionalCalendarMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: InstitutionalCalendarMetaEntity)

    @Query("UPDATE institutional_calendar_meta SET campus = :campus WHERE id = 1")
    suspend fun updateCampus(campus: UfrnCampus)

    @Query("SELECT * FROM institutional_events ORDER BY start_date ASC, title ASC")
    fun observeEvents(): Flow<List<InstitutionalEventEntity>>

    @Query("SELECT * FROM institutional_events ORDER BY start_date ASC, title ASC")
    suspend fun getEvents(): List<InstitutionalEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<InstitutionalEventEntity>)

    @Query("DELETE FROM institutional_events")
    suspend fun deleteAllEvents()
}
