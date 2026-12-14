package org.openrndr.panel

import io.github.oshai.kotlinlogging.KotlinLogging
import org.openrndr.*
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.*
import org.openrndr.events.Event
import org.openrndr.math.Matrix44
import org.openrndr.math.Vector2
import org.openrndr.panel.document.Document
import org.openrndr.panel.elements.*
import org.openrndr.panel.layout.Layouter
import org.openrndr.panel.style.*
import org.openrndr.panel.style.Display
import org.openrndr.shape.Rectangle
import org.w3c.dom.Node
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

private val logger = KotlinLogging.logger {}

private val isMac = System.getProperty("os.name").lowercase().contains("mac")

class ControlManager : Extension {


    var mousePosition = Vector2.INFINITY

    var document: Document? = null
        set(value) {
            if (field !== value) {
                field = value
                body = value?.body
                layouter = value?.layouter
                value?.body?.controlManager = this
            }
        }

    var body: Element? = null
    var layouter: Layouter? = null

    val fontManager = FontManager()
    lateinit var window: Window

    lateinit var program: Program
    override var enabled: Boolean = true

    var contentScale = 1.0
    var renderTarget: RenderTarget? = null

    init {
        fontManager.register("default", resourceUrl("/fonts/Roboto-Regular.ttf"))
        fontManager.register("default", resourceUrl("/fonts/Roboto-Medium.ttf"), weight = 500)
//        layouter.styleSheets.addAll(defaultStyles().flatMap { it.flatten() })
    }

    class DropInput {
        var target: Element? = null
        fun drop(event: DropEvent) {
            target?.drop?.dropped?.trigger(event)
        }
    }

    val dropInput = DropInput()


    private val focusWithin = ElementPseudoClass("focus-within")

    inner class KeyboardInput {
        private var lastTarget: Element? = null
        /** true while the focus moves by the keyboard, the focused element is then `focus-visible` */
        private var focusByKeyboard = false

        var target: Element? = null
            set(value) {
                if (value !== field) {
                    for (pseudoClass in listOf(active, focus, focusVisible)) field?.pseudoClasses?.remove(pseudoClass)
                    // the element with the focus and its ancestors are :focus-within
                    field?.let { old -> generateSequence(old) { it.parent }.forEach { it.pseudoClasses.remove(focusWithin) } }
                    value?.let { new -> generateSequence(new) { it.parent }.forEach { it.pseudoClasses.add(focusWithin) } }
                    field?.keyboard?.focusLost?.trigger(FocusEvent())
                    value?.keyboard?.focusGained?.trigger(FocusEvent())
                    field = value
                    field?.pseudoClasses?.add(active)
                    field?.pseudoClasses?.add(focus)
                    if (focusByKeyboard) {
                        field?.pseudoClasses?.add(focusVisible)
                        // a control that the keyboard moves to is scrolled into view
                        field?.scrollIntoView(margin = 4.0)
                    }
                    value?.let {
                        lastTarget = it
                    }
                }
            }

        fun press(event: KeyEvent) {
            // escape closes the dialog that is open
            if (event.key == KEY_ESCAPE && dialogs.isNotEmpty() && openMenu?.parent == null) {
                dialogs.last().close()
                event.cancelPropagation()
                checkForManualRedraw()
                return
            }
            // escape stops picking a color
            if (event.key == KEY_ESCAPE && pickingColor) {
                colorPicking.onPick = null
                cursorPending = true
                event.cancelPropagation()
                window.requestDraw()
                return
            }
            // the keyboard moves through the open menu: up and down through its items, right into a submenu or to the
            // next menu of a menu bar, left back, enter calls the item, escape closes the innermost menu
            currentMenu?.let { top ->
                val menu = top.innermost
                val bar = (top.opener as? MenuTitle)?.bar
                val handled = when (event.key) {
                    KEY_ARROW_DOWN -> { menu.moveHighlight(1); true }
                    KEY_ARROW_UP -> { menu.moveHighlight(-1); true }
                    KEY_ARROW_RIGHT -> menu.enterSubmenu() || bar?.step(top, 1) == true
                    KEY_ARROW_LEFT -> menu.parentMenu?.let { it.closeSubmenu(); true } ?: (bar?.step(top, -1) == true)
                    KEY_ENTER, KEY_SPACEBAR -> { menu.activate(); true }
                    KEY_ESCAPE -> {
                        menu.parentMenu?.closeSubmenu() ?: run { top.dismiss(); openMenu = null }
                        true
                    }
                    else -> false
                }
                if (handled) {
                    event.cancelPropagation()
                    checkForManualRedraw()
                    window.requestDraw()
                    return
                }
            }
            // F10 opens the first menu of the menu bar, and alt with the first letter of its title a menu, but on macOS
            if (currentMenu == null) {
                val bar = body?.let { b -> var found: MenuBar? = null; b.visit { if (found == null && this is MenuBar) found = this }; found }
                val title = when {
                    bar == null -> null
                    event.name == "f10" && event.modifiers.isEmpty() -> bar.children.filterIsInstance<MenuTitle>().firstOrNull()
                    !isMac && event.modifiers == setOf(KeyModifier.ALT) && event.name.length == 1 -> bar.titleFor(event.name[0])
                    else -> null
                }
                if (bar != null && title != null) {
                    bar.openWithKeyboard(title)
                    event.cancelPropagation()
                    checkForManualRedraw()
                    window.requestDraw()
                    return
                }
            }
            target?.let {
                if (it.isHidden()) {
                    return
                }
                var current: Element? = it
                while (current != null) {
                    if (!event.propagationCancelled) {
                        current.keyboard.pressed.trigger(event)
                    }
                    current = current.parent
                }
                checkForManualRedraw()
            }

            // escape that the element with the focus leaves alone closes the last popover
            if (!event.propagationCancelled && event.key == KEY_ESCAPE && dialogs.isEmpty() && dismissLastPopover()) {
                event.cancelPropagation()
                checkForManualRedraw()
                window.requestDraw()
                return
            }
            if (!event.propagationCancelled) {
                if (event.key == KEY_TAB) {
                    // the keyboard focus stays in the dialog that is open
                    val scope = dialogs.lastOrNull()?.box ?: body
                    val focusableControls = scope?.findAllVisible { it.handlesKeyboardFocus } ?: emptyList()

                    val index = target?.let { focusableControls.indexOf(it) }
                        ?: lastTarget?.let { focusableControls.indexOf(it) } ?: -1
                    if (focusableControls.isNotEmpty()) {
                        focusByKeyboard = true
                        target = if (target != null) {
                            if (KeyModifier.SHIFT in event.modifiers) {
                                focusableControls[(index - 1).mod(focusableControls.size)]
                            } else {
                                focusableControls[(index + 1).mod(focusableControls.size)]
                            }
                        } else {
                            lastTarget ?: focusableControls[0]
                        }
                        focusByKeyboard = false
                    }
                }
            }
        }

        fun release(event: KeyEvent) {
            if (target?.isHidden() == true) {
                return
            }

            target?.keyboard?.released?.trigger(event)
            if (target != null) {
                checkForManualRedraw()
            }
        }

        fun repeat(event: KeyEvent) {
            if (target?.isHidden() == true) {
                return
            }

            target?.keyboard?.repeated?.trigger(event)
            if (target != null) {
                checkForManualRedraw()
            }
        }

        fun character(event: CharacterEvent) {
            // typing in an open menu moves to the next item that starts with the character
            currentMenu?.let {
                it.innermost.typeAhead(event.character)
                event.cancelPropagation()
                checkForManualRedraw()
                return
            }
            if (target?.isHidden() == true) {
                return
            }

            target?.keyboard?.character?.trigger(event)
            if (target != null) {
                checkForManualRedraw()
            }
        }

        fun requestFocus(element: Element) {
            target = element
        }
    }

