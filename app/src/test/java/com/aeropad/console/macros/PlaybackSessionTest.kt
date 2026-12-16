package com.aeropad.console.macros

import com.aeropad.console.data.db.MacroDao
import com.aeropad.console.data.db.MacroEntity
import com.aeropad.console.data.macros.MacroRepository
import com.aeropad.console.domain.HidController
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.MacroRecorder
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.*
import com.aeropad.console.model.macros.MacroSpec
import com.aeropad.console.model.macros.MacroStep
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackSessionTest {
    private class Host: HidController {
        override val state=MutableStateFlow<HidConnectionState>(HidConnectionState.Connected(RemoteDevice("A","Desktop",true)))
        val events=Channel<HidAction>(Channel.UNLIMITED)
        val textGate=CompletableDeferred<Unit>()
        val textStopped=CompletableDeferred<Unit>()
        override fun start()=Unit
        override fun stop()=Unit
        override fun connectTo(address:String)=Unit
        override fun disconnect(){state.value=HidConnectionState.Idle}
        override fun bondedDevices()=emptyList<RemoteDevice>()
        override fun send(action:HidAction){error("Macros must await their transport, not enqueue independent jobs")}
        override suspend fun playAction(action:HidAction,session:Any):Boolean {
            if(playbackSession()!==session)return false
            events.send(action)
            if(action is HidAction.TypeText){try{textGate.await()}finally{textStopped.complete(Unit)}}
            return playbackSession()===session
        }
    }
    private val repository=MacroRepository(object:MacroDao {
        override fun observeAll()=flowOf(emptyList<MacroEntity>())
        override suspend fun byId(id:Long):MacroEntity?=null
        override suspend fun upsert(macro:MacroEntity)=1L
        override suspend fun delete(macro:MacroEntity)=Unit
    })
    private fun engine(h:Host)=MacroEngine(repository,SendHidActionUseCase(h,MacroRecorder()))
    @Test fun `typing must finish before another macro key can be sent`()= runBlocking {
        withTimeout(5000){val h=Host();val engine=engine(h);engine.playSpec(MacroSpec(steps=listOf(MacroStep.TypeText("hello"),MacroStep.KeyTap(HidKeys.ENTER))))
            assertEquals(HidAction.TypeText("hello"),h.events.receive());delay(80);assertTrue(h.events.tryReceive().isFailure)
            h.textGate.complete(Unit);assertEquals(HidAction.KeyTap(HidKeys.ENTER),h.events.receive());engine.isRunning.first{!it}
        };Unit
    }
    @Test fun `stop cancels active text and no later action runs`() = runBlocking {
        withTimeout(5000){val h=Host();val engine=engine(h);engine.playSpec(MacroSpec(steps=listOf(MacroStep.TypeText("long text"),MacroStep.KeyTap(HidKeys.B))))
            h.events.receive();engine.stop();h.textStopped.await();engine.isRunning.first{!it};assertTrue(h.events.tryReceive().isFailure)
        };Unit
    }
    @Test fun `replacement releases an actual held key before starting the new sequence`() = runBlocking {
        withTimeout(5000){val h=Host();val engine=engine(h);engine.playSpec(MacroSpec(steps=listOf(MacroStep.KeyHold(HidKeys.A,ms=5000))))
            assertEquals(HidAction.KeyDown(HidKeys.A),h.events.receive());engine.playSpec(MacroSpec(steps=listOf(MacroStep.KeyTap(HidKeys.B))))
            assertEquals(HidAction.KeyRelease,h.events.receive());assertEquals(HidAction.KeyTap(HidKeys.B),h.events.receive());engine.isRunning.first{!it}
        };Unit
    }
    @Test fun `new host does not receive remainder of previous host macro`() = runBlocking {
        withTimeout(5000){val h=Host();val engine=engine(h);engine.playSpec(MacroSpec(steps=listOf(MacroStep.TypeText("a"),MacroStep.KeyTap(HidKeys.B))))
            h.events.receive();h.state.value=HidConnectionState.Connected(RemoteDevice("B","Other",true));h.textGate.complete(Unit)
            engine.isRunning.first{!it};assertTrue(h.events.tryReceive().isFailure)
        };Unit
    }
    @Test fun `plan has space for a release before adding a final hold`(){
        val sub=MacroSpec(steps=List(64){MacroStep.KeyTap(HidKeys.A)})
        val root=MacroSpec(steps=List(7){MacroStep.RunMacro(1)}+MacroStep.RunMacro(2)+MacroStep.KeyHold(HidKeys.B,ms=100))
        val plan=MacroEngine.expand(root,resolve={if(it==1L)sub else sub.copy(steps=sub.steps.take(63))})
        assertEquals(511,plan.size);assertFalse(plan.last().action is HidAction.KeyDown)
    }
}
