package com.reynolds.pixelclaude.watch

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.reynolds.pixelclaude.chat.ChatEvent
import com.reynolds.pixelclaude.chat.Screen
import com.reynolds.pixelclaude.chat.WordsHeard

@Composable
fun ChatScreen(screen: Screen, onEvent: (ChatEvent) -> Unit) {
    MaterialTheme {
        AppScaffold {
            when (screen) {
                Screen.Listening -> ListeningScreen(onEvent)
                is Screen.Waiting -> CenteredLine("Thinking…")
                is Screen.Answering -> ScrollableText(screen.text)
                is Screen.Answer -> ScrollableText(screen.text)
            }
        }
    }
}

/** Launches the system speech recognizer once per entry into Listening. */
@Composable
private fun ListeningScreen(onEvent: (ChatEvent) -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val words = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            .orEmpty()
        onEvent(WordsHeard(words))
    }
    // Survives recomposition and configuration change; resets when Listening leaves composition.
    var launched by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (launched) return@LaunchedEffect
        launched = true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Claude")
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            onEvent(WordsHeard(""))
        }
    }
    CenteredLine("Listening…")
}

@Composable
private fun CenteredLine(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ScrollableText(text: String) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { Text(text, modifier = Modifier.fillMaxWidth()) }
        }
    }
}
