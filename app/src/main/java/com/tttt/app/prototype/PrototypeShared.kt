// PROTOTYPE, throwaway. Pieces shared by all variants: first-run screen, model banner, fake player,
// status chip and the floating variant switcher.
package com.tttt.app.prototype

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val variants = listOf(
    "A" to "Экраны",
    "B" to "Диктофон",
    "C" to "Лента",
)

@Composable
fun PrototypeApp() {
    val scope = rememberCoroutineScope()
    val controller = remember { PrototypeController(scope) }
    var variant by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        PrototypeSwitcher(
            label = "${variants[variant].first} · ${variants[variant].second}",
            onPrevious = { variant = (variant + variants.size - 1) % variants.size },
            onNext = { variant = (variant + 1) % variants.size },
            onReset = controller::reset,
        )
        Box(
            Modifier
                .weight(1f)
                .consumeWindowInsets(WindowInsets.statusBars),
        ) {
            if (controller.firstRun) {
                FirstRunScreen(controller)
            } else {
                when (variants[variant].first) {
                    "A" -> VariantA(controller)
                    "B" -> VariantB(controller)
                    "C" -> VariantC(controller)
                }
            }
        }
    }
}

@Composable
private fun PrototypeSwitcher(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF1B1B1B),
        contentColor = Color(0xFFFFEB3B),
    ) {
        Row(
            Modifier.statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text("ПРОТОТИП", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onPrevious) { Text("‹", color = Color(0xFFFFEB3B)) }
            Text(label, fontWeight = FontWeight.Bold)
            TextButton(onClick = onNext) { Text("›", color = Color(0xFFFFEB3B)) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onReset) { Text("⟲ сброс", color = Color(0xFFFFEB3B)) }
        }
    }
}

@Composable
private fun FirstRunScreen(controller: PrototypeController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Голосовые заметки", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Text(
            "Для расшифровки нужно один раз скачать модель распознавания (~98 МБ). " +
                "Аудио никуда не отправляется, всё работает на телефоне.\n\n" +
                "Без модели можно записывать, текст появится, когда она скачается.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = controller::downloadModel, modifier = Modifier.fillMaxWidth()) {
            Text("Скачать (~98 МБ)")
        }
        TextButton(onClick = controller::skipModel) { Text("Пропустить") }
    }
}

/** Shown on top of every variant while the model is missing or downloading. */
@Composable
fun ModelBanner(controller: PrototypeController, modifier: Modifier = Modifier) {
    when (val model = controller.model) {
        ModelState.Ready -> Unit
        ModelState.Missing -> Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Модель не скачана, текста не будет", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = controller::downloadModel) { Text("Скачать") }
            }
        }
        is ModelState.Downloading -> Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Скачивается модель: ${(model.progress * 98).toInt()} из 98 МБ", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { model.progress }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun StatusChip(status: Status, modifier: Modifier = Modifier) {
    if (status == Status.Done) return
    val color = when (status) {
        Status.Error -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    Text(
        status.label,
        modifier = modifier
            .background(color, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
    )
}

/** Fake audio player: the slider moves, no sound plays. */
@Composable
fun FakePlayer(durationSec: Int, modifier: Modifier = Modifier) {
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(250)
            position += 0.25f
            if (position >= durationSec) {
                position = 0f
                playing = false
            }
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { playing = !playing }) { Text(if (playing) "❚❚" else "▶") }
        Spacer(Modifier.width(8.dp))
        Slider(
            value = position,
            onValueChange = { position = it },
            valueRange = 0f..durationSec.toFloat().coerceAtLeast(1f),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text("${formatDuration(position.toInt())} / ${formatDuration(durationSec)}", style = MaterialTheme.typography.labelMedium)
    }
}

/** Live phrases plus "N фраз в очереди" while recording. */
@Composable
fun LivePhrases(recording: Recording, modelReady: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (!modelReady) {
            Text("Модель не скачана: идёт только запись звука", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        if (recording.phrases.isEmpty() && recording.pending == 0) {
            Text("Говори, текст появится после паузы…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        recording.phrases.forEach { Text(it, Modifier.padding(vertical = 2.dp)) }
        if (recording.pending > 0) {
            Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