    val keyboardInput = KeyboardInput()

    /**
     * The distance in pixels the mouse has to move while a button is held before it counts as a drag. Smaller
     * movements are ignored, so that a press that moves slightly still results in a click.
     */
    var dragThreshold = 3.0

    inner class MouseInput {
        var dragTarget: Element? = null
        var clickTarget: Element? = null
        var lastClick = System.currentTimeMillis()

        /** the position of the last press, the start of a possible drag */
        private var pressPosition: Vector2? = null

        /** true once the mouse moved further than [dragThreshold] since the last press */
        private var dragging = false

        /** the scrollbar whose thumb is dragged, where the drag started and the scroll position then */
        internal var scrollbarDrag: Scrollbar? = null
        private var scrollbarDragStart = 0.0
        private var scrollbarDragPosition = 0.0

        /** true while the button that was pressed on a scrollbar is down */
        private var scrollbarPressed = false

        /** the scrollbar the mouse is over */
        internal var scrollbarHover: Scrollbar? = null

        /** sets the scrollbar the mouse is over to the one at [position], the elements of the bars are drawn again */
        private fun hoverScrollbar(position: Vector2) {
            val bar = scrollbarDrag ?: body?.let { scrollbarAt(it, position) }
            if (!bar.sameAs(scrollbarHover)) {
                scrollbarHover?.element?.draw?.dirty = true
                bar?.element?.draw?.dirty = true
                scrollbarHover = bar
            }
        }

        fun scroll(event: MouseEvent) {
            tooltips.hide()
            fun traverse(element: Element) {
                if (element.computedStyle.display == Display.NONE) {
                    return
                }
                for (child in element.children) {
                    traverse(child)
                }
                if (!event.propagationCancelled) {
                    if (element.containsScreenPoint(event.position) && element.computedStyle.display != Display.NONE) {
                        element.sendMouse(element.mouse.scrolled, event)
                        if (event.propagationCancelled) {
                            keyboardInput.target = element
                        }
                    }
                }
            }
            body?.let(::traverse)
            checkForManualRedraw()
        }

        /** the element the button was pressed on, which is told when it is released */
        private var pressTarget: Element? = null

        fun click(event: MouseEvent) {
            logger.debug { "click event: $event" }
            dndCandidate = null
            pressTarget?.let { pressed ->
                pressTarget = null
                if (!pressed.disposed) pressed.sendMouse(pressed.mouse.released, event)
            }
            // a drag and drop ends with a drop on the target under the pointer
            dnd?.let { state ->
                dnd = null
                state.source.pseudoClasses.remove(ElementPseudoClass("dragging"))
                state.target?.let {
                    it.pseudoClasses.remove(ElementPseudoClass("drag-over"))
                    it.dnd.dropped.trigger(DragEvent(state.data, state.source, it.localPosition(event.position)))
                }
                state.source.dnd.ended.trigger(DragEvent(state.data, state.source, state.source.localPosition(event.position)))
                dragTarget = null
                clickTarget = null
                checkForManualRedraw()
                window.requestDraw()
                return
            }
            // a press on a scrollbar is not a click
            if (scrollbarPressed) {
                scrollbarPressed = false
                scrollbarDrag?.element?.draw?.dirty = true
                scrollbarDrag = null
                hoverScrollbar(event.position)
                dragTarget = null
                clickTarget = null
                checkForManualRedraw()
                return
            }
            dragTarget = null
            val ct = System.currentTimeMillis()
            logger.debug { "click target: $clickTarget" }

            clickTarget?.let {
                if (it.isHidden()) {
                    return
                }
                if (it.handlesDoubleClick) {
                    if (ct - lastClick > 500) {
                        logger.debug { "normal click on $clickTarget" }
                        it.sendMouse(it.mouse.clicked, event)
                    } else {
                        if (clickTarget != null) {
                            logger.debug { "double-click on $clickTarget" }
                            it.sendMouse(it.mouse.doubleClicked, event)
                        }
                    }
                    lastClick = ct
                } else {
                    logger.debug { "normal click on $clickTarget" }
                    it.sendMouse(it.mouse.clicked, event)
                }
            }
            checkForManualRedraw()
        }

        fun press(event: MouseEvent) {
            logger.debug { "press event: $event" }
            history.gesture++
            pressTarget = null
            // a press while a color is picked takes the color under the pointer
            if (pickingColor) {
                colorPicking.pick()
                event.cancelPropagation()
                dragTarget = null
                clickTarget = null
                cursorPending = true
                window.requestDraw()
                return
            }
            pressPosition = event.position
            dragging = false
            tooltips.hide()

            // a press outside the open context menu closes it
            openMenu?.let { menu ->
                if (menu.parent == null) openMenu = null
                else if (!menu.containsMenuPoint(event.position) && !(menuOpener?.containsScreenPoint(event.position) ?: false)) {
                    menu.dismiss()
                    openMenu = null
                }
            }
            // a press outside a popover closes it, and goes on to what is under the pointer
            dismissPopoversOutside(event.position)
            // the right button opens the context menu of the innermost element that has one
            if (event.button == MouseButton.RIGHT) {
                body?.let { root -> elementAt(root, event.position) { it.contextMenu != null } }?.let { element ->
                    val menu = ContextMenu(event.position, element.contextMenu!!)
                    body?.append(menu)
                    openMenu = menu
                    event.cancelPropagation()
                    dragTarget = null
                    clickTarget = null
                    checkForManualRedraw()
                    return
                }
            }

            // scrollbars are on top of the content: the thumb is dragged, the track scrolls by a page
            body?.let { scrollbarAt(it, event.position) }?.let { bar ->
                if (event.position in bar.thumb) {
                    scrollbarDrag = bar
                    scrollbarDragStart = bar.along(event.position)
                    scrollbarDragPosition = bar.position
                } else {
                    val page = bar.page * 0.9
                    bar.scrollBy(if (bar.beforeThumb(event.position)) -page else page)
                }
                scrollbarPressed = true
                event.cancelPropagation()
                dragTarget = null
                clickTarget = null
                bar.element.draw.dirty = true
                checkForManualRedraw()
                return
            }
            val candidates = mutableListOf<Pair<Element, Int>>()
            /**
             * @param clippedBelow outside an element that scrolls, only its descendants on a layer above it, like
             * popups, can be pressed: the layer of that element
             */
            fun traverse(element: Element, depth: Int = 0, clippedBelow: Int? = null) {
                if (element.computedStyle.display == Display.NONE) {
                    return
                }
                var clipped = clippedBelow
                if (element.computedStyle.clipsContent && !element.containsScreenPoint(event.position)) {
                    clipped = maxOf(clipped ?: Int.MIN_VALUE, element.layout.zIndex)
                }

                element.children.forEach { traverse(it, depth + 1, clipped) }

                if (!event.propagationCancelled && element.containsScreenPoint(event.position) &&
                    (clipped == null || element.layout.zIndex > clipped)
                ) {
                    candidates.add(Pair(element, depth))
                }
            }

            body?.let { traverse(it) }
            //candidates.sortByDescending { it.second }
            clickTarget = null
            candidates.sortWith(compareBy({ -it.first.layout.zIndex }, { -it.second }))
            for (c in candidates) {
                if (!event.propagationCancelled) {
                    c.first.sendMouse(c.first.mouse.pressed, event)
                    if (event.propagationCancelled) {
                        logger.debug { "propagation cancelled by ${c.first}" }
                        dragTarget = c.first
                        clickTarget = c.first
                        pressTarget = c.first
                        keyboardInput.target = c.first
                    }
                }
            }

            if (clickTarget == null) {
                dragTarget = null
                keyboardInput.target = null
            }
            // the element that is dragged in drag and drop when the pointer moves on
            dndCandidate = generateSequence(clickTarget) { it.parent }.firstOrNull { it.dnd.data != null }
                ?: body?.let { root -> elementAt(root, event.position) { it.dnd.data != null } }

            checkForManualRedraw()
        }

        fun drag(event: MouseEvent) {
            logger.debug { "drag event $event" }
            scrollbarDrag?.let { dragged ->
                // the geometry of the bar as it is now, the thumb follows the pointer
                val bar = dragged.element.scrollbars().firstOrNull { it.vertical == dragged.vertical } ?: dragged
                bar.position = scrollbarDragPosition + (bar.along(event.position) - scrollbarDragStart) * bar.scrollPerPixel
                event.cancelPropagation()
                checkForManualRedraw()
                return
            }
            // what is dragged from a press on the panel, also before it moved far enough to be a drag, is the panel's
            if (scrollbarPressed) {
                event.cancelPropagation()
                return
            }
            if (!dragging) {
                val start = pressPosition
                if (start != null && event.position.distanceTo(start) < dragThreshold) {
                    if (dragTarget != null) event.cancelPropagation()
                    return
                }
                dragging = true
            }
            mousePosition = event.position
            // drag and drop starts from the element that has data, and follows the pointer to the drop targets
            if (dnd == null) dndCandidate?.let { source ->
                val data = source.dnd.data?.invoke()
                if (data != null) {
                    dnd = DndState(source, data)
                    source.pseudoClasses.add(ElementPseudoClass("dragging"))
                }
                dndCandidate = null
            }
            dnd?.let { state ->
                val target = body?.let { root -> elementAt(root, event.position) { it.dnd.accepts?.invoke(state.data) == true } }
                if (target !== state.target) {
                    state.target?.let {
                        it.pseudoClasses.remove(ElementPseudoClass("drag-over"))
                        it.dnd.left.trigger(DragEvent(state.data, state.source, it.localPosition(event.position)))
                    }
                    target?.let {
                        it.pseudoClasses.add(ElementPseudoClass("drag-over"))
                        it.dnd.entered.trigger(DragEvent(state.data, state.source, it.localPosition(event.position)))
                    }
                    state.target = target
                }
                target?.dnd?.over?.trigger(DragEvent(state.data, state.source, target.localPosition(event.position)))
                event.cancelPropagation()
                checkForManualRedraw()
                window.requestDraw()
                return
            }
            dragTarget?.let {
                if (it.isHidden()) {
                    dragTarget = null
                    return
                }
                event.cancelPropagation()
                it.sendMouse(it.mouse.dragged, event)
            }

            if (event.propagationCancelled) {
                logger.debug { "propagation cancelled by $dragTarget setting clickTarget to null" }
                clickTarget = null
            }
            checkForManualRedraw()
        }


        val insideElements = mutableSetOf<Element>()
        fun move(event: MouseEvent) {
            mousePosition = event.position
            hoverScrollbar(event.position)
            tooltips.moved(body?.let { root -> elementAt(root, event.position) { it.tooltip != null } }, event.position)
            // a tooltip that shows follows the pointer, as does the inspector
            if (tooltips.showing || tooltipArea != null || inspector.enabled) tooltipPending = true
            cursorPending = true
            val hover = ElementPseudoClass("hover")
            val toRemove = insideElements.filter { (!it.containsScreenPoint(event.position)) }

            toRemove.forEach {
                it.sendMouse(it.mouse.exited, 
                    MouseEvent(
                        event.position,
                        Vector2.ZERO,
                        Vector2.ZERO,
                        MouseEventType.MOVED,
                        MouseButton.NONE,
                        event.modifiers
                    )
                )
            }

            insideElements.removeAll(toRemove)

            fun traverse(element: Element) {
                if (element.containsScreenPoint(event.position)) {
                    if (element !in insideElements) {
                        element.sendMouse(element.mouse.entered, event)
                    }
                    insideElements.add(element)
                    if (hover !in element.pseudoClasses) {
                        element.pseudoClasses.add(hover)
                    }
                    element.sendMouse(element.mouse.moved, event)
                } else {
                    if (hover in element.pseudoClasses) {
                        element.pseudoClasses.remove(hover)
                    }
                }
                element.children.forEach(::traverse)
            }
            body?.let(::traverse)
            checkForManualRedraw()
        }
    }

