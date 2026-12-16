package com.aeropad.console.features

import com.aeropad.console.data.layout.LayoutSerializer
import com.aeropad.console.data.layout.StudioDocuments
import com.aeropad.console.domain.WidgetInteractor
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.MouseButton
import com.aeropad.console.model.MouseSettings
import com.aeropad.console.model.widgets.LayoutSpec
import com.aeropad.console.model.widgets.WidgetAction
import com.aeropad.console.model.widgets.WidgetSpec
import com.aeropad.console.model.widgets.WidgetType
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.findControls
import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class StudioStabilityTest {
    @Test fun `control search understands multiple words aliases and category filters`() {
        assertEquals(Routes.ANDROID,findControls(" SAMSUNG   tv ").single().route)
        assertEquals(Routes.MOUSE,findControls("touchpad mouse", "Desktop").single().route)
        assertEquals(Routes.GAMEPAD,findControls("gamepad").first().route)
        assertTrue(findControls("keyboards-which-do-not-exist").isEmpty())
        assertTrue(findControls("tv samsung", "Gaming").isEmpty())
    }
    @Test fun `layout file validation distinguishes foreign JSON from a real empty canvas`() {
        assertNull(LayoutSerializer.importedLayout("{}"));assertNull(LayoutSerializer.importedLayout("{\"name\":\"Pad\",\"controls\":[]}"))
        val empty=LayoutSpec(name="A new canvas")
        assertEquals(empty,LayoutSerializer.importedLayout(LayoutSerializer.layoutToJson(empty)))
    }
    @Test fun `ambiguous widget identities cannot be imported`() {
        val one=WidgetSpec(id="a",type=WidgetType.BUTTON)
        assertNull(LayoutSerializer.importedLayout(LayoutSerializer.layoutToJson(LayoutSpec(widgets=listOf(one,one)))))
        assertNull(LayoutSerializer.importedLayout(LayoutSerializer.layoutToJson(LayoutSpec(widgets=listOf(one.copy(id=""))))))
    }
    @Test fun `file reader accepts the limit and rejects oversized or malformed UTF8 input`() {
        val atLimit=ByteArray(StudioDocuments.LIMIT){65}
        assertEquals(atLimit.size,StudioDocuments.decode(ByteArrayInputStream(atLimit)).length)
        assertTrue(runCatching{StudioDocuments.decode(ByteArrayInputStream(atLimit+65.toByte()))}.isFailure)
        assertTrue(runCatching{StudioDocuments.decode(ByteArrayInputStream(byteArrayOf(0xC3.toByte(),0x28)))}.isFailure)
    }
    @Test fun `double tap and hold use distinct bindings including macros`() {
        val actions=mutableListOf<HidAction>();val macros=mutableListOf<Long>()
        val host=WidgetInteractor({actions+=it},{MouseSettings()},{macros+=it})
        val key=WidgetSpec("switch",WidgetType.BUTTON,action=WidgetAction.KeyTap(HidKeys.A),secondaryAction=WidgetAction.KeyTap(HidKeys.B),doubleTapAction=WidgetAction.RunMacro(19))
        host.primary(key);host.doubleTap(key);host.secondary(key)
        assertEquals(listOf(HidAction.KeyTap(HidKeys.A),HidAction.KeyTap(HidKeys.B)),actions)
        assertEquals(listOf(19L),macros)
    }
    @Test fun `custom trackpads obey tap to click and handedness without ignoring explicit bindings`() {
        val actions=mutableListOf<HidAction>();var settings=MouseSettings(leftHanded=true)
        val host=WidgetInteractor({actions+=it},{settings})
        val pad=WidgetSpec("p",WidgetType.TRACKPAD)
        host.primary(pad);host.secondary(pad);settings=settings.copy(tapToClick=false);host.primary(pad)
        host.primary(pad.copy(action=WidgetAction.KeyTap(HidKeys.SPACE)))
        assertEquals(listOf(HidAction.MouseClick(MouseButton.RIGHT),HidAction.MouseClick(MouseButton.LEFT),HidAction.KeyTap(HidKeys.SPACE)),actions)
    }
    @Test fun `two axis pan produces one coherent report from custom layouts`() {
        val actions=mutableListOf<HidAction>();val host=WidgetInteractor({actions+=it},{MouseSettings(scrollSpeed=0)})
        host.pan(30f,-30f);assertTrue(actions.isEmpty());host.pan(30f,-30f)
        assertEquals(listOf(HidAction.MouseScroll(-1,1)),actions)
    }
}
