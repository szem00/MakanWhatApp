package com.budgetapp.voiceexpense.domain

import com.budgetapp.voiceexpense.data.Category
import java.time.LocalTime

val MEALS = listOf(Category.BREAKFAST, Category.LUNCH, Category.DINNER, Category.SUPPER)

/** Meals run a little early or late, so each window stretches this far either way. */
private const val WINDOW_SLACK_MINUTES = 30L

/** The plan's meal windows. They leave 15:00 to 17:00 without a meal, so that gap is [Category.OTHER]. */
fun inferMealCategory(time: LocalTime): Category = when (time.hour) {
    in 3..10 -> Category.BREAKFAST
    in 11..14 -> Category.LUNCH
    in 15..16 -> Category.OTHER
    in 17..20 -> Category.DINNER
    else -> Category.SUPPER
}

/** Whether [now] is about when people eat [category], so someone logging it is likely still there. */
fun isAboutMealTime(category: Category, now: LocalTime): Boolean =
    category in MEALS && listOf(-WINDOW_SLACK_MINUTES, 0L, WINDOW_SLACK_MINUTES).any {
        inferMealCategory(now.plusMinutes(it)) == category
    }
