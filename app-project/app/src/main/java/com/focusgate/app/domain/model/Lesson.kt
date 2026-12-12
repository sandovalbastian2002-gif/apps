package com.focusgate.app.domain.model

/** Detailed, from-scratch explanation of one question, shown on the "Aprender" screen. */
data class Lesson(
    val title: String,
    val basics: String,
    val people: List<LessonPerson>,
    val terms: List<LessonTerm>,
    val steps: List<String>,
    val distractors: List<Distractor>,
    val deeper: String,
    val remember: String
)

/** A real person the question or lesson mentions (e.g. Boyle in "Ley de Boyle"). */
data class LessonPerson(val name: String, val bio: String)

data class LessonTerm(val term: String, val meaning: String)

data class Distractor(val option: String, val why: String)