    fun checkForManualRedraw() {
        if (window.presentationMode == PresentationMode.MANUAL) {
            val redraw = stylesPending || document?.layoutDirty == true || tooltipPending || body?.any {
                it.draw.dirty
            } ?: false
            if (redraw) {
                window.requestDraw()
            }
        }
    }

    val mouseInput = MouseInput()

    /** the fading of the scrollbars */
    internal val scrollbarFades = ScrollbarFades()

    /** the smooth scrolling of elements */
    internal val smoothScrolling = SmoothScrolling()

    /** the transitions of the styles of elements */
    internal val styleTransitions = StyleTransitions()

    /** the text of the elements, drawn from the outlines of glyphs, with its caches */
    val text: PanelText by lazy { PanelText(fontManager) }

    /** the tooltips of the elements under the pointer */
    internal val tooltips = Tooltips()

    /** the area of the tooltip when it was drawn last, null when none showed */
    private var tooltipArea: Rectangle? = null

    /** true when the tooltip can have moved, shown or hidden since the last frame */
    private var tooltipPending = false

    /**
     * The color scheme that media queries like `(prefers-color-scheme: dark)` see, dark or light; the window size is
     * what `(min-width: 600px)` sees
     */
    var colorScheme = "dark"

    /**
     * The commands, with their shortcuts, see [Commands]; mod+k opens the command palette, which searches them, see
     * [commandPalette]
     */
    internal val animations = Animations()

