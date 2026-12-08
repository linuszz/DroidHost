package com.droidhost.launcher.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.semantics.SemanticsPropertyReceiver

/**
 * Hides a subtree from the semantics tree without touching the modifier chain.
 *
 * Every settings tab stays in the composition, so a switch only changes which one is
 * visible. Swapping the modifier instead (clearAndSetSemantics on the hidden tab only)
 * changes the chain, and Compose measures the page from scratch when that happens: the page
 * had already been measured, and the chain change throws that away.
 *
 * The same node therefore stays on every tab and only flips whether it clears the
 * descendants, which is what clearAndSetSemantics does to a hidden page.
 */
internal fun Modifier.hideSemanticsWhen(hidden: Boolean): Modifier =
    this then HideSemanticsElement(hidden)

private class HideSemanticsElement(private val hidden: Boolean) :
    ModifierNodeElement<HideSemanticsNode>() {
    override fun create() = HideSemanticsNode()
    override fun update(node: HideSemanticsNode) = node.setHidden(hidden)
    override fun equals(other: Any?): Boolean =
        other is HideSemanticsElement && other.hidden == hidden
    override fun hashCode(): Int = hidden.hashCode()
}

private class HideSemanticsNode : Modifier.Node(), SemanticsModifierNode {
    private var hidden = false

    override val shouldClearDescendantSemantics: Boolean get() = hidden

    override fun SemanticsPropertyReceiver.applySemantics() = Unit

    fun setHidden(value: Boolean) {
        if (hidden == value) return
        hidden = value
        invalidateSemantics()
    }
}
