package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import com.kamwithk.ankiconnectandroid.routing.database.Entry

class ForvoAudioSource : LocalAudioSource("forvo", "user_files/forvo_files") {
    override fun getSourceName(entry: Entry): String = "Forvo (${entry.speaker})"
}