    /**
     * Animates [element] for [duration] seconds: [step] is called every frame with the progress from 0 to 1, eased by
     * [timing]; an animation replaces the one of the same element and [key]
     */
    fun animate(
        element: Element, duration: Double, timing: org.openrndr.extra.style.TimingFunction = org.openrndr.extra.style.TimingFunction.EASE_OUT,
        key: String = "", step: (Double) -> Unit
    ) {
        animations.add(Animation(element, key, duration, timing, step))
        window.requestDraw()
    }

    private val colorPicking = ColorPicking(this)

    /** true while a color is picked from the window, see [pickColor] */
    val pickingColor: Boolean get() = colorPicking.onPick != null

    /**
     * Picks a color from the window: the color under the pointer is shown next to it, and a click takes it and calls
     * [onPick] with it; escape cancels
     */
    fun pickColor(onPick: (ColorRGBa) -> Unit) {
        colorPicking.onPick = onPick
        program.application.cursorType = CursorType.CROSSHAIR_CURSOR
        window.requestDraw()
    }

    /** the edits that can be undone and redone, see [History] */
    val history = History()

    val commands = Commands().apply {
        add("Command palette", "mod+k") { commandPalette() }
        add("Undo", "mod+z", "Edit") { history.undo() }
        add("Redo", "mod+shift+z", "Edit") { history.redo() }
    }

    /** the dialogs that are open, the last on top, see [dialog] */
    private val dialogs = mutableListOf<Dialog>()

    internal fun openDialog(dialog: Dialog) {
        dialogs.add(dialog)
        // the keyboard focus moves into the dialog
        keyboardInput.target = dialog.box.findAllVisible { it.handlesKeyboardFocus }.firstOrNull()
        checkForManualRedraw()
    }

    internal fun closeDialog(dialog: Dialog) {
        dialogs.remove(dialog)
        if (keyboardInput.target?.let { t -> generateSequence(t) { it.parent }.any { it === dialog.backdrop } } == true) {
            keyboardInput.target = null
        }
        checkForManualRedraw()
    }

    /** the popovers that are open, the last opened last, see [popover] */
    private val popovers = mutableListOf<Popover>()

    internal fun openPopover(popover: Popover, focus: Boolean) {
        // one popover of a group at a time
        popover.group?.let { g -> popovers.filter { it.group == g }.forEach { it.close() } }
        popovers.add(popover)
        if (focus) keyboardInput.target = popover.box.findAllVisible { it.handlesKeyboardFocus }.firstOrNull()
        checkForManualRedraw()
    }

    internal fun closePopover(popover: Popover) {
        popovers.remove(popover)
        if (keyboardInput.target?.let { t -> generateSequence(t) { it.parent }.any { it === popover.box } } == true) {
            keyboardInput.target = null
        }
        checkForManualRedraw()
    }

    /** closes the dismissable popovers that [position], a point of the window, is outside of, and outside their anchors */
    private fun dismissPopoversOutside(position: Vector2) {
        for (popover in popovers.toList()) {
            if (popover.dismissable && !popover.box.containsScreenPoint(position) && popover.anchorArea?.contains(position) != true) popover.close()
        }
    }

    /** closes the last dismissable popover that is open, true when there was one */
    private fun dismissLastPopover(): Boolean {
        val popover = popovers.lastOrNull { it.dismissable } ?: return false
        popover.close()
        return true
    }

    /** the toasts that show, with the time they go away and whether they are leaving */
    private class Toast(val element: Element, val until: Double, var leaving: Boolean = false)

    private val toasts = mutableListOf<Toast>()

    internal fun scheduleToast(element: Element, duration: Double) {
        toasts.add(Toast(element, System.nanoTime() / 1E9 + duration))
        checkForManualRedraw()
    }

    /** toasts whose time is up leave, with the animation of `.toast.leaving`, and are removed after it */
    private fun updateToasts(now: Double) {
        for (toast in toasts.toList()) {
            if (!toast.leaving && now >= toast.until) {
                toast.leaving = true
                toast.element.classes.add(ElementClass("leaving"))
            } else if (toast.leaving && now >= toast.until + 0.3) {
                toasts.remove(toast)
                toast.element.parent?.remove(toast.element)
                toast.element.close()
            }
        }
        if (toasts.isNotEmpty() && window.presentationMode == PresentationMode.MANUAL) window.requestDraw()
    }

    /** a drag and drop: what is dragged, from where, and the drop target under the pointer */
    private class DndState(val source: Element, val data: Any) {
        var target: Element? = null
    }

    private var dnd: DndState? = null
    private var dndCandidate: Element? = null

    /** true while something is dragged in drag and drop */
    val draggingAndDropping: Boolean get() = dnd != null

    /** draws the ghost of what is dragged next to the pointer */
    private fun drawDragGhost(drawer: Drawer) {
        val state = dnd ?: return
        val label = state.source.dnd.label?.invoke() ?: state.source.attribute("label")
            ?: (state.source.children.firstOrNull() as? TextNode)?.text ?: state.source.type.name
        val style = org.openrndr.panel.style.StyleSheet().apply { fontSize = 13.px }
        val width = text.width(style, label) + 20.0
        val p = mousePosition + Vector2(12.0, 8.0)
        drawer.isolated {
            drawer.defaults()
            drawer.ortho(RenderTarget.active)
            drawer.fill = ColorRGBa.fromHex("#26292f").opacify(0.92)
            drawer.stroke = ColorRGBa.fromHex("#5ab0ff")
            drawer.strokeWeight = 1.0
            drawer.box(Rectangle(p.x, p.y, width, 26.0), 5.0)
            val face = text.face(style)
            text.drawLine(drawer, this@ControlManager, "drag ghost", style, label, p.x + 10.0, p.y + 13.0 + (face.ascent + face.descent) / 2.0, ColorRGBa.WHITE.shade(0.9))
        }
    }

