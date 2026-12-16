package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import com.kamwithk.ankiconnectandroid.routing.database.Entry

class JPodAudioSource : LocalAudioSource("jpod", "user_files/jpod_files") {
    override fun getSourceName(entry: Entry): String = "JPod101"
}
