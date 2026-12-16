package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import com.kamwithk.ankiconnectandroid.routing.database.Entry

class JPodAltAudioSource : LocalAudioSource("jpod_alternate", "user_files/jpod_alternate_files") {
    override fun getSourceName(entry: Entry): String = "JPod101 Alt"
}
