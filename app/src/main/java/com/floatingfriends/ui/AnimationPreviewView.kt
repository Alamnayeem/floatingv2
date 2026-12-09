package com.floatingfriends.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.widget.FrameLayout
import com.floatingfriends.animation.AnimationFactory
import com.floatingfriends.data.Character
import com.floatingfriends.overlay.CharacterView
import com.floatingfriends.settings.VisualEffect
import java.util.concurrent.Executors

/** Square, self-animating preview used on cards and detail screens. */
class AnimationPreviewView(context: Context) : FrameLayout(context) {

    private val characterView = CharacterView(context)
    private val handler = Handler(Looper.getMainLooper())
    private var attached = false
    private var token = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!attached) return
            characterView.invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        clipChildren = false
        addView(characterView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    var tintColor: Int
        get() = characterView.tintColor
        set(value) { characterView.tintColor = value }

    var effect: VisualEffect
        get() = characterView.effect
        set(value) { characterView.effect = value }

    fun show(character: Character, factory: AnimationFactory) {
        token++
        val current = token
        characterView.player = null
        worker.execute {
            val player = factory.create(character)
            handler.post {
                if (current != token) {
                    player?.recycle()
                    return@post
                }
                characterView.player = player
                characterView.restartAnimation()
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        attached = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        characterView.player = null
        super.onDetachedFromWindow()
    }

    private companion object {
        val worker = Executors.newSingleThreadExecutor()
    }
}
