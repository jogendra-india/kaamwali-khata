package com.kaamwalikhata.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kaamwalikhata.app.R
import java.util.Locale

/** S1: two large cards; Hindi is highlighted when the phone is in Hindi. */
@Composable
fun LanguageScreen(onChosen: (String) -> Unit) {
    var lang by rememberSaveable { mutableStateOf(if (Locale.getDefault().language == "hi") "hi" else "en") }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
    // The cards scroll on a small phone with large text, so Continue always keeps its full height.
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("🙏", style = MaterialTheme.typography.displayLarge)
        Text(stringResource(R.string.lang_title), style = MaterialTheme.typography.headlineMedium)
        Text("अपनी भाषा चुनें", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        LangCard("English", stringResource(R.string.lang_en_sample), lang == "en") { lang = "en" }
        LangCard("हिंदी", stringResource(R.string.lang_hi_sample), lang == "hi") { lang = "hi" }
    }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onChosen(lang) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(if (lang == "hi") "आगे बढ़ें" else "Continue", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun LangCard(title: String, sample: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(sample, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
