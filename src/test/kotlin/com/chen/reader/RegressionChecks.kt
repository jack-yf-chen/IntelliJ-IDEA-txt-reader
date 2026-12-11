package com.chen.reader

import com.chen.reader.book.EpubResourceEntry
import com.chen.reader.book.EpubResources
import com.chen.reader.book.decodeRasterImage
import com.chen.reader.ui.bookshelf.cellIndexAt
import com.chen.reader.ui.virtual.ImageDecodeCache
import java.awt.Point
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.jar.JarFile
import javax.imageio.ImageIO
import javax.swing.JList
import javax.swing.SwingUtilities

/** Standalone checks against the installed SDK; run scripts/test-idea-2023.py. */
fun main(args: Array<String>) {
    checkImageGenerations()
    checkImageResizingAndEviction()
    checkSubsampledDecoding()
    SwingUtilities.invokeAndWait { checkCellHitTesting() }
    checkBookLoading()
    args.firstOrNull()?.let { checkPluginLinkage(it) }
    println("PASS: stale image completions, width upgrades, negative cache, LRU, subsampled/full images, shelf hit testing")
}

private fun checkPluginLinkage(jarPath: String) {
    var count = 0
    JarFile(jarPath).use { jar ->
        val entries = jar.entries()
        while (entries.hasMoreElements()) {
            val name = entries.nextElement().name
            if (!name.endsWith(".class")) continue
            val type = Class.forName(name.removeSuffix(".class").replace('/', '.'), false,
                ImageDecodeCache::class.java.classLoader)
            type.declaredMethods
            type.declaredConstructors
            type.declaredFields
            count++
        }
    }
    println("PASS: $count plugin classes linked against the installed SDK")
}

private fun checkBookLoading() {
    val dir = Files.createTempDirectory("reader-books-")
    try {
        val text = "第一章 开始\n\n这是第一章正文。\n\n第二章 继续\n\n这是第二章正文。"
        for (encoding in listOf("UTF-8", "GBK")) {
            val path = dir.resolve("sample-$encoding.txt")
            Files.write(path, text.toByteArray(charset(encoding)))
            val book = TxtBookLoader.load(path)
            check(book.plainText == text && book.chapters.size == 2)
        }
        val epub = dir.resolve("sample.epub")
        ZipOutputStream(Files.newOutputStream(epub)).use { zip ->
            val files = mapOf(
                "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""",
                "book.opf" to """<package xmlns="http://www.idpf.org/2007/opf"><manifest><item id="ch" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="ch"/></spine></package>""",
                "chapter.xhtml" to """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><body><h1>第一章</h1><p>测试正文<a epub:type="noteref" href="#fn">1</a></p><aside epub:type="footnote" id="fn"><p>测试脚注</p></aside></body></html>""",
            )
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        val book = EpubBookLoader.load(epub)
        try {
            check(book.plainText.contains("测试正文") && book.plainText.contains("测试脚注"))
            check(book.hotSpots.isNotEmpty())
        } finally {
            book.resources.dispose()
        }
        check(LocalDictionary.lookup("读") != null && LocalDictionary.lookup("阅读") != null)
        println("PASS: UTF-8/GBK TXT, EPUB footnotes, bundled dictionary")
    } finally {
        Files.list(dir).use { paths -> paths.forEach { Files.deleteIfExists(it) } }
        Files.deleteIfExists(dir)
    }
}

private fun bitmap(width: Int) = BufferedImage(width, 10, BufferedImage.TYPE_INT_RGB)

private fun checkImageGenerations() {
    val cache = ImageDecodeCache()
    val oldBook = cache.begin("cover", 100)!!
    cache.reset()
    val newBook = cache.begin("cover", 100)!!
    check(!cache.complete(oldBook, bitmap(100)))
    check(cache.image("cover") == null)
    check(cache.begin("cover", 100) == null) { "Old completion removed the new book's pending request" }
    val expected = bitmap(100)
    check(cache.complete(newBook, expected))
    check(cache.image("cover") === expected)
    val oldStyle = cache.begin("another", 100)!!
    cache.reset()
    check(!cache.complete(oldStyle, bitmap(100)))
}

private fun checkImageResizingAndEviction() {
    val cache = ImageDecodeCache(2)
    val small = cache.begin("a", 100)!!
    check(cache.begin("a", 100) == null)
    cache.complete(small, bitmap(100))
    check(cache.image("a", 200) == null)
    val large = cache.begin("a", 200)!!
    cache.complete(large, bitmap(200))
    check(cache.image("a", 200)?.width == 200)
    cache.complete(cache.begin("b", 100)!!, null)
    check(cache.begin("b", 100) == null) { "Failed decodes should not retry on each repaint" }
    cache.image("a") // Keep the actively displayed image, evict b.
    cache.complete(cache.begin("c", 100)!!, bitmap(100))
    check(cache.image("a") != null)
    check(cache.begin("b", 100) != null)
    // An image with unknown metadata may be narrower than requested; don't decode it forever.
    cache.reset()
    cache.complete(cache.begin("unknown-size", 500)!!, bitmap(80))
    check(cache.image("unknown-size", 500)?.width == 80)
    check(cache.begin("unknown-size", 500) == null)
}

private fun checkSubsampledDecoding() {
    val original = BufferedImage(4000, 2000, BufferedImage.TYPE_INT_RGB)
    val bytes = ByteArrayOutputStream().use { output ->
        check(ImageIO.write(original, "jpeg", output))
        output.toByteArray()
    }
    val small = decodeRasterImage(bytes, 300)!!
    check(small.width in 300..599 && small.height < 300) { "Thumbnail allocated a full-size bitmap" }
    check(decodeRasterImage(bytes)!!.width == 4000)
    check(decodeRasterImage(byteArrayOf(1, 2, 3), 300) == null)

    val epub = Files.createTempFile("reader-images-", ".epub")
    try {
        ZipOutputStream(Files.newOutputStream(epub)).use {
            it.putNextEntry(ZipEntry("image.jpg"))
            it.write(bytes)
            it.closeEntry()
        }
        for (metadataWidth in listOf(4000, 0)) {
            val resources = EpubResources(epub, mapOf("image" to EpubResourceEntry(
                "image", "image.jpg", "image/jpeg", bytes.size.toLong(), metadataWidth, 2000,
            )))
            try {
                check(resources.rasterize("image", 300)!!.width == 300)
                check(resources.rasterize("image", 600)!!.width == 600)
                check(resources.rasterize("image", 0)!!.width == 4000) { "Lightbox reused a thumbnail" }
            } finally {
                resources.dispose()
            }
        }
    } finally {
        Files.deleteIfExists(epub)
    }
}

private fun checkCellHitTesting() {
    val list = JList(arrayOf("first", "second")).apply {
        fixedCellWidth = 100
        fixedCellHeight = 100
        layoutOrientation = JList.HORIZONTAL_WRAP
        visibleRowCount = -1
        setSize(350, 200)
    }
    check(list.cellIndexAt(Point(50, 50)) == 0)
    check(list.cellIndexAt(Point(150, 50)) == 1)
    check(list.cellIndexAt(Point(250, 50)) == -1)
    check(list.cellIndexAt(Point(50, 150)) == -1)
    check(list.cellIndexAt(Point(-1, 50)) == -1)
    check(JList<String>().cellIndexAt(Point(0, 0)) == -1)
}
