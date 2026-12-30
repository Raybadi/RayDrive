package com.drdisagree.teledrive.core.faces

import com.drdisagree.teledrive.data.local.entity.FaceEntity
import com.drdisagree.teledrive.data.local.entity.PersonEntity
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.document
import com.drdisagree.teledrive.data.repository.manifest
import com.drdisagree.teledrive.domain.model.Person
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {

    private val harness = SyncHarness()
    private val dao = harness.database.faceDao()
    private val people = People(
        dao, FaceModels(harness.storagePaths), harness.fetcher, unused(), harness.settings, harness.activeChannel, harness.storagePaths
    )

    @After
    fun close() = harness.close()

    private suspend fun seen(person: Long, vararg photos: String) = photos.forEach {
        dao.add(FaceEntity(fileId = it, left = 0f, top = 0f, right = 1f, bottom = 1f, print = ByteArray(4), personId = person))
    }

    private suspend fun fill(): Pair<Long, Long> {
        harness.telegram.documents = (0 until 7).map { at ->
            document(20L + at, harness.caption(manifest("p$at", "$at.jpg", size = 5).copy(mimeType = "image/jpeg", hidden = at == 6, createdAt = 1_700_000_000_000 + at * 86_400_000L)))
        }
        harness.newSync().fullResync()
        val one = dao.addPerson(PersonEntity(name = "", isHidden = false, createdAt = 1))
        val two = dao.addPerson(PersonEntity(name = "", isHidden = false, createdAt = 1))
        seen(one, "p0", "p1", "p2", "p6")
        seen(two, "p3", "p4")
        return one to two
    }

    @Test
    fun `few photos and hidden ones do not count until there is a name`() = runBlocking {
        val (one, two) = fill()
        assertEquals(listOf(Person(one, "", 3, false)), people.observe().first())
        people.rename(two, " Budi ")
        assertEquals(setOf("" to 3, "Budi" to 2), people.observe().first().map { it.name to it.photos }.toSet())
        assertEquals(listOf("p4", "p3"), people.observePhotos(two).first().map { it.id })
    }

    @Test
    fun `the same name joins two groups and a wrong photo can be taken out`() = runBlocking {
        val (one, two) = fill()
        people.rename(two, "Budi")
        people.rename(one, "budi")
        val sole = people.observe().first().single()
        assertEquals(Person(two, "Budi", 5, false), sole)
        people.takeOut(two, listOf("p0"))
        assertEquals(listOf("p4", "p3", "p2", "p1"), people.observePhotos(two).first().map { it.id })
        people.setHidden(two, true)
        assertTrue(people.observe().first().single().isHidden)
        people.forget()
        assertTrue(people.observe().first().isEmpty())
        assertTrue(dao.grouped().isEmpty())
    }
}
