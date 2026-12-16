package com.aeropad.console.domain

/** On the HID executor only. A late callback from the previous host cannot
 * take over the new selection, or tear down a different live connection. */
internal class HostAttempt(private val elapsed:()->Long) {
    var target:String? = null
        private set
    private val settling=linkedMapOf<String,Long>()
    private fun prune(){val now=elapsed();settling.entries.removeAll{it.value<=now}}
    fun retire(address:String?){
        prune(); if(address==null)return
        settling[address]=elapsed()+20_000L
        while(settling.size>16)settling.remove(settling.keys.first())
    }
    fun choose(address:String){
        if(target!=address)retire(target)
        settling.remove(address);target=address
    }
    fun accepts(address:String):Boolean{prune();return address !in settling && (target==null||target==address)}
    fun established(address:String){if(target==address)target=null}
    fun cancel(active:String?=null){retire(target);retire(active);target=null}
    fun appliesToDrop(address:String,active:String?):Boolean = address==active || (active==null && target==address)
    fun clear(){target=null;settling.clear()}
}