    /** the inspector, F12 shows it, see [Inspector] */
    val inspector = Inspector(this)

    /** the CSS files of the document, see [cssFile] */
    private val cssFiles = mutableListOf<CssFile>()

    /**
     * Adds the style sheets of the CSS file [path] to the document, after its style sheets; when [watch] is set, they
     * are read again when the file changes, a few times per second while frames are drawn, and the elements are styled
     * again. Rules that are not valid are left out, with a warning.
     */
    fun cssFile(path: String, watch: Boolean = true): CssFile {
        val document = document ?: Document().also { document = it }
        return CssFile(java.io.File(path), watch, document).also { cssFiles.add(it) }
    }

    /** true when the styles of elements have to be computed again, see [Element.invalidateStyle] */
    var stylesPending = true

    /**
     * Draws only the areas of the elements that changed, when the layout did not change; false draws all elements in
     * every redraw.
     */
    var partialRedraw = true

    /** true when everything is drawn in the next redraw */
    private var fullRedrawPending = true

    /** the size the body was given */
    private var bodySize: Pair<Int, Int>? = null

    /** true when the cursor is set again in the next frame */
    private var cursorPending = true

    /** the number of redraws of all elements and of the areas of some, for tests and measurements */
    internal var fullRedraws = 0
        private set
    internal var partialRedraws = 0
        private set

    /** the area that is drawn again, null when everything is */
    private var damage: Rectangle? = null

    /** the context menu that is open */
    private var openMenu: ContextMenu? = null

    /** the element that opened the open menu, like the title in a menu bar, a press on it does not close the menu */
    private var menuOpener: Element? = null

    /** the menu that is open, null when none is */
    internal val currentMenu: ContextMenu? get() = openMenu?.takeIf { it.parent != null }

    /** shows [menu], opened by [opener], instead of the menu that is open */
    internal fun showMenu(menu: ContextMenu, opener: Element? = null) {
        openMenu?.takeIf { it.parent != null }?.dismiss()
        body?.append(menu)
        openMenu = menu
        menuOpener = opener
        checkForManualRedraw()
    }

    /** the rounded boxes that clip what is drawn */
    private val roundedClips = RoundedClips()

    /** the shadows and background gradients of elements */
    private val boxPaints = BoxPaints(roundedClips)

    /** the render targets that elements that are not opaque are drawn into */
    private val opacityTargets = HashMap<Element, RenderTarget>()

    /** the elements that are drawn with their transforms */
    private val drawingTransformed = HashSet<Element>()

    /** the elements that are drawn into their render targets */
    private val drawingFaded = HashSet<Element>()

    /** the elements whose scrollbars were shown or fading in the last frame */
    private var fadingBefore = emptyList<Element>()
    override fun setup(program: Program) {

        fontManager.program = program
        this.program = program

        contentScale = program.window.contentScale
        window = program.window

        fontManager.contentScale = contentScale
        // the first extension, so that it can pick colors from all that is drawn
        program.extensions.add(0, colorPicking)
        program.mouse.buttonUp.listen { mouseInput.click(it) }
        program.mouse.moved.listen { mouseInput.move(it) }
        program.mouse.scrolled.listen { mouseInput.scroll(it) }
        program.mouse.dragged.listen { mouseInput.drag(it) }
        program.mouse.buttonDown.listen { mouseInput.press(it) }

        // the panel hears the keys before the listeners that were there before it, of the program and of the
        // extensions installed earlier, such as Screenshots, so that the keys typed into a control, which cancels
        // their propagation, do not reach them as well
        fun <T> Event<T>.listenFirst(listener: (T) -> Unit) = listeners.add(0, listener)

        program.keyboard.keyDown.listenFirst {
            // the shortcuts of commands, before the keys reach the controls
            if (commands.handle(it)) {
                it.cancelPropagation()
                window.requestDraw()
                return@listenFirst
            }
            // F12 shows the inspector, shift-F12 pins the inspected element
            if (it.name == KEYNAME_F12) {
                if (KeyModifier.SHIFT in it.modifiers) {
                    inspector.pinned = if (inspector.pinned == null) inspector.inspected else null
                } else {
                    if (inspector.enabled) inspector.hide() else inspector.show()
                }
                window.requestDraw()
                return@listenFirst
            }
            keyboardInput.press(it)
        }
        program.keyboard.keyUp.listenFirst { keyboardInput.release(it) }
        program.keyboard.keyRepeat.listenFirst { keyboardInput.repeat(it) }
        program.keyboard.character.listenFirst { keyboardInput.character(it) }

        program.window.drop.listen { dropInput.drop(it) }

        fullRedrawPending = true
    }

    /**
     * True when [element] is drawn in this redraw: always when everything is drawn, else when what it draws is in
     * the area that is drawn again. Records the area it draws in.
     */
    private fun paints(element: Element): Boolean {
        val area = element.paintArea
        val damage = damage
        if (damage != null && intersection(area, damage) == null) return false
        element.drawnArea = area
        return true
    }

