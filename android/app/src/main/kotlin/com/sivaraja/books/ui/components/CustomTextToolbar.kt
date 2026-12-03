package com.sivaraja.books.ui.components

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

/**
 * Custom [TextToolbar] that replaces the default system selection menu with
 * just two actions: **Copy** and **Translate** (to Tamil).
 */
@Composable
fun rememberBookSRTextToolbar(
    onTranslateSelected: (String) -> Unit
): TextToolbar {
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current

    return remember(view, clipboard) {
        BookSRTextToolbar(
            view = view,
            onCopyWithText = { copyAction ->
                copyAction.invoke()
            },
            onTranslate = { copyAction ->
                val prev = clipboard.getText()?.text
                copyAction.invoke()
                val selected = clipboard.getText()?.text
                if (!selected.isNullOrBlank()) {
                    onTranslateSelected(selected)
                } else if (!prev.isNullOrBlank()) {
                    onTranslateSelected(prev)
                }
            }
        )
    }
}

private class BookSRTextToolbar(
    private val view: View,
    private val onCopyWithText: (() -> Unit) -> Unit,
    private val onTranslate: (() -> Unit) -> Unit
) : TextToolbar {
    private var actionMode: ActionMode? = null
    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        actionMode?.finish()
        status = TextToolbarStatus.Shown
        actionMode = view.startActionMode(
            object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    if (onCopyRequested != null) {
                        menu.add(0, 1, 0, "Copy")
                            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                        menu.add(0, 2, 1, "Translate")
                            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    }
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    when (item.itemId) {
                        1 -> {
                            onCopyRequested?.let { onCopyWithText(it) }
                            mode.finish()
                            return true
                        }
                        2 -> {
                            onCopyRequested?.let { onTranslate(it) }
                            mode.finish()
                            return true
                        }
                    }
                    return false
                }

                override fun onDestroyActionMode(mode: ActionMode) {
                    status = TextToolbarStatus.Hidden
                    actionMode = null
                }

                override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
                    outRect.set(
                        rect.left.toInt(),
                        rect.top.toInt(),
                        rect.right.toInt(),
                        rect.bottom.toInt()
                    )
                }
            },
            ActionMode.TYPE_FLOATING
        )
    }

    override fun hide() {
        status = TextToolbarStatus.Hidden
        actionMode?.finish()
        actionMode = null
    }
}
