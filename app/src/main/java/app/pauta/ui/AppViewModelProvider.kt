package app.pauta.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.pauta.PautaApplication
import app.pauta.ui.calendar.CalendarViewModel
import app.pauta.ui.courses.AddCourseViewModel
import app.pauta.ui.courses.CloseSemesterViewModel
import app.pauta.ui.courses.CourseDetailViewModel
import app.pauta.ui.courses.CoursesViewModel
import app.pauta.ui.history.HistoryViewModel
import app.pauta.ui.home.HomeViewModel
import app.pauta.ui.importer.ImportDocumentViewModel
import app.pauta.ui.preferences.PreferencesViewModel

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val c = pautaApplication().container
            HomeViewModel(
                repository = c.repository,
                preferencesRepository = c.preferencesRepository,
                currentDate = c.currentDate,
                currentTime = c.currentTime,
                service = c.academicService,
                officialTermBoundsLookup = { code -> c.institutionalCalendarSync.officialBounds(code) },
            )
        }
        initializer {
            val c = pautaApplication().container
            CoursesViewModel(c.repository, c.preferencesRepository, c.currentDate)
        }
        initializer {
            val c = pautaApplication().container
            AddCourseViewModel(c.academicService, c.repository, c.preferencesRepository, c.time)
        }
        initializer {
            val c = pautaApplication().container
            CourseDetailViewModel(
                savedStateHandle = createSavedStateHandle(),
                repository = c.repository,
                service = c.academicService,
                time = c.time,
            )
        }
        initializer {
            val c = pautaApplication().container
            CalendarViewModel(
                repository = c.repository,
                preferencesRepository = c.preferencesRepository,
                service = c.academicService,
                currentDateFlow = c.currentDate,
                officialTermBoundsLookup = { code -> c.institutionalCalendarSync.officialBounds(code) },
            )
        }
        initializer {
            val c = pautaApplication().container
            HistoryViewModel(c.repository, c.academicService)
        }
        initializer {
            val c = pautaApplication().container
            CloseSemesterViewModel(c.repository, c.preferencesRepository, c.academicService)
        }
        initializer {
            val c = pautaApplication().container
            PreferencesViewModel(c.preferencesRepository, c.backupService)
        }
        initializer {
            val c = pautaApplication().container
            ImportDocumentViewModel(c.pdfTextExtractor, c.academicImportService)
        }
    }
}

private fun CreationExtras.pautaApplication(): PautaApplication =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PautaApplication