    private fun drawElement(element: Element, drawer: Drawer, zIndex: Int, zComp: Int) {
        // an element that is not opaque is drawn with its descendants into a render target, which is drawn faded
        val opacity = element.computedStyle.opacity.coerceIn(0.0, 1.0)
        if (opacity < 1.0 && element.computedStyle.display != Display.NONE && element !in drawingFaded) {
            if (opacity <= 0.0) return
            val rt = opacityTargets.getOrPut(element) {
                renderTarget(program.width, program.height, contentScale) {
                    colorBuffer()
                    depthBuffer()
                }
            }
            drawingFaded.add(element)
            drawer.isolatedWithTarget(rt) {
                drawer.clear(ColorRGBa.TRANSPARENT)
                drawer.ortho(rt)
                drawElement(element, drawer, zIndex, zComp)
            }
            drawingFaded.remove(element)
            val outerClip = drawer.drawStyle.clip
            drawer.isolated {
                drawer.defaults()
                // within the clipping of the elements around it
                drawer.drawStyle.clip = outerClip
                drawer.shadeStyle = roundedClips.style()
                drawer.ortho(RenderTarget.active)
                // the colors are premultiplied by their alpha
                drawer.drawStyle.colorMatrix = org.openrndr.extra.color.colormatrix.tint(ColorRGBa(opacity, opacity, opacity, opacity))
                drawer.image(rt.colorBuffer(0))
            }
            return
        }

        // a transform applies to the element and its descendants
        val own = element.ownTransform
        if (own != null && element !in drawingTransformed) {
            drawingTransformed.add(element)
            drawer.isolated {
                drawer.model = drawer.model * own
                drawElement(element, drawer, zIndex, zComp)
            }
            drawingTransformed.remove(element)
            return
        }

        val newZComp =
            element.computedStyle.zIndex.let {
                when (it) {
                    is ZIndex.Value -> it.value
                    else -> zComp
                }
            }

        if (element.computedStyle.display != Display.NONE) {
            if (!element.computedStyle.clipsContent) {
                drawer.isolated {
                    drawer.drawStyle.textSetting = TextSettingMode.PIXEL
                    drawer.translate(element.screenPosition)
                    if (newZComp == zIndex && paints(element)) {
                        // controls can leave the drawer moved, the outline is drawn where the element is
                        boxPaints.draw(drawer, element)
                        drawer.isolated { element.draw(drawer) }
                        boxPaints.drawOver(drawer, element)
                        drawOutline(drawer, element)
                    }
                }
                element.childrenInDrawingOrder().forEach {
                    drawElement(it, drawer, zIndex, newZComp)
                }
            } else if (newZComp != zIndex) {
                // the layers above the element, like popups, are not clipped by it
                element.childrenInDrawingOrder().forEach {
                    drawElement(it, drawer, zIndex, newZComp)
                }
            } else {
                // the content is clipped to the area of the element, within the clipping of the elements around it,
                // by scissoring, which needs no render target
                val area = element.screenArea
                // a transformed element scissors by its bounds and clips by its shape in the shade style
                val transform = element.screenTransform
                val outer = drawer.drawStyle.clip
                val bounds = transform?.let { transformedBounds(area, it) } ?: area
                val clip = if (outer == null) bounds else intersection(outer, bounds)

                drawer.isolated {
                    drawer.translate(element.screenPosition)
                    if (newZComp == zIndex && paints(element)) {
                        // controls can leave the drawer moved, the outline is drawn where the element is
                        boxPaints.draw(drawer, element)
                        drawer.isolated { element.draw(drawer) }
                        boxPaints.drawOver(drawer, element)
                        drawOutline(drawer, element)
                    }
                }
                if (clip != null) {
                    // an element with rounded corners clips to its rounded padding box
                    val radius = element.cornerRadius
                    val border = element.layout.borderWidth
                    val shaped = radius > 0.0 || transform != null
                    if (shaped) {
                        roundedClips.push(
                            Rectangle(area.x + border, area.y + border, area.width - 2.0 * border, area.height - 2.0 * border),
                            maxOf(0.0, radius - border), transform
                        )
                    }
                    drawer.isolated {
                        drawer.drawStyle.clip = snapToPixels(clip, contentScale)
                        for (child in element.childrenInDrawingOrder()) {
                            // the children of deeper elements change the clipping, it is set for every child
                            drawer.shadeStyle = roundedClips.style()
                            drawElement(child, drawer, zIndex, newZComp)
                        }
                    }
                    if (shaped) roundedClips.pop()
                }
                if (newZComp == zIndex && paints(element)) {
                    val active = mouseInput.scrollbarDrag?.element === element || mouseInput.scrollbarHover?.element === element
                    drawScrollbars(drawer, element, mouseInput.scrollbarDrag, mouseInput.scrollbarHover,
                        scrollbarFades.opacity(element, active))
                }
            }
        }
        element.draw.dirty = false
    }

    var drawCount = 0
    /** the text input area that was given to the window last */
    private var textInputArea: TextInputArea? = null

    /** gives the window the text input area of the element with the focus, or none */
    private fun updateTextInputArea() {
        val area = keyboardInput.target?.takeIf { !it.isHidden() }?.textInputArea
        if (area != textInputArea) {
            textInputArea = area
            window.textInputArea = area
        }
    }

