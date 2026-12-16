package com.aeropad.console.features

import com.aeropad.console.domain.DeskCalculator
import com.aeropad.console.domain.HostAttempt
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidConsumer
import com.aeropad.console.model.keyboard.DefaultKeyboards
import com.aeropad.console.model.keyboard.KeySpec
import org.junit.Assert.*
import org.junit.Test

class ContinuityTest {
    private fun calc(vararg keys:String)=keys.fold(DeskCalculator()){s,k->s.key(k)}
    @Test fun `decimal arithmetic does not introduce binary floating point noise`(){
        assertEquals("0.3",calc("0",".","1","+","0",".","2","=").display)
        assertEquals("14",calc("2","+","3","×","4","=").display)
        assertEquals("1",calc("9","−","4","×","2","=").display)
    }
    @Test fun `decimal point sign and percentage work on the current operand`(){
        assertEquals("-6",calc("3","×","±","2","=").display)
        assertEquals("0.125",calc("1","2",".","5","%","=").display)
        assertEquals("0.03",calc(".",".","0","3","=").display)
    }
    @Test fun `editing an operator keeps the first number and unfinished input is recoverable`(){
        assertEquals("6",calc("8","+","−","2","=").display)
        val p=calc("8","÷","=");assertTrue(p.message.isNotEmpty());assertFalse(p.finished)
        assertEquals("4",p.key("2").key("=").display)
        assertEquals("8",calc("8","+","⌫").entry)
    }
    @Test fun `zero division never saves a bogus result`() {
        val p=calc("5","÷","0","=");assertEquals("Cannot divide by zero.",p.message);assertTrue(p.tape.isEmpty())
        assertEquals("1",p.key("⌫").key("5").key("=").display)
    }
    @Test fun `tape recall clear and continued calculations stay independent`(){
        var p=DeskCalculator();repeat(10){i->p=p.key(i.toString()).key("+").key("1").key("=")}
        assertEquals(8,p.tape.size);assertEquals("10",p.display)
        val next=p.recall(p.tape.last()).key("×").key("2").key("=");assertEquals("6",next.display)
        assertEquals("0",next.key("AC").display);assertEquals(next.tape,next.key("AC").tape)
        assertEquals(next.tape,next.key("=").tape)
    }
    @Test fun `replacing the target retires superseded host callbacks`(){
        val gate=HostAttempt{100L};gate.choose("a");gate.choose("b")
        assertFalse(gate.accepts("a"));assertTrue(gate.accepts("b"));gate.established("b")
        assertFalse(gate.appliesToDrop("a","b"));assertTrue(gate.appliesToDrop("b","b"))
    }
    @Test fun `cancel suppresses a late success but explicit retry is immediately possible`(){
        var clock=0L;val gate=HostAttempt{clock};gate.choose("first");gate.cancel()
        assertNull(gate.target);assertFalse(gate.accepts("first"));gate.choose("first");assertTrue(gate.accepts("first"))
        gate.cancel();clock=20_001L;assertTrue(gate.accepts("first"))
    }
    @Test fun `base key position and action commit together while keeping other rows intact`(){
        val board=DefaultKeyboards.fullQwerty();val q=board.findKey("q")!!
        val updated=board.applyKeyEdit("q",q.copy(label="Custom",keyCode=HidKeys.F5,colorArgb=0xffeecc11),4)
        assertEquals("q",updated.rows[2][4].id);assertEquals("Custom",updated.findKey("q")!!.label)
        assertEquals(HidKeys.F5,updated.findKey("q")!!.keyCode);assertEquals(board.rows[1],updated.rows[1]);assertEquals("Q",q.label)
    }
    @Test fun `editing the visible function binding never changes its underlying base usage`(){
        val b=DefaultKeyboards.fullQwerty();val base=b.findKey("f10")!!;val fn=b.effectiveKey(base,true)
        val updated=b.applyKeyEdit(base.id,fn.copy(label="Forward",keyCode=HidKeys.ENTER,consumerUsage=null,widthWeight=1.6f),2,true)
        assertEquals(HidKeys.F10,updated.findKey("f10")!!.keyCode);assertEquals("Forward",updated.fnOverlay["f10"]!!.label)
        assertNull(updated.fnOverlay["f10"]!!.consumerUsage);assertEquals(1.6f,updated.findKey("f10")!!.widthWeight)
    }
    @Test fun `text and media favorites are deduplicated by actual action not placeholder usage`(){
        val a=KeySpec("a","Play",HidKeys.NONE,consumerUsage=HidConsumer.PLAY_PAUSE)
        assertFalse(a.sameBinding(a.copy(consumerUsage=HidConsumer.MUTE)));assertTrue(a.sameBinding(a.copy(label="Toggle")))
        val text=a.copy(consumerUsage=null,typeText="hello");assertFalse(text.sameBinding(text.copy(typeText="world")));assertFalse(text.sameBinding(a))
    }
}
