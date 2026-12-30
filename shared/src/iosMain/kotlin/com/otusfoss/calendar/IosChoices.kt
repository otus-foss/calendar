package com.otusfoss.calendar

import com.otusfoss.core.storage.StoredChoice
import com.otusfoss.core.storage.UserDefaultsValues

// Each choice keeps its own user defaults key. Changing one loses what users saved.

internal fun themeChoice(): StoredChoice = StoredChoice(UserDefaultsValues("otus.calendar."), "theme")

internal fun firstRunChoice(): StoredChoice = StoredChoice(UserDefaultsValues("otus.calendar."), "first_run")

internal fun animationChoice(): StoredChoice = StoredChoice(UserDefaultsValues("otus."), "animation_speed")

internal fun fontChoice(): StoredChoice = StoredChoice(UserDefaultsValues("otus."), "font")

internal fun dateFormatChoice(): StoredChoice = StoredChoice(UserDefaultsValues("otus."), "date_format")
