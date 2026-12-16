package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import com.kamwithk.ankiconnectandroid.routing.database.Entry

class NHK16AudioSource : LocalAudioSource("nhk16", "user_files/nhk16_files") {
    override fun getSourceName(entry: Entry): String = "NHK16 ${entry.display}"
}
