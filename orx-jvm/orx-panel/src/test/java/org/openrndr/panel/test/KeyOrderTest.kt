package org.openrndr.panel.test

import org.openrndr.KEYNAME_ESCAPE
import org.openrndr.KEYNAME_SPACEBAR
import org.openrndr.KEY_ESCAPE
import org.openrndr.KEY_SPACEBAR
import org.openrndr.KeyEvent
import org.openrndr.KeyEventType
import org.openrndr.panel.elements.TextArea
import org.openrndr.panel.elements.textArea
import kotlin.test.Test
import kotlin.test.assertEquals

/** the panel hears the keys first, also when the program or an extension such as Screenshots listened before it */
class KeyOrderTest : PanelTestFixture() {
    @Test
    fun `keys typed into a text area do not reach a listener that was installed before the panel`() {
        val heard = mutableListOf<String>()
        // like Screenshots, installed before the panel: it leaves the keys that were cancelled alone
        program.keyboard.keyDown.listen { if (!it.propagationCancelled) heard.add(it.name) }
        lateinit var area: TextArea
        val cm = panel { layout { area = textArea { } } }
        cm.keyboardInput.requestFocus(area)

        fun down(key: Int, name: String) {
            program.keyboard.keyDown.trigger(KeyEvent(KeyEventType.KEY_DOWN, key, name, emptySet()))
            program.keyboard.keyDown.deliver()
        }
        down(KEY_SPACEBAR, KEYNAME_SPACEBAR)
        assertEquals(emptyList(), heard, "space types into the area")
        down(KEY_ESCAPE, KEYNAME_ESCAPE)
        assertEquals(listOf(KEYNAME_ESCAPE), heard, "escape is left to the program")
    }
}
