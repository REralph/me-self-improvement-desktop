package com.example.a2desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult

/** Every piece of text on this scene's screen, as the screen itself would read it out. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ImageComposeScene.texts(): List<String> {
    val found = mutableListOf<String>()
    fun walk(node: SemanticsNode) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { found += it.text }
        node.children.forEach(::walk)
    }
    semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
    return found
}

/** Is any text on screen that starts with [start] cut off (wider or taller than the room it was given)? Null: there is no such text. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ImageComposeScene.isCutOff(start: String): Boolean? {
    var answer: Boolean? = null
    fun walk(node: SemanticsNode) {
        if (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(start) } == true) {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            // (hasVisualOverflow says yes for any one-line text narrower than the room it was offered, so the width the words need is compared with the width they got.)
            layouts.forEach { answer = answer == true || it.multiParagraph.maxIntrinsicWidth > it.size.width + 0.5f || it.didOverflowHeight }
        }
        node.children.forEach(::walk)
    }
    semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
    return answer
}

/** Every piece of text on this scene's screen with the box it is drawn in. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ImageComposeScene.textBoxes(): List<Pair<String, Rect>> {
    val found = mutableListOf<Pair<String, Rect>>()
    fun walk(node: SemanticsNode) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { found += it.text to node.boundsInRoot }
        node.children.forEach(::walk)
    }
    semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
    return found
}

