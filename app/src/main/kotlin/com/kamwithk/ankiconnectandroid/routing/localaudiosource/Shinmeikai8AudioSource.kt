package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import com.kamwithk.ankiconnectandroid.routing.database.Entry

class Shinmeikai8AudioSource : LocalAudioSource("shinmeikai8", "user_files/shinmeikai8_files") {
    override fun getSourceName(entry: Entry): String = "SMK8 ${entry.display}"
}
