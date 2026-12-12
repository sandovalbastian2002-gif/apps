package com.focusgate.app.domain.model

/** Detailed, from-scratch explanation of one question, shown on the "Aprender" screen. */
data class Lesson(
    val title: String,
    val basics: String,
    val steps: List<String>,
    val distractors: List<Distractor>,
    val remember: String
)

data class Distractor(val option: String, val why: String)
