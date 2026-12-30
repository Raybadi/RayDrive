package com.drdisagree.teledrive.presentation.report

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.MonthReport
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.chartColor
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.iconFor
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cleanup_title
import com.drdisagree.teledrive.resources.report_all_safe
import com.drdisagree.teledrive.resources.report_fewer
import com.drdisagree.teledrive.resources.report_files
import com.drdisagree.teledrive.resources.report_kinds
import com.drdisagree.teledrive.resources.report_more
import com.drdisagree.teledrive.resources.report_not_safe
import com.drdisagree.teledrive.resources.report_same
import com.drdisagree.teledrive.resources.report_size
import com.drdisagree.teledrive.resources.report_title
import com.drdisagree.teledrive.resources.report_total
import com.drdisagree.teledrive.resources.storage_analysis_title
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyReportScreen(onBack: () -> Unit, viewModel: MonthlyReportViewModel = koinViewModel()) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val lifted by rememberToolbarLift(scroll)
    val tools = LocalFileTools.current
    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.report_title)) } },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        val data = report ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        var chosen by rememberSaveable { mutableIntStateOf(data.months.lastIndex - if (LocalDate.now().dayOfMonth <= NEW_DAYS) 1 else 0) }
        val month = data.months[chosen.coerceIn(data.months.indices)]
        val before = data.months.getOrNull(chosen - 1)
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReportCard {
                Text(monthName(month.month, long = true), style = MaterialTheme.typography.titleMedium)
                Text(
                    pluralStringResource(Res.plurals.report_files, month.files, month.files),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(Res.string.report_size, Formatters.bytes(month.bytes)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (before != null) {
                    Text(
                        difference(month.files - before.files),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(16.dp))
                MonthBars(data.months, chosen) { chosen = it }
            }
            if (month.byCategory.isNotEmpty()) {
                ReportCard {
                    Text(stringResource(Res.string.report_kinds), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val most = month.byCategory.values.max()
                    month.byCategory.entries.sortedByDescending { it.value }.forEach { (kind, count) -> KindRow(kind, count, most) }
                }
            }
            ReportCard {
                Text(stringResource(Res.string.report_total), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    pluralStringResource(Res.plurals.report_files, data.totalFiles, data.totalFiles) + " · " + Formatters.bytes(data.totalBytes)
                )
                Text(
                    if (data.notBackedUp == 0) stringResource(Res.string.report_all_safe)
                    else pluralStringResource(Res.plurals.report_not_safe, data.notBackedUp, data.notBackedUp),
                    color = if (data.notBackedUp == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { tools.go(Route.StorageAnalysis) }) { Text(stringResource(Res.string.storage_analysis_title)) }
                    TextButton(onClick = { tools.go(Route.PhotoCleanup) }) { Text(stringResource(Res.string.cleanup_title)) }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraLarge)
        .padding(20.dp),
    content = content
)

@Composable
private fun difference(files: Int): String = when {
    files > 0 -> pluralStringResource(Res.plurals.report_more, files, files)
    files < 0 -> pluralStringResource(Res.plurals.report_fewer, -files, -files)
    else -> stringResource(Res.string.report_same)
}

@Composable
private fun MonthBars(months: List<MonthReport>, chosen: Int, onChoose: (Int) -> Unit) {
    val most = months.maxOf { it.files }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        months.forEachIndexed { index, month ->
            val selected = index == chosen
            val name = monthName(month.month, long = true)
            val count = pluralStringResource(Res.plurals.report_files, month.files, month.files)
            val height by animateFloatAsState((month.files.toFloat() / most).coerceAtLeast(if (month.files > 0) 0.04f else 0.015f))
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onChoose(index) })
                    .clearAndSetSemantics {
                        contentDescription = "$name, $count"
                        this.selected = selected
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(120.dp).fillMaxWidth().padding(horizontal = 3.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(height)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 1f else 0.3f),
                                RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                            )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    monthName(month.month, long = false),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KindRow(kind: FileCategory, count: Int, most: Int) = Row(
    Modifier.fillMaxWidth().padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(iconFor(kind), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(12.dp))
    Text(kind.label(), modifier = Modifier.width(96.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Box(Modifier.weight(1f)) {
        Box(
            Modifier
                .fillMaxWidth(count.toFloat() / most)
                .height(8.dp)
                .background(kind.chartColor(), RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
        )
    }
    Spacer(Modifier.width(12.dp))
    Text("$count", style = MaterialTheme.typography.labelLarge)
}

internal fun monthName(month: String, long: Boolean): String {
    val locale = Locale.getDefault()
    return YearMonth.parse(month).format(DateTimeFormatter.ofPattern(if (long) "LLLL yyyy" else "LLL", locale))
        .replaceFirstChar { it.titlecase(locale) }.let { if (long) it else it.take(3) }
}

/** A month this young says little, so the one before it is shown first. */
internal const val NEW_DAYS = 7
