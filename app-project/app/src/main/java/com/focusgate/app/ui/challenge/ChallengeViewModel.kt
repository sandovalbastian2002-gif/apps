package com.focusgate.app.ui.challenge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.focusgate.app.blocker.UnlockManager
import com.focusgate.app.data.datastore.SettingsDataStore
import com.focusgate.app.data.repository.LessonRepository
import com.focusgate.app.data.repository.QuestionRepository
import com.focusgate.app.data.repository.StatsRepository
import com.focusgate.app.domain.model.ChallengeOutcome
import com.focusgate.app.domain.model.Lesson
import com.focusgate.app.domain.model.PresentedQuestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChallengeViewModel(
    private val questionRepository: QuestionRepository,
    private val statsRepository: StatsRepository,
    private val settingsDataStore: SettingsDataStore,
    private val lessonRepository: LessonRepository,
    private val triggeredByInstagram: Boolean
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        val questions: List<PresentedQuestion> = emptyList(),
        val usedQuestionIds: Set<String> = emptySet(),
        val currentIndex: Int = 0,
        val selectedOptionIndex: Int? = null,
        val showFeedback: Boolean = false,
        val isReplacing: Boolean = false,
        val firstTryCorrectCount: Int = 0,
        val mistakeCount: Int = 0,
        val missedCurrentQuestion: Boolean = false,
        val lesson: Lesson? = null,
        val showLesson: Boolean = false,
        val lessonOpenedBeforeAnswer: Boolean = false,
        val isFinished: Boolean = false,
        val outcome: ChallengeOutcome? = null,
        val sessionId: Long = 0L,
        val startTimeMillis: Long = 0L
    ) {
        val currentQuestion: PresentedQuestion? get() = questions.getOrNull(currentIndex)
        val isCurrentAnswerCorrect: Boolean?
            get() = if (!showFeedback) null else selectedOptionIndex == currentQuestion?.shuffledCorrectIndex
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        startSession()
    }

    private fun startSession() = viewModelScope.launch {
        val settings = settingsDataStore.settingsFlow.first()
        val questions = questionRepository.generateSession(settings)
        val sessionId = statsRepository.startSession(triggeredByInstagram, questions.size)
        _uiState.value = UiState(
            isLoading = false,
            questions = questions,
            usedQuestionIds = questions.map { it.question.id }.toSet(),
            sessionId = sessionId,
            startTimeMillis = System.currentTimeMillis()
        )
    }

    fun selectOption(optionIndex: Int) {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        if (state.showFeedback || state.isFinished || state.isReplacing) return

        val wasCorrect = optionIndex == question.shuffledCorrectIndex
        _uiState.update {
            it.copy(
                selectedOptionIndex = optionIndex,
                showFeedback = true,
                firstTryCorrectCount = it.firstTryCorrectCount +
                    if (wasCorrect && !it.missedCurrentQuestion) 1 else 0,
                mistakeCount = it.mistakeCount + if (wasCorrect) 0 else 1,
                missedCurrentQuestion = it.missedCurrentQuestion || !wasCorrect
            )
        }
        viewModelScope.launch {
            statsRepository.recordAnswer(state.sessionId, question, wasCorrect)
        }
    }

    /** Advances on a correct answer. On a wrong one the slot gets a *different* question,
     *  since retrying the same one after being shown the answer proves nothing. */
    fun continueAfterFeedback() {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        if (!state.showFeedback || state.isReplacing) return

        val wasCorrect = state.selectedOptionIndex == question.shuffledCorrectIndex
        if (!wasCorrect) {
            replaceCurrentQuestion()
            return
        }

        val nextIndex = state.currentIndex + 1
        if (nextIndex >= state.questions.size) {
            finishSession(state)
        } else {
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    selectedOptionIndex = null,
                    showFeedback = false,
                    missedCurrentQuestion = false,
                    lesson = null
                )
            }
        }
    }

    fun openLesson() {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        if (state.showLesson || state.isReplacing || state.isFinished) return
        viewModelScope.launch {
            val lesson = lessonRepository.lessonFor(question.question)
            _uiState.update {
                it.copy(lesson = lesson, showLesson = true, lessonOpenedBeforeAnswer = !it.showFeedback)
            }
        }
    }

    /** Opening the lesson before answering reveals the answer, so that question counts as not
     *  known (a miss) and is swapped for another one, exactly like a wrong answer. */
    fun closeLesson() {
        val state = _uiState.value
        if (!state.showLesson) return
        _uiState.update { it.copy(showLesson = false) }
        if (state.lessonOpenedBeforeAnswer) {
            val question = state.currentQuestion ?: return
            _uiState.update { it.copy(mistakeCount = it.mistakeCount + 1, missedCurrentQuestion = true) }
            viewModelScope.launch { statsRepository.recordAnswer(state.sessionId, question, wasCorrect = false) }
            replaceCurrentQuestion()
        }
    }

    private fun replaceCurrentQuestion() {
        val state = _uiState.value
        val current = state.currentQuestion ?: return
        _uiState.update { it.copy(isReplacing = true) }
        viewModelScope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            val replacement = questionRepository.replacementFor(current, state.usedQuestionIds, settings)
            _uiState.update { s ->
                val questions = if (replacement != null) {
                    s.questions.toMutableList().also { it[s.currentIndex] = replacement }
                } else {
                    s.questions
                }
                s.copy(
                    questions = questions,
                    usedQuestionIds = s.usedQuestionIds + listOfNotNull(replacement?.question?.id),
                    selectedOptionIndex = null,
                    showFeedback = false,
                    missedCurrentQuestion = true,
                    lesson = null,
                    lessonOpenedBeforeAnswer = false,
                    isReplacing = false
                )
            }
        }
    }

    private fun finishSession(state: UiState) = viewModelScope.launch {
        val durationMillis = System.currentTimeMillis() - state.startTimeMillis
        statsRepository.finishSession(
            sessionId = state.sessionId,
            totalAnswered = state.questions.size,
            correctAnswers = state.firstTryCorrectCount,
            completed = true,
            durationMillis = durationMillis
        )
        if (triggeredByInstagram) {
            UnlockManager.grantUnlock()
        }
        val outcome = ChallengeOutcome(
            totalQuestions = state.questions.size,
            correctAnswers = state.firstTryCorrectCount,
            durationMillis = durationMillis,
            categoriesPracticed = state.questions.map { it.question.category }.toSet()
        )
        _uiState.update { it.copy(isFinished = true, outcome = outcome) }
    }

    class Factory(
        private val questionRepository: QuestionRepository,
        private val statsRepository: StatsRepository,
        private val settingsDataStore: SettingsDataStore,
        private val lessonRepository: LessonRepository,
        private val triggeredByInstagram: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChallengeViewModel(
                questionRepository,
                statsRepository,
                settingsDataStore,
                lessonRepository,
                triggeredByInstagram
            ) as T
        }
    }
}
