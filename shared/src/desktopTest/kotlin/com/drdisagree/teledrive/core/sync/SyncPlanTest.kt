package com.drdisagree.teledrive.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncPlanTest {

    private fun here(hash: String) = LocalFile(hash.length.toLong(), hash)
    private fun there(id: String, hash: String?, busy: Boolean = false) = RemoteFile(id, hash?.length?.toLong() ?: 3, hash, busy)
    private fun known(id: String, hash: String) = KnownFile(id, hash.length.toLong(), hash)

    private fun plan(local: LocalFile?, remote: RemoteFile?, known: KnownFile?) = SyncPlan.of(
        listOfNotNull(local).associateBy { "a" }, listOfNotNull(remote).associateBy { "a" }, listOfNotNull(known).associateBy { "a" }
    ).singleOrNull()

    @Test
    fun `without a memory nothing is removed`() {
        assertEquals(SyncStep.Upload("a"), plan(here("one"), null, null))
        assertEquals(SyncStep.Download("a", "f"), plan(null, there("f", "one"), null))
        assertEquals(SyncStep.Link("a", "f"), plan(here("one"), there("f", "one"), null))
        assertEquals(SyncStep.KeepBoth("a", "f"), plan(here("one"), there("f", "two"), null))
    }

    @Test
    fun `one side changing wins over the other staying`() {
        val memory = known("f", "one")
        assertNull(plan(here("one"), there("f", "one"), memory))
        assertEquals(SyncStep.NewVersion("a", "f"), plan(here("two"), there("f", "one"), memory))
        assertEquals(SyncStep.Download("a", "f"), plan(here("one"), there("f", "two"), memory))
        assertEquals(SyncStep.KeepBoth("a", "f"), plan(here("two"), there("f", "six"), memory))
        assertEquals(SyncStep.Link("a", "f"), plan(here("two"), there("f", "two"), memory))
        assertEquals(SyncStep.Download("a", "g"), plan(here("one"), there("g", "two"), memory))
    }

    @Test
    fun `a change beats a removal`() {
        val memory = known("f", "one")
        assertEquals(SyncStep.RemoveOnDrive("a", "f"), plan(null, there("f", "one"), memory))
        assertEquals(SyncStep.RemoveHere("a"), plan(here("one"), null, memory))
        assertEquals(SyncStep.Download("a", "f"), plan(null, there("f", "two"), memory))
        assertEquals(SyncStep.Upload("a"), plan(here("two"), null, memory))
        assertEquals(SyncStep.Forget("a"), plan(null, null, memory))
    }

    @Test
    fun `files that are still going up are left alone`() {
        assertNull(plan(here("two"), there("f", null, busy = true), known("f", "one")))
        assertNull(plan(null, there("f", null, busy = true), known("f", "one")))
    }

    @Test
    fun `an old file without a hash counts as the same while its size is`() {
        assertNull(plan(here("one"), there("f", null), known("f", "one")))
        assertEquals(SyncStep.Download("a", "f"), plan(here("four"), there("f", null), known("f", "four")))
    }

    @Test
    fun `moving is not removing`() {
        assertEquals(
            listOf<SyncStep>(SyncStep.RenameOnDrive("a", "b/a", "f")),
            SyncPlan.of(mapOf("b/a" to here("one")), mapOf("a" to there("f", "one")), mapOf("a" to known("f", "one")))
        )
        assertEquals(
            listOf<SyncStep>(SyncStep.RenameHere("a", "b/a")),
            SyncPlan.of(mapOf("a" to here("one")), mapOf("b/a" to there("f", "one")), mapOf("a" to known("f", "one")))
        )
    }
}
