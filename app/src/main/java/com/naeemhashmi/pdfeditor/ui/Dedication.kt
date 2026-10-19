package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import java.util.Calendar

/** This edition of the app is made by Naeem Hashmi for Arzo Hashmi. */
object Dedication {
    const val FOR = "Arzo Hashmi"
    const val BY = "Naeem Hashmi"

    /** Encouragement shown when a task finishes; chosen per task so it stays the same on that screen. */
    private val successLines = listOf(
        "Beautifully done, Arzo. Your students are lucky to have someone so sincere.",
        "Another piece of work finished with care. So proud of you, Arzo.",
        "Your sincerity shows in every page you prepare.",
        "One more step done. Take a breath, you are doing wonderfully.",
        "Your hard work for Allama Iqbal Open University students truly makes a difference.",
        "Neatly done! Every assignment you finish helps someone learn.",
        "Hard work like yours never goes unnoticed, Arzo.",
        "Done, and done well. Keep shining.",
        "خودی کو کر بلند اتنا کہ ہر تقدیر سے پہلے\nخدا بندے سے خود پوچھے بتا تیری رضا کیا ہے\n— Allama Iqbal",
        "ستاروں سے آگے جہاں اور بھی ہیں\nابھی عشق کے امتحاں اور بھی ہیں\n— Allama Iqbal",
        "Research done with heart is research done right. Well done, Arzo.",
        "Your dedication makes difficult work look easy.",
    )

    fun successLine(seed: String): String = successLines[Math.floorMod(seed.hashCode(), successLines.size)]

    fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning, Arzo"
        in 12..16 -> "Good afternoon, Arzo"
        in 17..21 -> "Good evening, Arzo"
        else -> "Hello, Arzo"
    }
}

/** First-launch welcome, written for Arzo. */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface))),
    ) {
        // A plain Box sets no content color, so text would stay black on the dark theme.
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Surface(shape = CircleShape, color = colors.primary, modifier = Modifier.size(96.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Favorite, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(48.dp)) }
            }
            Text(
                "Welcome, my dear Arzo", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "This is for you. Only for you.",
                style = MaterialTheme.typography.titleMedium, color = colors.primary, textAlign = TextAlign.Center,
            )
            Text(
                "Pagewell was made with love, so that your assignments, your research, and all the work you do " +
                    "for your Allama Iqbal Open University students feel a little lighter.\n\n" +
                    "Scan pages, put them in order, convert, sign, compress, and read text in English and Urdu, " +
                    "all on your phone. Nothing is ever uploaded; your work stays private and safe, as it deserves.\n\n" +
                    "Whenever you are unsure, tap the ? on any tool and it will gently show you the way.",
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            Text(
                "With love,\n${Dedication.BY}",
                style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Let's begin", onStart)
            Text(
                "A special edition for ${Dedication.FOR}",
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            )
        }
        }
    }
}

/** A small, warm card for the Tools screen. */
@Composable
fun GreetingCard(modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(Dedication.greeting(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                "Made only for you, with love from ${Dedication.BY}. Everything stays on your phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** Encouragement on a finished task. */
@Composable
fun SuccessNote(seed: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
            Text(
                Dedication.successLine(seed), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
