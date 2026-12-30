package dev.onlychat.app.ui.chat

import dev.onlychat.app.data.prefs.PostStreamScrollMode

sealed interface ScrollAction {
    data object None : ScrollAction
    data class ScrollToBottom(val generation: Int) : ScrollAction
    data class RevealOnceWithoutFollow(val generation: Int) : ScrollAction
    data class ScrollToReplyTop(val generation: Int) : ScrollAction
}

/**
 * Single-source-of-truth state machine for chat list scroll anchoring.
 * Pure Kotlin (no Compose UI dependency) so every invariant is unit-testable.
 */
class ChatScrollAnchorController(
    autoScrollEnabled: Boolean = true,
    private val reattachDownwardDragThresholdPx: Float = 48f
) {
    var autoScrollEnabled: Boolean = autoScrollEnabled
        private set

    var stickToBottom: Boolean = autoScrollEnabled
        private set

    var userLockedThisStream: Boolean = !autoScrollEnabled
        private set

    var isPointerDown: Boolean = false
        private set

    var isScrollInProgress: Boolean = false
        private set

    var interruptGen: Int = 0
        private set

    var deliberateDownwardDragPx: Float = 0f
        private set

    var lastKnownConversationId: String? = null
        private set

    fun setAutoScrollEnabled(enabled: Boolean) {
        if (autoScrollEnabled == enabled) return
        autoScrollEnabled = enabled
        if (!enabled) {
            stickToBottom = false
            userLockedThisStream = true
            deliberateDownwardDragPx = 0f
            interruptGen++
        }
    }

    fun onConversationChanged(
        newConversationId: String?,
        isStreaming: Boolean,
        hasPendingJump: Boolean
    ): ScrollAction {
        val prevId = lastKnownConversationId
        lastKnownConversationId = newConversationId

        // Brand-new conversation was just persisted right after the user tapped Send:
        // do NOT reset follow state or trigger a redundant bottom scroll.
        if (prevId == null && newConversationId != null && isStreaming) {
            return ScrollAction.None
        }

        if (hasPendingJump) {
            onUserInterrupt()
            return ScrollAction.None
        }

        deliberateDownwardDragPx = 0f
        interruptGen++
        stickToBottom = autoScrollEnabled
        userLockedThisStream = !autoScrollEnabled
        return ScrollAction.ScrollToBottom(interruptGen)
    }

    fun onSendMessage(): ScrollAction {
        deliberateDownwardDragPx = 0f
        interruptGen++
        return if (autoScrollEnabled) {
            stickToBottom = true
            userLockedThisStream = false
            ScrollAction.ScrollToBottom(interruptGen)
        } else {
            // One-shot reveal of the newly sent user bubble; NEVER follow streaming output.
            stickToBottom = false
            userLockedThisStream = true
            ScrollAction.RevealOnceWithoutFollow(interruptGen)
        }
    }

    fun onStreamStarted(): ScrollAction {
        if (!autoScrollEnabled) {
            stickToBottom = false
            userLockedThisStream = true
            return ScrollAction.None
        }
        userLockedThisStream = false
        return if (stickToBottom && !isPointerDown && !isScrollInProgress) {
            ScrollAction.ScrollToBottom(interruptGen)
        } else {
            ScrollAction.None
        }
    }

    fun shouldFollowStreamUpdate(): Boolean {
        return autoScrollEnabled && stickToBottom && !userLockedThisStream && !isPointerDown && !isScrollInProgress
    }

    fun canExecuteFollowScroll(expectedGen: Int): Boolean {
        return autoScrollEnabled && stickToBottom && !userLockedThisStream && !isPointerDown && interruptGen == expectedGen
    }

    fun canExecuteOneShotScroll(expectedGen: Int): Boolean {
        return !isPointerDown && interruptGen == expectedGen
    }

    fun onUserPointerDownChanged(down: Boolean) {
        isPointerDown = down
        if (down) {
            // Do not permanently lock on a pure tap; only pause live pinning while touching.
            deliberateDownwardDragPx = 0f
        }
    }

    fun onScrollInProgressChanged(scrolling: Boolean) {
        isScrollInProgress = scrolling
    }

    fun onUserDrag(availableDeltaY: Float): Boolean {
        // In NestedScrollConnection.onPreScroll:
        //   available.y > 0  => finger moving down => scrolling UP toward older messages
        //   available.y < 0  => finger moving up   => scrolling DOWN toward newer messages
        if (availableDeltaY > 0.5f) {
            onUserInterrupt()
            return true
        }
        if (availableDeltaY < 0f) {
            deliberateDownwardDragPx += -availableDeltaY
        }
        return false
    }

    fun onUserDragStarted() {
        stickToBottom = false
        deliberateDownwardDragPx = 0f
        interruptGen++
    }

    fun onUserInterrupt() {
        stickToBottom = false
        userLockedThisStream = true
        deliberateDownwardDragPx = 0f
        interruptGen++
    }

    fun onScrollSettled(atBottom: Boolean) {
        isScrollInProgress = false
        if (autoScrollEnabled && !isPointerDown && atBottom && deliberateDownwardDragPx >= reattachDownwardDragThresholdPx) {
            stickToBottom = true
            userLockedThisStream = false
        } else if (!autoScrollEnabled) {
            stickToBottom = false
        }
        deliberateDownwardDragPx = 0f
    }

    fun onStreamFinished(postMode: PostStreamScrollMode): ScrollAction {
        if (userLockedThisStream || isPointerDown) {
            return ScrollAction.None
        }
        return when (postMode) {
            PostStreamScrollMode.STAY_BOTTOM -> {
                if (autoScrollEnabled && stickToBottom) {
                    ScrollAction.ScrollToBottom(interruptGen)
                } else {
                    ScrollAction.None
                }
            }
            PostStreamScrollMode.SCROLL_TO_REPLY_TOP -> {
                stickToBottom = false
                interruptGen++
                ScrollAction.ScrollToReplyTop(interruptGen)
            }
            PostStreamScrollMode.NO_EXTRA_SCROLL -> ScrollAction.None
        }
    }

    fun onClickScrollToBottomFab(): ScrollAction {
        deliberateDownwardDragPx = 0f
        interruptGen++
        userLockedThisStream = false
        stickToBottom = autoScrollEnabled
        return ScrollAction.ScrollToBottom(interruptGen)
    }

    fun onJumpToNode() {
        onUserInterrupt()
    }
}
