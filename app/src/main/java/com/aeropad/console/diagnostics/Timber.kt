package com.aeropad.console.diagnostics

import android.util.Log
import java.util.Locale

/** Local debug logging; no analytics, networking or release telemetry. */
object Timber {
    var enabled = false
    private fun write(level: Int, first: Any?, args: Array<out Any?>) {
        if (!enabled) return
        val template = if (first is Throwable) args.firstOrNull()?.toString().orEmpty() else first.toString()
        val rest = if (first is Throwable) args.drop(1).toTypedArray() else args
        val text = runCatching { String.format(Locale.ROOT,template,*rest) }.getOrDefault(template)
        Log.println(level,"AeroPad",text + if(first is Throwable) ": ${first.javaClass.simpleName}" else "")
    }
    fun d(message: Any?, vararg args: Any?) = write(Log.DEBUG,message,args)
    fun i(message: Any?, vararg args: Any?) = write(Log.INFO,message,args)
    fun w(message: Any?, vararg args: Any?) = write(Log.WARN,message,args)
    fun e(message: Any?, vararg args: Any?) = write(Log.ERROR,message,args)
}
