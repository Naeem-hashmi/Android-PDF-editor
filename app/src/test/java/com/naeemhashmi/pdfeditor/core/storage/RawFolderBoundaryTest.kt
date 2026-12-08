package com.naeemhashmi.pdfeditor.core.storage

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class RawFolderBoundaryTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun rawFoldersCannotEscapeIntoSiblingPrivateStorageOrThroughLinks() {
        val shared = folder.newFolder("shared")
        val private = folder.newFolder("private")
        val child = File(shared,"documents").apply { mkdirs() }
        assertTrue(isSharedStorageFolder(shared,shared))
        assertTrue(isSharedStorageFolder(child,shared))
        assertFalse(isSharedStorageFolder(private,shared))
        assertFalse(isSharedStorageFolder(File(shared,"../private"),shared))
        val link = File(shared,"escape")
        Files.createSymbolicLink(link.toPath(),private.toPath())
        assertFalse(isSharedStorageFolder(link,shared))
    }
}
