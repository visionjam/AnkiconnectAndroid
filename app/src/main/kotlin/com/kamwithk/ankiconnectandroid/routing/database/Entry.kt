package com.kamwithk.ankiconnectandroid.routing.database

/** One row of the imported local-audio `entries` table. */
data class Entry(
    val id: Int,
    val expression: String,
    val reading: String?,
    val source: String,
    val speaker: String?,
    val display: String?,
    val file: String,
)
