package com.reynolds.pixelclaude.watch

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.withTimeoutOrNull
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.reynolds.pixelclaude.chat.ChatEvent
import com.reynolds.pixelclaude.chat.ErrorReason
import com.reynolds.pixelclaude.chat.LongPress
import com.reynolds.pixelclaude.chat.Screen
import com.reynolds.pixelclaude.chat.Tap
import com.reynolds.pixelclaude.chat.WordsHeard

@Composable
fun ChatScreen(screen: Screen, onEvent: (ChatEvent) -> Unit, claimRecognizerLaunch: () -> Boolean) {
    MaterialTheme {
        AppScaffold {
            when (screen) {
                Screen.Listening -> ListeningScreen(onEvent, claimRecognizerLaunch)
                is Screen.Waiting -> CenteredLine("Thinking…", Modifier.chatGestures(onEvent))
                // One call site, so the list (scroll position, a press in progress) survives
                // Answering turning into Answer or CutOff.
                is Screen.Answering, is Screen.Answer, is Screen.CutOff ->
                    ScrollableText(answerText(screen), Modifier.chatGestures(onEvent))
                is Screen.Error -> ErrorScreen(screen.reason, Modifier.chatGestures(onEvent))
            }
        }
    }
}

/** The text shown for a streaming, finished or cut-off Answer. */
private fun answerText(screen: Screen): String = when (screen) {
    is Screen.Answering -> screen.text
    is Screen.Answer -> screen.text
    is Screen.CutOff -> "${screen.text} (cut off)"
    else -> ""
}

private const val LONG_PRESS_MILLIS = 1_000L

/**
 * Tap sends [Tap]; holding for about one second sends [LongPress]. Touches that something
 * else consumes (list scrolling) cancel the gesture, and the crown never reaches here.
 */
private fun Modifier.chatGestures(onEvent: (ChatEvent) -> Unit): Modifier =
    pointerInput(onEvent) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // Box the result so a null means "still held after the timeout", not "cancelled".
            val released = withTimeoutOrNull(LONG_PRESS_MILLIS) { listOf(waitForUpOrCancellation()) }
            if (released == null) {
                onEvent(LongPress)
                waitForUpOrCancellation()
            } else if (released.single() != null) {
                onEvent(Tap)
            }
        }
    }

/** Launches the system speech recognizer once per entry into Listening. */
@Composable
private fun ListeningScreen(onEvent: (ChatEvent) -> Unit, claimRecognizerLaunch: () -> Boolean) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val words = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            .orEmpty()
        onEvent(WordsHeard(words))
    }
    LaunchedEffect(Unit) {
        // The guard lives in the ViewModel: it survives rotation but not process death.
        val claimed = claimRecognizerLaunch()
        android.util.Log.i("PixelClaude", "[DEBUG-t44] ListeningScreen effect, claimed=$claimed")
        if (!claimed) return@LaunchedEffect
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

/** One shared error screen: a short reason line, plus a retry hint where a tap retries. */
@Composable
private fun ErrorScreen(reason: ErrorReason, modifier: Modifier = Modifier) {
    val (line, hint) = when (reason) {
        ErrorReason.NO_NETWORK -> "No network." to "Tap to retry"
        ErrorReason.WORDS_NOT_CAUGHT -> "Words not caught." to "Tap to retry"
        ErrorReason.HERMES_UNREACHABLE -> "Hermes unreachable." to "Tap to retry"
        ErrorReason.WRONG_KEY -> "Wrong Hermes key." to null
        ErrorReason.CLAUDE_ERROR -> "Claude error." to "Tap to retry"
        ErrorReason.TOO_SLOW -> "Took too long." to "Tap to retry"
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(line, textAlign = TextAlign.Center)
            if (hint != null) Text(hint, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CenteredLine(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ScrollableText(text: String, modifier: Modifier = Modifier) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, modifier = modifier) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { Text(text, modifier = Modifier.fillMaxWidth()) }
        }
    }
}
