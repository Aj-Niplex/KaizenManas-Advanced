package me.rerere.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SharedRootfsTest {

    @Test
    fun workspacesShareSingleGlobalRootfsWhileKeepingFilesIsolated() {
        val baseDir = Files.createTempDirectory("shared-rootfs-test").toFile()
        try {
            val manager = WorkspaceManager(baseDir)
            manager.ensureWorkspace("ws-1")
            manager.ensureWorkspace("ws-2")

            assertFalse(manager.hasRootfs("ws-1"))
            assertFalse(manager.hasRootfs("ws-2"))

            // Populate shared rootfs once
            val shared = manager.sharedLinuxDir()
            File(shared, "bin").mkdirs()
            File(shared, "bin/sh").writeText("#!/bin/sh\n")

            assertTrue(manager.hasSharedRootfs())
            assertTrue(manager.hasRootfs("ws-1"))
            assertTrue(manager.hasRootfs("ws-2"))
            assertEquals(shared, manager.linuxDir("ws-1"))
            assertEquals(shared, manager.linuxDir("ws-2"))
            assertNotEquals(manager.filesDir("ws-1"), manager.filesDir("ws-2"))

            // Deleting ws-1 must NOT remove the shared rootfs used by ws-2
            manager.writeText("ws-1", "only-ws1.txt", "a")
            manager.writeText("ws-2", "only-ws2.txt", "b")
            assertTrue(manager.deleteWorkspace("ws-1"))
            assertFalse(manager.filesDir("ws-1").exists())
            assertTrue(manager.hasSharedRootfs())
            assertTrue(manager.hasRootfs("ws-2"))
            assertEquals("b", manager.readText("ws-2", "only-ws2.txt"))
        } finally {
            baseDir.deleteRecursively()
        }
    }

    @Test
    fun legacyPerWorkspaceRootfsMigratesToSharedDirectory() {
        val baseDir = Files.createTempDirectory("shared-rootfs-migrate-test").toFile()
        try {
            val manager = WorkspaceManager(baseDir)
            manager.ensureWorkspace("ws-old")
            manager.ensureWorkspace("ws-new")

            val legacy = manager.legacyLinuxDir("ws-old")
            File(legacy, "bin").mkdirs()
            File(legacy, "bin/sh").writeText("#!/bin/sh\n")

            // Before migration, old workspace still works via fallback
            assertTrue(manager.hasRootfs("ws-old"))
            assertFalse(manager.hasSharedRootfs())

            // Migrate promotes legacy into shared
            assertTrue(manager.migrateLegacyRootfsIfNeeded(listOf("ws-old", "ws-new")))
            assertTrue(manager.hasSharedRootfs())
            assertTrue(manager.hasRootfs("ws-old"))
            assertTrue(manager.hasRootfs("ws-new"))
            assertEquals(manager.sharedLinuxDir(), manager.linuxDir("ws-old"))
            assertEquals(manager.sharedLinuxDir(), manager.linuxDir("ws-new"))
        } finally {
            baseDir.deleteRecursively()
        }
    }
}
