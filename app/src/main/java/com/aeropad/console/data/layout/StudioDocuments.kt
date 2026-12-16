package com.aeropad.console.data.layout

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.IOException

/** Shared bounded UTF-8 file exchange for layouts, pad profiles and diagnostics. */
object StudioDocuments {
    const val LIMIT=2*1024*1024
    internal fun decode(input:InputStream):String {
        val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(true){val n=input.read(buffer);if(n<0)break
            require(out.size()+n<=LIMIT){"This file is too large. Choose a file smaller than 2 MB."}
            out.write(buffer,0,n)
        }
        return out.toByteArray().decodeToString(throwOnInvalidSequence=true)
    }
    suspend fun read(resolver:ContentResolver,uri:Uri):String=withContext(Dispatchers.IO){
        resolver.openInputStream(uri)?.use {decode(it)} ?: throw IOException("This file could not be opened.")
    }
    suspend fun write(resolver:ContentResolver,uri:Uri,content:String)=withContext(Dispatchers.IO){
        resolver.openOutputStream(uri,"wt")?.use {it.write(content.toByteArray(Charsets.UTF_8))} ?: throw IOException("This location is not writable.")
    }
}
