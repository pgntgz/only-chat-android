package dev.onlychat.app

import dev.onlychat.app.data.prefs.FontPackCatalog
import dev.onlychat.app.data.prefs.PostStreamScrollMode
import dev.onlychat.app.data.prefs.StreamingIndicatorSkin
import dev.onlychat.app.ui.chat.ChatScrollAnchorController
import dev.onlychat.app.ui.chat.ScrollAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V150ScrollAndM3ETest {

    @Test
    fun autoScrollDisabledNeverFollowsStreamingOrFinish() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = false)
        assertFalse(controller.stickToBottom)
        assertFalse(controller.shouldFollowStreamUpdate())

        val sendAction = controller.onSendMessage()
        assertTrue(sendAction is ScrollAction.RevealOnceWithoutFollow)
        assertFalse(controller.stickToBottom)
        assertFalse(controller.shouldFollowStreamUpdate())

        // Brand-new conversation persisted while streaming must NOT re-trigger scroll.
        assertEquals(
            ScrollAction.None,
            controller.onConversationChanged(newConversationId = "conv-1", isStreaming = true, hasPendingJump = false)
        )
        assertEquals(ScrollAction.None, controller.onStreamStarted())
        assertFalse(controller.shouldFollowStreamUpdate())

        // Even deliberate downward drag settled at bottom must NEVER enable follow while setting is OFF.
        controller.onUserDrag(-200f)
        controller.onScrollSettled(atBottom = true)
        assertFalse(controller.stickToBottom)
        assertFalse(controller.shouldFollowStreamUpdate())

        assertEquals(ScrollAction.None, controller.onStreamFinished(PostStreamScrollMode.STAY_BOTTOM))
    }

    @Test
    fun disablingAutoScrollMidStreamStopsFollowingImmediately() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true)
        val startGen = (controller.onSendMessage() as ScrollAction.ScrollToBottom).generation
        assertTrue(controller.canExecuteFollowScroll(startGen))

        controller.setAutoScrollEnabled(false)
        assertFalse(controller.stickToBottom)
        assertFalse(controller.canExecuteFollowScroll(startGen))
        assertFalse(controller.shouldFollowStreamUpdate())
        assertEquals(ScrollAction.None, controller.onStreamFinished(PostStreamScrollMode.STAY_BOTTOM))
    }

    @Test
    fun upwardUserDragLocksStreamAndSmallReboundDoesNotRelatch() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true)
        val sendGen = (controller.onSendMessage() as ScrollAction.ScrollToBottom).generation
        assertTrue(controller.canExecuteFollowScroll(sendGen))

        // User scrolls up to read older messages.
        assertTrue(controller.onUserDrag(availableDeltaY = 12f))
        assertFalse(controller.stickToBottom)
        assertTrue(controller.userLockedThisStream)
        assertFalse(controller.canExecuteFollowScroll(sendGen))

        // Small -6px rebound near bottom must NOT silently re-attach follow!
        controller.onUserDrag(availableDeltaY = -6f)
        controller.onScrollSettled(atBottom = true)
        assertFalse(controller.stickToBottom)
        assertTrue(controller.userLockedThisStream)
        assertEquals(ScrollAction.None, controller.onStreamFinished(PostStreamScrollMode.STAY_BOTTOM))
    }

    @Test
    fun deliberateDownwardDragToBottomReattachesWhenAutoScrollEnabled() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true, reattachDownwardDragThresholdPx = 48f)
        controller.onSendMessage()
        controller.onUserDrag(availableDeltaY = 20f)
        assertFalse(controller.stickToBottom)

        controller.onUserDrag(availableDeltaY = -64f)
        controller.onScrollSettled(atBottom = true)
        assertTrue(controller.stickToBottom)
        assertFalse(controller.userLockedThisStream)
        assertTrue(controller.shouldFollowStreamUpdate())
    }

    @Test
    fun brandNewConversationCreationDoesNotResetInterruptedState() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true)
        controller.onSendMessage()
        controller.onUserInterrupt()
        val genAfterInterrupt = controller.interruptGen

        val action = controller.onConversationChanged("new-conv-id", isStreaming = true, hasPendingJump = false)
        assertEquals(ScrollAction.None, action)
        assertEquals(genAfterInterrupt, controller.interruptGen)
        assertFalse(controller.stickToBottom)
        assertTrue(controller.userLockedThisStream)
    }

    @Test
    fun streamFinishReplyTopOnlyTriggersWhenNotUserLocked() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true)
        controller.onSendMessage()
        val finishAction = controller.onStreamFinished(PostStreamScrollMode.SCROLL_TO_REPLY_TOP)
        assertTrue(finishAction is ScrollAction.ScrollToReplyTop)
        assertFalse(controller.stickToBottom)

        // When user manually interrupted, reply-top scroll must NOT yank the viewport.
        controller.onSendMessage()
        controller.onUserInterrupt()
        assertEquals(ScrollAction.None, controller.onStreamFinished(PostStreamScrollMode.SCROLL_TO_REPLY_TOP))
    }

    @Test
    fun fabAndJumpToNodeBehaveDeterministically() {
        val controller = ChatScrollAnchorController(autoScrollEnabled = true)
        controller.onSendMessage()
        controller.onJumpToNode()
        assertFalse(controller.stickToBottom)
        assertTrue(controller.userLockedThisStream)

        val fabAction = controller.onClickScrollToBottomFab()
        assertTrue(fabAction is ScrollAction.ScrollToBottom)
        assertTrue(controller.stickToBottom)
        assertFalse(controller.userLockedThisStream)
    }

    @Test
    fun m3eSkinAndVariableFontCatalogIntegrity() {
        assertEquals(StreamingIndicatorSkin.M3E_MORPH, StreamingIndicatorSkin.entries.first())
        val vf = FontPackCatalog.findById("noto_sans_sc_vf")
        assertNotNull(vf)
        assertTrue(vf!!.isVariableFont)
        assertTrue(vf.supportsNativeBold)
        assertTrue(vf.supportsOpenTypeChws)
        assertEquals(FontPackCatalog.SOURCE_HAN_SANS_SC_VF, FontPackCatalog.UI_PACKS.first())
    }
}
