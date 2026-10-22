package com.chen.reader.ui.bookshelf

import java.awt.Point
import javax.swing.JList

/** JList.locationToIndex returns the nearest cell even for empty space outside it. */
internal fun JList<*>.cellIndexAt(point: Point): Int {
    val index = locationToIndex(point)
    if (index !in 0 until model.size) return -1
    return if (getCellBounds(index, index)?.contains(point) == true) index else -1
}
