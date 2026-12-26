package com.livemanager.app

import android.graphics.Typeface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal enum class AppDomain { TASKS, JOURNAL, KNOWLEDGE }

@Composable
internal fun LiveManagerTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val typeface = remember(context) {
        runCatching { Typeface.createFromAsset(context.assets, "fonts/thmanyah-sans-regular.otf") }.getOrNull()
    }
    val family = remember(typeface) { typeface?.let { FontFamily(it) } ?: FontFamily.Default }
    val base = Typography()
    val typography = base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = family), displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family), headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family), headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family), titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family), bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family), bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family), labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family)
    )
    val colors = if (darkTheme) darkColorScheme(
        primary = Color(0xFFA8CFC0), onPrimary = Color(0xFF17372E), secondary = Color(0xFFB7C9C1),
        tertiary = Color(0xFFD8B98D), background = Color(0xFF121815), surface = Color(0xFF1B2420),
        surfaceVariant = Color(0xFF303B35), onSurface = Color(0xFFE2E9E4), onSurfaceVariant = Color(0xFFC0CBC4)
    ) else lightColorScheme(
        primary = Color(0xFF426B5F), onPrimary = Color.White, secondary = Color(0xFF637E74),
        tertiary = Color(0xFF8A7253), background = Color(0xFFF6F8F6), surface = Color.White,
        surfaceVariant = Color(0xFFE8EEE9), onSurface = Color(0xFF1B2520), onSurfaceVariant = Color(0xFF4D5C54)
    )
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppHeader(darkTheme: Boolean, onToggleTheme: () -> Unit, onLanguageSelected: (String) -> Unit) {
    var languageMenuExpanded by remember { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val locale = if (configuration.locales.isEmpty()) Locale("ar") else configuration.locales[0]
    val today = LocalDate.now()
    val gregorianDate = today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val hijriDate = runCatching { HijrahDate.from(today).format(DateTimeFormatter.ofPattern("yyyy/MM/dd", locale)) }.getOrDefault("—")
    TopAppBar(
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.date_gregorian, gregorianDate), style = MaterialTheme.typography.labelSmall)
                    Text(stringResource(R.string.date_hijri, hijriDate), style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        actions = {
            IconButton(onClick = onToggleTheme) {
                Icon(if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = stringResource(R.string.theme_toggle))
            }
            IconButton(onClick = { languageMenuExpanded = true }) {
                Icon(Icons.Default.Language, contentDescription = stringResource(R.string.language_title))
            }
            DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
                Text(stringResource(R.string.language_title), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                DropdownMenuItem(text = { Text(stringResource(R.string.language_arabic)) }, onClick = { languageMenuExpanded = false; onLanguageSelected("ar") })
                DropdownMenuItem(text = { Text(stringResource(R.string.language_english)) }, onClick = { languageMenuExpanded = false; onLanguageSelected("en") })
                DropdownMenuItem(text = { Text(stringResource(R.string.language_japanese)) }, onClick = { languageMenuExpanded = false; onLanguageSelected("ja") })
                DropdownMenuItem(text = { Text(stringResource(R.string.language_spanish)) }, onClick = { languageMenuExpanded = false; onLanguageSelected("es") })
                DropdownMenuItem(text = { Text(stringResource(R.string.language_turkish)) }, onClick = { languageMenuExpanded = false; onLanguageSelected("tr") })
            }
        }
    )
}

@Composable
internal fun MainDomainNavigation(selectedDomain: AppDomain, onSelected: (AppDomain) -> Unit) {
    NavigationBar {
        NavigationBarItem(selected = selectedDomain == AppDomain.TASKS, onClick = { onSelected(AppDomain.TASKS) },
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) }, label = { Text(stringResource(R.string.domain_tasks)) })
        NavigationBarItem(selected = selectedDomain == AppDomain.JOURNAL, onClick = { onSelected(AppDomain.JOURNAL) },
            icon = { Icon(Icons.Default.Book, contentDescription = null) }, label = { Text(stringResource(R.string.domain_journal)) })
        NavigationBarItem(selected = selectedDomain == AppDomain.KNOWLEDGE, onClick = { onSelected(AppDomain.KNOWLEDGE) },
            icon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }, label = { Text(stringResource(R.string.domain_knowledge)) })
    }
}
