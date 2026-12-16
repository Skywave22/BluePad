package com.aeropad.console.domain

import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConsumer
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.model.HidSystem

/** Bluetooth commands use public keyboard/consumer usages; optional IR uses the
 * Samsung32 and NEC TV command sets. Never interprets a transmitted key as a TV ACK. */
enum class TvProfile(val label:String) {
    ANDROID("Android TV"), GOOGLE("Google TV"), SAMSUNG("Samsung"), LG("LG webOS"), FIRE("Fire TV"), GENERIC("Other TV");
    val infraredCapable get() = this == SAMSUNG || this == LG
}
enum class TvKey(val label:String,val samsung:Int,val lg:Int) {
    UP("Up",0x60,0x40),DOWN("Down",0x61,0x41),LEFT("Left",0x65,0x07),RIGHT("Right",0x62,0x06),OK("OK",0x68,0x44),
    HOME("Home",0x79,0x7C),BACK("Back",0x58,0x28),MENU("Menu",0x1A,0x43),
    POWER("Power",0x02,0x08),SOURCE("Input",0x01,0x0B),
    VOL_DOWN("Volume down",0x0B,0x03),VOL_UP("Volume up",0x07,0x02),MUTE("Mute",0x0F,0x09),
    CH_DOWN("Channel down",0x10,0x01),CH_UP("Channel up",0x12,0x00),
    PLAY("Play",0x47,0xB0),PAUSE("Pause",0x4A,0xBA),REWIND("Rewind",0x45,0x8F),FORWARD("Fast forward",0x48,0x8E);

    /** A source selector is intentionally IR-only; no invented HID equivalent. */
    fun bluetooth(profile:TvProfile):HidAction? = when(this) {
        UP -> HidAction.KeyTap(HidKeys.ARROW_UP); DOWN -> HidAction.KeyTap(HidKeys.ARROW_DOWN)
        LEFT -> HidAction.KeyTap(HidKeys.ARROW_LEFT); RIGHT -> HidAction.KeyTap(HidKeys.ARROW_RIGHT)
        OK -> HidAction.KeyTap(HidKeys.ENTER)
        BACK -> if(profile==TvProfile.SAMSUNG || profile==TvProfile.LG || profile==TvProfile.GENERIC) HidAction.KeyTap(HidKeys.ESCAPE) else HidAction.MediaTap(HidConsumer.AC_BACK)
        HOME -> HidAction.MediaTap(HidConsumer.AC_HOME); MENU -> HidAction.KeyTap(HidKeys.APPLICATION)
        VOL_UP -> HidAction.MediaTap(HidConsumer.VOLUME_UP); VOL_DOWN -> HidAction.MediaTap(HidConsumer.VOLUME_DOWN); MUTE -> HidAction.MediaTap(HidConsumer.MUTE)
        POWER -> HidAction.SystemTap(HidSystem.POWER); SOURCE -> null
        CH_UP -> HidAction.MediaTap(0x9C); CH_DOWN -> HidAction.MediaTap(0x9D)
        PLAY -> HidAction.MediaTap(0xB0); PAUSE -> HidAction.MediaTap(0xB1)
        REWIND -> HidAction.MediaTap(0xB4); FORWARD -> HidAction.MediaTap(0xB3)
    }
}

object TelevisionIr {
    const val CARRIER_HZ = 38_000
    /** Common IR code sets, not a guarantee of support for every TV model.
     * Pulse lengths in microseconds, data sent least-significant bit first. */
    fun waveform(profile: TvProfile, key: TvKey): IntArray? {
        if (!profile.infraredCapable) return null
        val samsung = profile==TvProfile.SAMSUNG
        val addr=if(samsung) 7 else 4
        val cmd=if(samsung) key.samsung else key.lg
        val bytes=intArrayOf(addr,if(samsung) addr else addr xor 255,cmd,cmd xor 255)
        return IntArray(67).also { out ->
            out[0]=if(samsung) 4500 else 9000;out[1]=4500
            for (bit in 0 until 32) {
                out[2+bit*2]=560
                out[3+bit*2]=if ((bytes[bit/8] ushr (bit%8)) and 1 == 1) 1690 else 560
            }
            out[66]=560
        }
    }
}
