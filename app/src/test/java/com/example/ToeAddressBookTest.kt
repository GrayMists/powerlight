package com.example

import com.example.data.remote.ToeAddress
import com.example.data.remote.ToeAddressBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToeAddressBookTest {

    private val a = ToeAddress("Чортків (Чортківська ОТГ), вул. Антонича", "6.1#Пд", """{"id":1,"city":{"value":919}}""")
    private val b = ToeAddress("Тернопіль (Тернопільська ОТГ), вул. Руська, буд. 1", "3.2")
    private val c = ToeAddress("Тернопіль (Тернопільська ОТГ), вул. Руська, буд. 2", "6.1")
    private val d = ToeAddress("Тернопіль (Тернопільська ОТГ), вул. Руська, буд. 3", "4.1")
    private val full = ToeAddressBook().save(a).save(b).save(c)

    @Test
    fun keepsThreeAddressesAndShowsTheLastSaved() {
        assertEquals(listOf(a, b, c), full.items)
        assertEquals(c, full.active)
        assertFalse(full.canSave(d.address))
        assertEquals(full, full.save(d))
    }

    @Test
    fun savingTheSameAddressUpdatesItEvenWhenFull() {
        assertTrue(full.canSave(b.address))
        val moved = full.save(b.copy(queueKey = "2.1"))
        assertEquals(3, moved.items.size)
        assertEquals("2.1", moved.active!!.queueId)
    }

    @Test
    fun switchesAndRemoves() {
        val onA = full.select(a.address)
        assertEquals("6.1", onA.active!!.queueId)
        assertEquals(onA, onA.select("невідома адреса"))
        assertEquals(b, onA.remove(a.address).active)
        assertEquals(a, onA.remove(b.address).active)
        assertNull(ToeAddressBook().save(a).remove(a.address).active)
    }

    @Test
    fun survivesStorage() {
        assertEquals(full, ToeAddressBook.fromJson(full.toJson()))
        assertEquals(ToeAddressBook(), ToeAddressBook.fromJson("зіпсовано"))
    }

    @Test
    fun shortNameDropsCommunity() {
        assertEquals("Чортків, вул. Антонича", a.shortName)
    }
}
