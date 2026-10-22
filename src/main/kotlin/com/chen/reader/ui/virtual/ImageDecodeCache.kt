package com.chen.reader.ui.virtual

import java.awt.image.BufferedImage

/** Isolates in-flight decodes by book/style generation; all methods may run on either thread. */
internal class ImageDecodeCache(private val maxEntries: Int = 32) {
    data class Request(val generation: Long, val resourceId: String, val targetWidth: Int)

    private data class Result(val image: BufferedImage?, val requestedWidth: Int)

    private var generation = 0L
    private val images = LinkedHashMap<String, Result>(16, 0.75f, true)
    private val pending = HashSet<String>()

    @Synchronized
    fun reset() {
        generation++
        images.clear()
        pending.clear()
    }

    @Synchronized
    fun image(resourceId: String, targetWidth: Int = 0): BufferedImage? =
        images[resourceId]?.let { result ->
            result.image?.takeIf { targetWidth <= 0 || it.width >= targetWidth || result.requestedWidth >= targetWidth }
        }

    @Synchronized
    fun begin(resourceId: String, targetWidth: Int): Request? {
        val known = images[resourceId]
        // Negative results are cached too. A larger viewport may require a sharper image.
        if (known != null && (known.image == null || known.image.width >= targetWidth || known.requestedWidth >= targetWidth)) return null
        if (!pending.add(resourceId)) return null
        return Request(generation, resourceId, targetWidth)
    }

    @Synchronized
    fun complete(request: Request, image: BufferedImage?): Boolean {
        // A stale completion must not remove a new book's request for the same resource id.
        if (request.generation != generation) return false
        pending.remove(request.resourceId)
        images[request.resourceId] = Result(image, request.targetWidth)
        while (images.size > maxEntries) {
            val iterator = images.entries.iterator()
            iterator.next()
            iterator.remove()
        }
        return true
    }
}
