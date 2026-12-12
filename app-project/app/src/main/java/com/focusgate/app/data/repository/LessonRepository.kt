package com.focusgate.app.data.repository

import android.content.Context
import com.focusgate.app.domain.model.Category
import com.focusgate.app.domain.model.Distractor
import com.focusgate.app.domain.model.Lesson
import com.focusgate.app.domain.model.LessonPerson
import com.focusgate.app.domain.model.LessonTerm
import com.focusgate.app.domain.model.Question
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the bundled, offline lessons (assets/lessons/<category>.json), one category file at a
 *  time and only when first needed, then keeps them in memory. */
class LessonRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = mutableMapOf<Category, Map<String, Lesson>>()
    private val mutex = Mutex()

    suspend fun lessonFor(question: Question): Lesson = withContext(Dispatchers.IO) {
        val lessons = mutex.withLock { cache.getOrPut(question.category) { load(question.category) } }
        lessons[question.id] ?: fallbackFor(question)
    }

    private fun load(category: Category): Map<String, Lesson> = runCatching {
        val path = "lessons/${category.storageKey.lowercase()}.json"
        val text = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        json.decodeFromString<List<LessonJson>>(text).associate { it.id to it.toLesson() }
    }.getOrDefault(emptyMap())

    /** Only reached if a lesson file is missing an entry: show at least the short explanation. */
    private fun fallbackFor(question: Question) = Lesson(
        title = question.category.displayNameEs,
        basics = question.explanation,
        people = emptyList(),
        terms = emptyList(),
        steps = emptyList(),
        distractors = emptyList(),
        deeper = "",
        remember = ""
    )
}

@Serializable
private data class LessonJson(
    val id: String,
    val title: String,
    val basics: String,
    val people: List<PersonJson> = emptyList(),
    val terms: List<TermJson> = emptyList(),
    val steps: List<String> = emptyList(),
    val distractors: List<DistractorJson> = emptyList(),
    val deeper: String = "",
    val remember: String = ""
) {
    fun toLesson() = Lesson(
        title = title,
        basics = basics,
        people = people.map { LessonPerson(it.name, it.bio) },
        terms = terms.map { LessonTerm(it.term, it.meaning) },
        steps = steps,
        distractors = distractors.map { Distractor(it.option, it.why) },
        deeper = deeper,
        remember = remember
    )
}

@Serializable
private data class PersonJson(val name: String, val bio: String)

@Serializable
private data class TermJson(val term: String, val meaning: String)

@Serializable
private data class DistractorJson(val option: String, val why: String)