    override fun afterDraw(drawer: Drawer, program: Program) {
        // the area of the caret as it was drawn last
        updateTextInputArea()
        if (program.width > 0 && program.height > 0) {
            if (program.width != renderTarget?.width || program.height != renderTarget?.height) {
                fullRedrawPending = true

                renderTarget?.close()
                renderTarget = null
                opacityTargets.forEach { (_, u) -> u.close() }
                opacityTargets.clear()
            }

            if (renderTarget == null) {
                renderTarget = renderTarget(program.width, program.height, contentScale) {
                    colorBuffer()
                    depthBuffer()
                }
                program.drawer.isolatedWithTarget(renderTarget!!) {
                    program.drawer.clear(ColorRGBa.BLACK.opacify(0.0))
                }
            }
            val body = body ?: return

            // the body covers the window
            val size = program.width to program.height
            if (size != bodySize) {
                bodySize = size
                body.style {
                    width = program.width.px
                    height = program.height.px
                }
            }

            // the styles of elements whose styles transition are computed again, they are drawn again
            for (element in styleTransitions.animating) {
                element.styleDirty = true
                element.draw.dirty = true
                stylesPending = true
            }

            // elements that scroll smoothly move on
            val smooth = smoothScrolling.scrolling
            smoothScrolling.advance()

            // scrollbars that are shown or fading are drawn again, and once more when they have faded out
            val fading = scrollbarFades.animating()
            fading.forEach { it.draw.dirty = true }
            fadingBefore.forEach { it.draw.dirty = true }
            fadingBefore = fading

            // the media queries see the size of the window and the color scheme
            document?.media = org.openrndr.extra.style.CssMediaEnvironment(program.width.toDouble(), program.height.toDouble(), colorScheme)

            // toasts leave when their time is up
            if (toasts.isNotEmpty()) updateToasts(System.nanoTime() / 1E9)

            // elements change their children for what is in view
            body.visit {
                prepare()
                // the values that elements are bound to show in them
                if (valueBindings.isNotEmpty()) valueBindings.toList().forEach { it.poll() }
            }

            // the animations of elements go on
            val frameTime = System.nanoTime() / 1E9
            animations.step(frameTime)

            // CSS files that changed are read again
            if (cssFiles.isNotEmpty()) {
                val now = System.nanoTime() / 1E9
                for (file in cssFiles) file.check(now)
            }

            // the styles that can have changed are computed, the layout when it can have changed; in every frame,
            // inline styles change without notice, finding nothing changed is a walk over the elements
            stylesPending = false
            // an element that changed its size hints, like the label of a button, is laid out again
            body.visit {
                if (draw.dirty && laidOutHints != null && laidOutHints != (widthHint to heightHint)) {
                    requestLayout()
                }
            }
            if (fullRedrawPending) document?.layoutDirty = true
            // transitions and animations change the computed styles before the layout
            val laidOut = document?.layout { styleTransitions.apply(body) } ?: false
            // the elements that moved start where they were
            animations.afterLayout(frameTime)
            // the subtrees that were laid out, null when everything was
            val laidOutSubtrees = if (laidOut) document?.laidOut else null
            if (laidOut) {
                for (root in laidOutSubtrees ?: listOf(body)) root.visit { laidOutHints = widthHint to heightHint }
            }

            // the tooltip that shows, hides or moves
            val screen = Rectangle(0.0, 0.0, program.width.toDouble(), program.height.toDouble())
            tooltipPending = false
            val tooltip = tooltips.area(text, screen)
            val tooltipChanged = tooltip != tooltipArea

            // filter() does not descend into elements that do not match
            val dirty = ArrayList<Element>()
            body.visit { if (draw.dirty) dirty.add(this) }
            val redraw = fullRedrawPending || laidOut || tooltipChanged || dirty.isNotEmpty()

            if (redraw) {
                // the area to draw again: what the elements that changed draw now and drew before, and the tooltip
                damage = if (!partialRedraw || fullRedrawPending || (laidOut && laidOutSubtrees == null) || body.draw.dirty) null else {
                    // the elements of the subtrees that were laid out moved, where they are and where they were
                    val moved = laidOutSubtrees?.flatMap { root ->
                        val all = mutableListOf<Element>()
                        root.visit { all.add(this) }
                        all.flatMap { listOfNotNull(it.paintArea, it.drawnArea) }
                    } ?: emptyList()
                    val areas = moved + dirty.flatMap { listOfNotNull(it.paintArea, it.drawnArea) + it.vacatedAreas } +
                            listOfNotNull(tooltip, tooltipArea).map { Rectangle(it.x - 2.0, it.y - 2.0, it.width + 4.0, it.height + 4.0) }
                    val union = areas.reduceOrNull { a, b ->
                        val x0 = minOf(a.x, b.x)
                        val y0 = minOf(a.y, b.y)
                        Rectangle(x0, y0, maxOf(a.x + a.width, b.x + b.width) - x0, maxOf(a.y + a.height, b.y + b.height) - y0)
                    }?.let { intersection(it, screen) }
                    // whole pixels, around the areas
                    union?.let {
                        val x0 = kotlin.math.floor(it.x)
                        val y0 = kotlin.math.floor(it.y)
                        Rectangle(x0, y0, kotlin.math.ceil(it.x + it.width) - x0, kotlin.math.ceil(it.y + it.height) - y0)
                    }?.takeIf { it.width * it.height < 0.5 * screen.width * screen.height }
                }
                val damage = damage
                if (damage == null) fullRedraws++ else partialRedraws++
                tooltipArea = tooltip

                drawer.ortho()
                drawer.view = Matrix44.IDENTITY
                drawer.defaults()

                drawer.isolatedWithTarget(renderTarget!!) {
                    drawer.ortho(renderTarget!!)
                    if (damage == null) {
                        drawer.clear(ColorRGBa.BLACK.opacify(0.0))
                    } else {
                        // clearing ignores the scissor, the area is cleared by drawing over it
                        drawer.drawStyle.clip = damage
                        drawer.isolated {
                            drawer.drawStyle.blendMode = BlendMode.REPLACE
                            drawer.fill = ColorRGBa.TRANSPARENT
                            drawer.stroke = null
                            drawer.rectangle(damage)
                        }
                    }
                    // a pass for every layer, from the bottom up
                    val layers = sortedSetOf(0, 1, 1000)
                    body.visit { (computedStyle.zIndex as? ZIndex.Value)?.let { layers.add(it.value) } }
                    for (layer in layers) drawElement(body, drawer, layer, 0)
                    // over everything
                    tooltips.draw(drawer, text, screen)
                    drawer.drawStyle.clip = null
                }
                this.damage = null

                // the draw commands of texts that were not drawn are released, after everything was drawn
                if (damage == null) text.releaseUnused()
                fullRedrawPending = false
                cursorPending = true
            }

            body.visit {
                draw.dirty = false
                vacatedAreas.clear()
            }

            // the cursor of the element under the pointer, over a scrollbar and while dragging one that of the scrollbar
            if (cursorPending) {
                cursorPending = false
                val bar = mouseInput.scrollbarDrag ?: mouseInput.scrollbarHover
                program.application.cursorType = if (pickingColor) CursorType.CROSSHAIR_CURSOR else bar?.element?.computedStyle?.scrollbarCursor?.cursorType
                    ?: elementAt(body, mousePosition) { true }?.computedStyle?.cursor?.cursorType
                            ?: CursorType.ARROW_CURSOR
            }

            drawer.defaults()
            drawer.ortho(RenderTarget.active)
            program.drawer.image(renderTarget!!.colorBuffer(0), 0.0, 0.0)

            // the inspector and what is dragged over everything
            inspector.draw(drawer, text, document?.layouter, screen)
            drawDragGhost(drawer)

            drawCount++

            // the next frame continues the fading also when frames are only drawn on request
            if ((fadingBefore.isNotEmpty() || smooth || styleTransitions.animating.isNotEmpty() || tooltips.waiting || animations.active) &&
                window.presentationMode == PresentationMode.MANUAL
            ) {
                window.requestDraw()
            }
        }
    }
}

/** the cursor of the application for [this] */
private val Cursor.cursorType: CursorType
    get() = when (this) {
        Cursor.Default -> CursorType.ARROW_CURSOR
        Cursor.Pointer -> CursorType.HAND_CURSOR
        Cursor.Text -> CursorType.IBEAM_CURSOR
        Cursor.Crosshair -> CursorType.CROSSHAIR_CURSOR
        Cursor.ColResize -> CursorType.HRESIZE_CURSOR
        Cursor.RowResize -> CursorType.VRESIZE_CURSOR
        else -> CursorType.ARROW_CURSOR
    }

/**
 * The innermost element at [position] of [root] and its descendants that matches [predicate], skipping elements that
 * are not displayed and the parts of elements outside the elements that clip them; elements on higher layers first
 */
