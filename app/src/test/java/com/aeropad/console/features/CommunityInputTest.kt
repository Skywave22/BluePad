package com.aeropad.console.features

import com.aeropad.console.domain.BoardContacts
import com.aeropad.console.domain.BoardInput
import com.aeropad.console.domain.TelevisionIr
import com.aeropad.console.domain.TrackpadEngine
import com.aeropad.console.domain.TvKey
import com.aeropad.console.domain.TvProfile
import com.aeropad.console.hid.CharToHidMapper
import com.aeropad.console.hid.HidDescriptors
import com.aeropad.console.hid.HidReportBuilder
import com.aeropad.console.hid.ReportPool
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.model.MouseSettings
import com.aeropad.console.model.TouchContact
import com.aeropad.console.model.keyboard.DefaultKeyboards
import com.aeropad.console.model.keyboard.KeyboardLayoutSpec
import org.junit.Assert.*
import org.junit.Test

/** Wire-level regressions for the concrete requests in upstream issues #1 and #2. */
class CommunityInputTest {
    @Test fun `every shifted number has matching legend and HID output`() {
        val board=DefaultKeyboards.fullQwerty()
        "1234567890".zip("!@#$%^&*()").forEach { (digit,symbol)->
            val key=board.findKey(digit.toString())!!
            assertEquals(symbol.toString(),BoardInput.legend(key,HidModifiers.LEFT_SHIFT.toInt(),false))
            assertEquals(symbol.toString(),BoardInput.legend(key,HidModifiers.RIGHT_SHIFT.toInt(),true))
            assertEquals(digit.toString(),BoardInput.legend(key,0,true))
            val sent=CharToHidMapper.map(symbol)!!
            assertEquals(sent.key,key.keyCode)
            assertEquals(sent.modifiers,BoardInput.modifiers(key.keyCode,HidModifiers.LEFT_SHIFT.toInt(),false))
        }
    }
    @Test fun `Caps reverses shifted letters without rewriting shortcut identity`() {
        val q=DefaultKeyboards.fullQwerty().findKey("q")!!
        assertEquals("Q",BoardInput.legend(q,0,true))
        assertEquals("q",BoardInput.legend(q,0x20,true))
        // Modifiers for Ctrl+Shift+Q, Ctrl+Q and Alt+Q are literal chords.
        for (mask in listOf(0x23, 0x01, 0x04)) {
            assertEquals(mask,BoardInput.modifiers(q.keyCode,mask,true).toInt())
        }
    }
    @Test fun `all printable symbol keys emit the character on their keycap`() {
        KeyboardLayoutSpec.SYMBOL_ROWS.flatten().filterNot { it.keyCode==HidKeys.BACKSPACE }.forEach { k->
            val stroke=CharToHidMapper.map(k.label.single())!!
            assertEquals(k.label,stroke.key,k.keyCode);assertEquals(k.label,stroke.modifiers,k.modifiers)
        }
    }
    @Test fun `releasing one finger does not release the rest of a chord`() {
        val c=BoardContacts();c.press("ctrl",0,HidModifiers.LEFT_CTRL);c.press("shift",0,HidModifiers.LEFT_SHIFT);c.press("w",HidKeys.W,0);c.press("s",HidKeys.S,0)
        assertEquals(HidAction.KeyboardFrame(3,listOf(HidKeys.W,HidKeys.S)),c.frame())
        c.release("w");c.release("shift");assertEquals(HidAction.KeyboardFrame(1,listOf(HidKeys.S)),c.frame())
        c.clear();assertEquals(HidAction.KeyboardFrame(),c.frame())
    }
    @Test fun `ctrl alt delete composes the exact chord upstream issue 1 reported`() {
        // Upstream issue #1: "Key Combination is not working". The chord must
        // reach the host as modifier byte Ctrl|Alt plus the Delete usage.
        val c=BoardContacts()
        c.press("ctrl",0,HidModifiers.LEFT_CTRL)
        c.press("alt",0,HidModifiers.LEFT_ALT)
        c.press("del",HidKeys.DELETE,0)
        val frame=c.frame()
        assertEquals((HidModifiers.LEFT_CTRL.toInt() or HidModifiers.LEFT_ALT.toInt()).toByte(),frame.modifiers)
        assertEquals(listOf(HidKeys.DELETE),frame.keys)
        c.release("ctrl");c.release("alt");c.release("del")
        assertEquals(HidAction.KeyboardFrame(),c.frame())
    }
    @Test fun `keyboard report packs the modifier byte first on the wire`() {
        // The HID report itself must lead with Ctrl|Alt, then the reserved
        // byte, then the usage — this is the byte order hosts parse.
        val mods=(HidModifiers.LEFT_CTRL.toInt() or HidModifiers.LEFT_ALT.toInt()).toByte()
        val payload=HidReportBuilder.keyboard(mods,listOf(HidKeys.DELETE))
        assertEquals(HidDescriptors.SIZE_KEYBOARD,payload.size)
        assertEquals(mods,payload[0])
        assertEquals(0.toByte(),payload[1])
        assertEquals(HidKeys.DELETE,payload[2])
    }
    @Test fun `rollover is bounded and duplicate bindings have independent releases`() {
        val c=BoardContacts();(1..8).forEach {c.press("key$it",(it+3).toByte(),0)}
        assertEquals(6,c.frame().keys.size);c.press("copy",HidKeys.A,0);c.release("key1");(2..8).forEach{c.release("key$it")};assertEquals(listOf(HidKeys.A),c.frame().keys)
    }
    @Test fun `host Caps LED affects plain letters not punctuation or shortcut chords`() {
        assertEquals(2,BoardInput.forHost(HidKeys.A,0,true).toInt())
        assertEquals(0,BoardInput.forHost(HidKeys.A,HidModifiers.RIGHT_SHIFT,true).toInt())
        assertEquals(0,BoardInput.forHost(HidKeys.A,0,false).toInt())
        assertEquals(2,BoardInput.forHost(HidKeys.NUM_1,2,true).toInt())
        assertEquals(1,BoardInput.forHost(HidKeys.C,1,true).toInt())
        assertEquals(3,BoardInput.forHost(HidKeys.C,3,true).toInt())
    }
    @Test fun `live Caps does not shift a digit added to a held letter`() {
        val c=BoardContacts();c.press("a",HidKeys.A,0)
        assertEquals(2,c.frame(caps=true).modifiers.toInt());c.press("1",HidKeys.NUM_1,0)
        assertEquals(0,c.frame(caps=true).modifiers.toInt());c.release("1")
        assertEquals(listOf(HidKeys.A),c.frame().keys);assertEquals(2,c.frame(true).modifiers.toInt())
    }
    @Test fun `coalesced movement preserves travel across signed byte limits`() {
        val moves=mutableListOf<Pair<Int,Int>>()
        HidReportBuilder.relativeSteps(342,-148){x,y->moves+=x to y}
        assertEquals(3,moves.size);assertTrue(moves.all{it.first in -127..127 && it.second in -127..127})
        assertEquals(342,moves.sumOf{it.first});assertEquals(-148,moves.sumOf{it.second})
        var count=0;HidReportBuilder.relativeSteps(Int.MIN_VALUE,Int.MAX_VALUE){_,_->count++};assertEquals(64,count)
    }
    @Test fun `a transient right click survives movement without dropping drag lock`() {
        val buttons=com.aeropad.console.hid.MouseButtonTracker();val left=com.aeropad.console.model.MouseButton.LEFT;val right=com.aeropad.console.model.MouseButton.RIGHT
        buttons.onDown(left);buttons.beginTap(right)
        assertEquals(3,HidReportBuilder.mouse(buttons.currentByte,5,2)[0].toInt())
        buttons.endTap(right);assertEquals(1,buttons.currentByte.toInt())
        buttons.beginTap(left);buttons.onUp(left);assertEquals(1,buttons.currentByte.toInt());buttons.endTap(left);assertFalse(buttons.hasHeldButtons)
    }
    @Test fun `a new host cannot inherit an old touch latency measurement`() {
        val tracker=com.aeropad.console.domain.ConnectionHealthTracker();tracker.markConnected();tracker.onTouchSubmitted(100,106)
        assertEquals(6L,tracker.snapshot().touchToSubmitMs);tracker.markDisconnected();tracker.markConnected();assertNull(tracker.snapshot().touchToSubmitMs)
    }
    @Test fun `pan and vertical wheel carry and inversion are independent`() {
        val pad=TrackpadEngine { MouseSettings(scrollSpeed=0,invertScroll=true) }
        assertEquals(0,pad.pan(30f));assertEquals(0,pad.scroll(30f));assertEquals(-1,pad.pan(30f));assertEquals(0,pad.scroll(0f));assertEquals(-1,pad.scroll(30f))
        assertArrayEquals(byteArrayOf(3,0,0,-2,127),ReportPool.withPan(HidReportBuilder.mouse(3,0,0,-2),400))
    }
    @Test fun `two contacts preserve IDs coords and individual liftoff`() {
        val f=HidReportBuilder.touchFrame(listOf(TouchContact(1,true,1f,0f),TouchContact(0,false,0f,1f)))
        assertArrayEquals(byteArrayOf(3,1,-1,127,0,0,0,0,0,0,-1,127,2),f)
        assertEquals(0,HidReportBuilder.touchFrame(emptyList()).last().toInt())
    }
    private fun bits(d:ByteArray,tag:Int,id:Int):Int {
        var pos=0;var size=0;var count=0;var report=0;var total=0
        while(pos<d.size){val p=d[pos++].toInt() and 255;val n=(p and 3).let{if(it==3)4 else it};var value=0;repeat(n){i->value=value or ((d[pos++].toInt() and 255) shl (i*8))}
            when(p and 252){0x74->size=value;0x94->count=value;0x84->report=value;tag->if(report==id)total+=size*count}}
        return total
    }
    @Test fun `advertised report lengths agree with real extended and legacy payloads`() {
        assertEquals(32,bits(HidDescriptors.LEGACY,0x80,2));assertEquals(40,bits(HidDescriptors.COMBINED,0x80,2))
        assertEquals(0,bits(HidDescriptors.LEGACY,0x80,6));assertEquals(HidDescriptors.SIZE_TOUCH_FRAME*8,bits(HidDescriptors.COMBINED,0x80,6))
        assertEquals(8,bits(HidDescriptors.COMBINED,0xB0,6));assertEquals(56,bits(HidDescriptors.LEGACY,0x80,5));assertEquals(72,bits(HidDescriptors.COMBINED,0x80,5))
    }
    @Test fun `TV profiles use navigation keys and do not pretend to support HID source selection`() {
        TvProfile.entries.forEach { assertEquals(HidAction.KeyTap(HidKeys.ARROW_UP),TvKey.UP.bluetooth(it));assertEquals(HidAction.KeyTap(HidKeys.ENTER),TvKey.OK.bluetooth(it));assertNull(TvKey.SOURCE.bluetooth(it)) }
        assertEquals(HidAction.KeyTap(HidKeys.ESCAPE),TvKey.BACK.bluetooth(TvProfile.LG));assertNotEquals(TvKey.BACK.bluetooth(TvProfile.LG),TvKey.BACK.bluetooth(TvProfile.GOOGLE))
    }
    @Test fun `infrared packets use the proper leader address command and inverse`() {
        for(p in listOf(TvProfile.SAMSUNG,TvProfile.LG))for(k in TvKey.entries){val pattern=TelevisionIr.waveform(p,k)!!;assertEquals(67,pattern.size);assertTrue(pattern.all{it>0});assertEquals(if(p==TvProfile.LG)9000 else 4500,pattern.first());val bytes=IntArray(4)
            repeat(32){i->assertEquals(560,pattern[2+i*2]);if(pattern[3+i*2]==1690)bytes[i/8]=bytes[i/8] or (1 shl(i%8))}
            assertEquals(if(p==TvProfile.SAMSUNG)7 else 4,bytes[0]);assertEquals(if(p==TvProfile.SAMSUNG)7 else 251,bytes[1]);assertEquals(if(p==TvProfile.SAMSUNG)k.samsung else k.lg,bytes[2]);assertEquals(255,bytes[2] xor bytes[3]);assertEquals(560,pattern.last())
        }
        assertNull(TelevisionIr.waveform(TvProfile.FIRE,TvKey.HOME))
    }
}
