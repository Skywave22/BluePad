package com.aeropad.console.features

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.speech.SpeechRecognizer
import com.aeropad.console.voice.VoiceInputManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class SpeechLifecycleTest {
    private fun manager()=VoiceInputManager(RuntimeEnvironment.getApplication())
    private fun recognizer():ShadowSpeechRecognizer=Shadow.extract(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    private fun words(s:String)=Bundle().apply{putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,arrayListOf(s))}
    @Test fun `finish does not destroy a recognizer before its final transcript`() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val manager=manager();manager.start("en-US",true,false);ShadowLooper.idleMainLooper()
        val r=recognizer();r.triggerOnReadyForSpeech(Bundle());manager.finish()
        assertEquals(VoiceInputManager.State.PROCESSING,manager.state.value);assertFalse(r.isDestroyed)
        r.triggerOnResults(words("a final phrase"));assertEquals("a final phrase",manager.result.value);assertTrue(r.isDestroyed)
        assertEquals(VoiceInputManager.State.IDLE,manager.state.value)
    }
    @Test fun `cancel ignores delayed callbacks and cannot restart the microphone`() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val manager=manager();manager.start("",true,true);ShadowLooper.idleMainLooper();val r=recognizer()
        manager.stop();r.triggerOnResults(words("late result"));r.triggerOnRmsChanged(8f)
        assertNull(manager.result.value);assertEquals(0f,manager.rmsDb.value);assertEquals(VoiceInputManager.State.IDLE,manager.state.value)
    }
    @Test fun `on-device only does not fall back when unavailable`() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        val manager=manager();manager.start("",true,false)
        assertEquals(VoiceInputManager.State.IDLE,manager.state.value);assertTrue(manager.error.value?.message?.contains("On-device")==true)
    }
}
