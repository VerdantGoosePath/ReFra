package com.dot.gallery

import com.dot.gallery.domain.util.compactFolderPath
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesPathGroupingTest {
    @Test
    fun truncatesOnlyLongPaths() {
        assertEquals(".../a/b/c", compactFolderPath("/path/folder/subfolder/foo/bar/baz/a/b/c"))
        assertEquals("/a/b/c", compactFolderPath("/a/b/c"))
        assertEquals("/", compactFolderPath("/"))
    }
}
