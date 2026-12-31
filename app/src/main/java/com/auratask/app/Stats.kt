package com.auratask.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Battery2Bar
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun StatsView(
    data: AppData,
    now: Long,
    s: S,
    isPersian: Boolean,
) {
    val snap = remember(data.tasks, data.projects, data.files, now, isPersian) {
        computeStats(data, now, isPersian)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hero Streak Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(auraHeaderBrush())
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.streakTitle, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                num(snap.streakDays, isPersian),
                                style = MaterialTheme.typography.displayLarge,
                                color = Aura.AmberSoft,
                            )
                            Text(
                                s.daysInRow,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Whatshot,
                            contentDescription = null,
                            tint = Aura.AmberSoft,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }

        // 2x2 Summary KPI cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatKpiCard(s.completedTodayStat, num(snap.completedToday, isPersian), Emerald, Icons.Filled.Today, Modifier.weight(1f))
                    StatKpiCard(s.completedWeekStat, num(snap.completedThisWeek, isPersian), MaterialTheme.colorScheme.primary, Icons.Filled.DateRange, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatKpiCard(s.completedTotalStat, num(snap.completedTotal, isPersian), BlueP, Icons.Filled.CheckCircle, Modifier.weight(1f))
                    StatKpiCard(
                        s.openTasksStat,
                        if (snap.overdueCount > 0) "${num(snap.openCount, isPersian)} (${num(snap.overdueCount, isPersian)}!)" else num(snap.openCount, isPersian),
                        if (snap.overdueCount > 0) RedP else Amber,
                        Icons.Filled.Schedule,
                        Modifier.weight(1f),
                    )
                }
            }
        }

        // 7-Day Activity Bar Chart
        item {
            val maxVal = (snap.last7Days.maxOfOrNull { it.completedCount } ?: 0).coerceAtLeast(1)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.BarChart, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(s.last7Days, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        snap.last7Days.forEach { d ->
                            val frac = d.completedCount.toFloat() / maxVal.toFloat()
                            val barColor = when {
                                d.isToday -> Aura.Amber
                                d.completedCount > 0 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text(
                                    if (d.completedCount > 0) num(d.completedCount, isPersian) else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (d.isToday) Aura.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height((if (d.completedCount > 0) (frac * 86f).coerceAtLeast(10f) else 6f).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(barColor),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    d.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (d.isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = if (d.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Progress by Project
        if (snap.byProject.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(s.byProject, style = MaterialTheme.typography.titleSmall)
                        snap.byProject.forEach { p ->
                            val c = Color(p.colorArgb)
                            val ratio = if (p.totalCount > 0) p.doneCount.toFloat() / p.totalCount.toFloat() else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(p.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${num(p.doneCount, isPersian)} / ${num(p.totalCount, isPersian)}", style = MaterialTheme.typography.labelSmall, color = c)
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = c,
                                    trackColor = c.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Open tasks by energy
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.byEnergy, style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EnergyStatPill(Icons.Outlined.Battery2Bar, s.energyLow, num(snap.lowEnergyOpen, isPersian), Emerald, Modifier.weight(1f))
                        EnergyStatPill(Icons.Filled.Bolt, s.energyMed, num(snap.medEnergyOpen, isPersian), Amber, Modifier.weight(1f))
                        EnergyStatPill(Icons.Filled.Whatshot, s.energyHigh, num(snap.highEnergyOpen, isPersian), RedP, Modifier.weight(1f))
                    }
                }
            }
        }

        // Library Summary
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(s.librarySummary, style = MaterialTheme.typography.titleSmall)
                        MetaChip(formatFileSize(snap.totalLibraryBytes, isPersian), MaterialTheme.colorScheme.primary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EnergyStatPill(Icons.Filled.PictureAsPdf, "PDF", num(snap.pdfCount, isPersian), RedP, Modifier.weight(1f))
                        EnergyStatPill(Icons.Filled.Description, "Word", num(snap.wordCount, isPersian), BlueP, Modifier.weight(1f))
                        EnergyStatPill(Icons.Filled.Slideshow, "PPT", num(snap.pptCount, isPersian), Amber, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(label: String, value: String, color: Color, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun EnergyStatPill(icon: ImageVector, label: String, count: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            Text(count, style = MaterialTheme.typography.titleSmall, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
