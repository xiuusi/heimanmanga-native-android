package io.xiuusi.heimanmanga.ui.reader

import android.view.KeyEvent

class ReaderVolumeKeyController {
    private var handler: ((keyCode: Int, action: Int) -> Boolean)? = null

    fun register(handler: (keyCode: Int, action: Int) -> Boolean) {
        this.handler = handler
    }

    fun unregister() {
        handler = null
    }

    fun dispatch(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP &&
            event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            return false
        }
        return handler?.invoke(event.keyCode, event.action) ?: false
    }
}
