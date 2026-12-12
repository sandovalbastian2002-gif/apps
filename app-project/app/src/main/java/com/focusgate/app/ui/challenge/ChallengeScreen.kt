package com.focusgate.app.ui.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusgate.app.domain.model.ChallengeOutcome
import com.focusgate.app.domain.model.Lesson
import com.focusgate.app.domain.model.PresentedQuestion
import com.focusgate.app.ui.theme.AccentAmber
import com.focusgate.app.ui.theme.AccentCoral
import com.focusgate.app.ui.theme.AccentMint
import com.focusgate.app.util.TimeFormat

@Composable
fun ChallengeScreen(
    viewModel: ChallengeViewModel,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    onAbandon: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        val lesson = uiState.lesson
        val currentQuestion = uiState.currentQuestion
        when {
            uiState.isLoading -> LoadingState()
            uiState.isFinished && uiState.outcome != null ->
                CompletionScreen(
                    outcome = uiState.outcome!!,
                    primaryActionLabel = primaryActionLabel,
                    onPrimaryAction = onPrimaryAction
                )
            uiState.showLesson && lesson != null && currentQuestion != null -> LessonScreen(
                question = currentQuestion,
                lesson = lesson,
                openedBeforeAnswer = uiState.lessonOpenedBeforeAnswer,
                onClose = viewModel::closeLesson
            )
            else -> QuestionState(
                uiState = uiState,
                onSelectOption = viewModel::selectOption,
                onContinue = viewModel::continueAfterFeedback,
                onOpenLesson = viewModel::openLesson,
                onAbandon = onAbandon
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun QuestionState(
    uiState: ChallengeViewModel.UiState,
    onSelectOption: (Int) -> Unit,
    onContinue: () -> Unit,
    onOpenLesson: () -> Unit,
    onAbandon: (() -> Unit)?
) {
    val question = uiState.currentQuestion ?: return
    val progress by animateFloatAsState(
        targetValue = (uiState.currentIndex).toFloat() / uiState.questions.size.coerceAtLeast(1),
        label = "progress"
    )
    val scrollState = rememberScrollState()
    LaunchedEffect(question.question.id) { scrollState.scrollTo(0) }

    // The question and options scroll; the feedback panel with the Continue button sits
    // pinned below them, so a long question can never push the button off-screen.
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Pregunta ${question.positionInSession}/${question.totalInSession}",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = onOpenLesson,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Filled.School, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aprender")
                    }
                    if (onAbandon != null) {
                        TextButton(onClick = onAbandon) {
                            Text("Salir", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge(text = question.question.category.displayNameEs, color = MaterialTheme.colorScheme.primary)
                Badge(text = question.question.difficulty.displayNameEs, color = difficultyColor(question.question.difficulty.storageKey))
            }

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                QuestionText(
                    text = question.question.text,
                    modifier = Modifier.padding(20.dp),
                    style = if (question.question.text.length > LONG_QUESTION_CHARS) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.headlineSmall
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                question.shuffledOptions.forEachIndexed { index, option ->
                    OptionRow(
                        text = option,
                        state = optionState(uiState, index),
                        enabled = !uiState.showFeedback,
                        onClick = { onSelectOption(index) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.showFeedback,
            enter = slideInVertically { it } + fadeIn(),
            exit = fadeOut()
        ) {
            FeedbackPanel(
                isCorrect = uiState.isCurrentAnswerCorrect == true,
                explanation = question.question.explanation,
                correctOptionText = question.shuffledOptions[question.shuffledCorrectIndex],
                onContinue = onContinue
            )
        }
    }
}

private const val LONG_QUESTION_CHARS = 90

/** Question text with any ``` fenced code shown in a monospace box instead of raw backticks. */
@Composable
private fun QuestionText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val parts = remember(text) { splitCodeBlocks(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.forEach { part ->
            if (part.isCode) {
                Text(
                    text = part.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            } else if (part.text.isNotBlank()) {
                Text(text = part.text.trim(), style = style)
            }
        }
    }
}

private data class TextPart(val text: String, val isCode: Boolean)

private val CODE_LANGUAGE_TAG = Regex("[A-Za-z0-9+#-]+")

private fun splitCodeBlocks(text: String): List<TextPart> =
    text.split("```").mapIndexed { index, segment ->
        if (index % 2 == 0) {
            TextPart(segment, isCode = false)
        } else {
            val firstBreak = segment.indexOf('\n')
            val firstLine = if (firstBreak >= 0) segment.substring(0, firstBreak).trim() else ""
            val code = if (firstBreak >= 0 && firstLine.matches(CODE_LANGUAGE_TAG)) {
                segment.substring(firstBreak + 1)
            } else {
                segment
            }
            TextPart(code.trim('\n'), isCode = true)
        }
    }

private enum class OptionVisualState { NEUTRAL, CORRECT, INCORRECT_SELECTED }

private fun optionState(uiState: ChallengeViewModel.UiState, index: Int): OptionVisualState {
    val question = uiState.currentQuestion ?: return OptionVisualState.NEUTRAL
    if (!uiState.showFeedback) return OptionVisualState.NEUTRAL
    val correctIndex = question.shuffledCorrectIndex
    val selected = uiState.selectedOptionIndex
    return when {
        index == correctIndex -> OptionVisualState.CORRECT
        index == selected -> OptionVisualState.INCORRECT_SELECTED
        else -> OptionVisualState.NEUTRAL
    }
}

@Composable
private fun OptionRow(text: String, state: OptionVisualState, enabled: Boolean, onClick: () -> Unit) {
    val borderColor = when (state) {
        OptionVisualState.CORRECT -> AccentMint
        OptionVisualState.INCORRECT_SELECTED -> AccentCoral
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (state == OptionVisualState.CORRECT) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AccentMint)
            }
        }
    }
}

@Composable
private fun FeedbackPanel(
    isCorrect: Boolean,
    explanation: String,
    correctOptionText: String,
    onContinue: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCorrect) AccentMint.copy(alpha = 0.15f) else AccentCoral.copy(alpha = 0.15f)
        ),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (isCorrect) "¡Correcto!" else "No es esa. La respuesta correcta es: $correctOptionText",
                style = MaterialTheme.typography.titleMedium
            )
            Text(explanation, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (isCorrect) "Continuar" else "Siguiente pregunta", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun CompletionScreen(
    outcome: ChallengeOutcome,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = AccentMint,
                modifier = Modifier.height(72.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("¡Desafío completado!", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Respondiste ${outcome.correctAnswers}/${outcome.totalQuestions} preguntas al primer intento.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Tiempo utilizado: ${TimeFormat.minutesSeconds(outcome.durationMillis)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Categorías practicadas: ${outcome.categoriesPracticed.joinToString { it.displayNameEs }}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Cada desafío es una pequeña victoria contra el scroll automático.",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            Button(onClick = onPrimaryAction, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(primaryActionLabel, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun LessonScreen(
    question: PresentedQuestion,
    lesson: Lesson,
    openedBeforeAnswer: Boolean,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val correctText = question.shuffledOptions[question.shuffledCorrectIndex]

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar lección")
            }
            Text("Aprender", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (openedBeforeAnswer) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AccentAmber.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        "Abriste la lección antes de responder, así que al volver tendrás una pregunta nueva.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge(text = question.question.category.displayNameEs, color = MaterialTheme.colorScheme.primary)
                Text(lesson.title, style = MaterialTheme.typography.headlineMedium)
            }

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuestionText(text = question.question.text, style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AccentMint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(correctText, style = MaterialTheme.typography.bodyLarge, color = AccentMint)
                    }
                }
            }

            LessonSection(title = "Desde cero") {
                Text(lesson.basics, style = MaterialTheme.typography.bodyLarge)
            }

            if (lesson.people.isNotEmpty()) {
                LessonSection(title = if (lesson.people.size == 1) "Quién fue" else "Quiénes fueron") {
                    lesson.people.forEach { person ->
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(
                                    Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                    Text(person.name, style = MaterialTheme.typography.titleMedium)
                                    Text(person.bio, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            if (lesson.terms.isNotEmpty()) {
                LessonSection(title = "Conceptos clave") {
                    lesson.terms.forEach { term ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(term.term, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text(term.meaning, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (lesson.steps.isNotEmpty()) {
                LessonSection(title = "Paso a paso") {
                    lesson.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (lesson.distractors.isNotEmpty()) {
                LessonSection(title = "Por qué no las otras") {
                    lesson.distractors.forEach { distractor ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(distractor.option, style = MaterialTheme.typography.titleMedium, color = AccentCoral)
                            Text(
                                distractor.why,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (lesson.deeper.isNotBlank()) {
                LessonSection(title = "Para saber más") {
                    Text(lesson.deeper, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (lesson.remember.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Para recordar", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(lesson.remember, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().padding(20.dp).height(52.dp)
        ) {
            Text(
                if (openedBeforeAnswer) "Entendido, dame otra pregunta" else "Entendido",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun LessonSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

private fun difficultyColor(storageKey: String): Color = when (storageKey) {
    "EASY" -> AccentMint
    "MEDIUM" -> AccentAmber
    else -> AccentCoral
}

