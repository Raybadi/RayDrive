package com.drdisagree.teledrive.presentation.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.data.repository.DriveReports
import com.drdisagree.teledrive.domain.model.DriveReport
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.time.YearMonth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MonthlyReportViewModel(reports: DriveReports, private val settings: SettingsRepository) : ViewModel() {

    /** Null until it was worked out. */
    val report: StateFlow<DriveReport?> = reports.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { settings.update { it.copy(reportSeen = YearMonth.now().toString()) } }
    }
}
