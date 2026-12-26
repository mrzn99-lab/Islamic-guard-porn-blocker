/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

data class Milestone(
    val days: Int,
    val label: String,
    val icon: String
)

object MilestonesManager {

    val ALL = listOf(
        Milestone(1, "First Step", "F"),
        Milestone(3, "Getting Stronger", "T"),
        Milestone(7, "One Week", "W"),
        Milestone(14, "Two Weeks", "2"),
        Milestone(30, "One Month", "M"),
        Milestone(60, "Two Months", "2M"),
        Milestone(90, "Three Months", "3M"),
        Milestone(180, "Six Months", "6M"),
        Milestone(365, "One Year", "1Y")
    )

    fun isUnlocked(currentDays: Int, days: Int): Boolean = currentDays >= days
}
