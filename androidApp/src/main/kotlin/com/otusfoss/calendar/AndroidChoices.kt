package com.otusfoss.calendar

import android.content.Context
import com.otusfoss.core.storage.SharedPreferenceValues
import com.otusfoss.core.storage.StoredChoice

// Each choice keeps its own shared preferences file and key. Changing either loses what users saved.

fun Context.themeChoice(): StoredChoice = StoredChoice(SharedPreferenceValues(this, "otus_calendar_theme"), "theme")

fun Context.firstRunChoice(): StoredChoice =
    StoredChoice(SharedPreferenceValues(this, "otus_calendar_first_run"), "first_run")

/** Whether saving an event with a reminder has already asked for notifications. */
fun Context.reminderAskChoice(): StoredChoice =
    StoredChoice(SharedPreferenceValues(this, "otus_calendar_reminder_ask"), "asked")

fun Context.animationChoice(): StoredChoice = StoredChoice(SharedPreferenceValues(this, "otus_animation"), "speed")

fun Context.fontChoice(): StoredChoice = StoredChoice(SharedPreferenceValues(this, "otus_font"), "font")

fun Context.dateFormatChoice(): StoredChoice =
    StoredChoice(SharedPreferenceValues(this, "otus_date_format"), "date_format")