internal fun elementAt(root: Element, position: Vector2, predicate: (Element) -> Boolean): Element? {
    var found: Element? = null
    var foundZ = Int.MIN_VALUE
    fun visit(element: Element, clippedBelow: Int?, outerPosition: Vector2) {
        val cs = element.computedStyle
        if (cs.display == Display.NONE) return
        // the position in the coordinates of the element before its transform
        val position = element.ownTransform?.let { (it.inversed * outerPosition.xy01).xy } ?: outerPosition
        var clipped = clippedBelow
        if (cs.clipsContent && position !in element.screenArea) clipped = maxOf(clipped ?: Int.MIN_VALUE, element.layout.zIndex)
        val visible = clipped == null || element.layout.zIndex > clipped
        if (visible && position in element.screenArea && predicate(element) && element.layout.zIndex >= foundZ) {
            found = element
            foundZ = element.layout.zIndex
        }
        element.children.forEach { visit(it, clipped, position) }
    }
    visit(root, null, position)
    return found
}

/** the children of [this] in the order they are drawn: sticky children over the others */
private fun Element.childrenInDrawingOrder(): List<Element> =
    children.sortedBy { if (it.computedStyle.position == Position.STICKY) 1 else 0 }

/** draws the outline of [element] around its box, with the drawer at the position of the element */
private fun drawOutline(drawer: Drawer, element: Element) {
    val cs = element.computedStyle
    val width = (cs.outlineWidth as? LinearDimension.PX)?.value ?: 0.0
    val color = (cs.outlineColor as? Color.RGBa)?.color ?: return
    if (width <= 0.0 || color.alpha <= 0.0) return
    val offset = (cs.outlineOffset as? LinearDimension.PX)?.value ?: 0.0
    val grow = offset + width / 2.0
    val box = element.layout.boundsAtOrigin.let { Rectangle(it.x - grow, it.y - grow, it.width + 2.0 * grow, it.height + 2.0 * grow) }
    drawer.isolated {
        drawer.fill = null
        drawer.stroke = color
        drawer.strokeWeight = width
        drawer.box(box, if (element.cornerRadius > 0.0) element.cornerRadius + grow else 0.0)
    }
}

/** the pseudo-classes of the element with the keyboard focus, `focus-visible` when the keyboard moved the focus to it */
private val active = ElementPseudoClass("active")
private val focus = ElementPseudoClass("focus")
private val focusVisible = ElementPseudoClass("focus-visible")

private fun ControlManager.existingOrNewDocumentWithDefaultStyleSheets(): Document {
    return if (document == null) {
        val document = Document()
        document.styleSheets.addAll(defaultStyles())
        document
    } else {
        document!!
    }
}

class ControlManagerBuilder(val controlManager: ControlManager) {
    fun styleSheet(selector: CompoundSelector, init: StyleSheet.() -> Unit): StyleSheet {
        val document = controlManager.existingOrNewDocumentWithDefaultStyleSheets()
        controlManager.document = document
        val styleSheet = StyleSheet(selector).apply { init() }
        document.styleSheets.add(styleSheet)
        return styleSheet
    }

    fun styleSheets(styleSheets: List<StyleSheet>) {
        val document = controlManager.existingOrNewDocumentWithDefaultStyleSheets()
        controlManager.document = document
        document.styleSheets.addAll(styleSheets)
    }

    /** adds the style sheets of the CSS file [path], read again when it changes when [watch] is set, see [ControlManager.cssFile] */
    fun cssFile(path: String, watch: Boolean = true): CssFile {
        controlManager.document = controlManager.existingOrNewDocumentWithDefaultStyleSheets()
        return controlManager.cssFile(path, watch)
    }

    /** adds the style sheets of the CSS [css], see [org.openrndr.panel.style.styleSheets] */
    fun css(css: String) = styleSheets(org.openrndr.panel.style.styleSheets(css))

    @OptIn(ExperimentalContracts::class)
    fun layout(init: Body.() -> Unit) {
        contract {
            callsInPlace(init, InvocationKind.EXACTLY_ONCE)
        }

        val document = controlManager.existingOrNewDocumentWithDefaultStyleSheets()
        controlManager.document = document
        document.body.init()
    }
}


fun ControlManager.styleSheet(selector: CompoundSelector, init: StyleSheet.() -> Unit): StyleSheet {
    val document = existingOrNewDocumentWithDefaultStyleSheets()
    val styleSheet = StyleSheet(selector).apply { init() }
    document.styleSheets.add(styleSheet)
    this.document = document
    return styleSheet
}

fun ControlManager.styleSheets(styleSheets: List<StyleSheet>) {
    val document = existingOrNewDocumentWithDefaultStyleSheets()
    document.styleSheets.addAll(styleSheets)
    this.document = document
}

fun ControlManager.layout(init: Body.() -> Unit) {
    val document = existingOrNewDocumentWithDefaultStyleSheets()
    document.body.init()
    this.document = document
}

@OptIn(ExperimentalContracts::class)
fun Program.controlManager(
    defaultStyles: List<StyleSheet> = defaultStyles(),
    builder: ControlManagerBuilder.() -> Unit
): ControlManager {
    contract {
        callsInPlace(builder, InvocationKind.EXACTLY_ONCE)
    }
    val cm = ControlManager()
    cm.program = this
    cm.fontManager.register("default", resourceUrl("/fonts/Roboto-Regular.ttf"))
    cm.fontManager.register("default", resourceUrl("/fonts/Roboto-Medium.ttf"), weight = 500)
    val document = Document()
    document.styleSheets.addAll(defaultStyles)
    cm.document = document
    val cmb = ControlManagerBuilder(cm)
    cmb.builder()
    return cm
}

private fun Element.any(function: (Element) -> Boolean): Boolean {
    if (function(this)) {
        return true
    } else {
        children.forEach {
            if (it.any(function)) {
                return true
            }
        }
        return false
    }
}

private fun Element.anyVisible(function: (Element) -> Boolean): Boolean {
    if (computedStyle.display != Display.NONE && function(this)) {
        return true
    }

    if (computedStyle.display != Display.NONE) {
        children.forEach {
            if (it.anyVisible(function)) {
                return true
            }
        }
    }
    return false
}

/**
 * Triggers [event] of [this] with [e] in the coordinates of the element before its transforms, the coordinates of its
 * layout, so that controls in transformed elements find what is under the pointer; a cancelled propagation is passed on
 */
internal fun Element.sendMouse(event: org.openrndr.events.Event<MouseEvent>, e: MouseEvent) {
    val t = screenTransform
    if (t == null) {
        event.trigger(e)
        return
    }
    val inverse = t.inversed
    val local = e.copy(position = (inverse * e.position.xy01).xy, dragDisplacement = (inverse * e.dragDisplacement.xy00).xy)
    event.trigger(local)
    if (local.propagationCancelled) e.cancelPropagation()
}
