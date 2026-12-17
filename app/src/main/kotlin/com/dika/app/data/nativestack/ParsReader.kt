package com.dika.app.data.nativestack

import com.dika.app.data.remote.DiParsData

interface ParsReader {
    suspend fun fetch(): DiParsData?
}
