package com.zyke.message.domain

import com.zyke.message.domain.model.CustomCategory
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.nickname.NamingEdits
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.categories.CustomCategoryState
import com.zyke.message.domain.repository.CustomCategoryStore
import com.zyke.message.domain.repository.NicknameRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NamingEditsClearTest {
    private class Names : NicknameRepository {
        val flow = MutableStateFlow<Map<String, String>>(emptyMap())
        override val nicknames: StateFlow<Map<String, String>> = flow
        override fun set(key: String, name: String?) { flow.value = if (name.isNullOrBlank()) flow.value - key else flow.value + (key to name) }
    }

    private class Overrides : CategoryOverrideRepository {
        val flow = MutableStateFlow<Map<String, MessageCategory>>(emptyMap())
        override val overrides: StateFlow<Map<String, MessageCategory>> = flow
        override fun set(key: String, category: MessageCategory?) { flow.value = if (category == null) flow.value - key else flow.value + (key to category) }
        override fun clearAll() { flow.value = emptyMap() }
    }

    private val names = Names()
    private val overrides = Overrides()
    private val sip = CustomCategory("c1", "Long-term SIPs")
    private val customs = CustomCategoryStore(CustomCategoryState(listOf(sip), emptyMap()))
    private val edits = NamingEdits(names, overrides, customs)

    private fun taught() {
        names.set("bajaj", "Bajaj SIP")
        overrides.set("bajaj", MessageCategory.INVESTMENTS)
        names.set("raju", "Raju")
        customs.assign("raju", "c1")
    }

    @Test fun forgettingARuleClearsTheNameAndBothKindsOfCategory_andUndoBringsThemBack() {
        taught()
        val receipt = edits.clear(listOf("bajaj", "raju"), names = true, categories = true)
        assertEquals(emptyMap<String, String>(), names.flow.value)
        assertEquals(emptyMap<String, MessageCategory>(), overrides.flow.value)
        assertNull(customs.state.value.assignments["raju"])
        edits.undo(receipt)
        assertEquals("Bajaj SIP", names.flow.value["bajaj"])
        assertEquals(MessageCategory.INVESTMENTS, overrides.flow.value["bajaj"])
        assertEquals("c1", customs.state.value.assignments["raju"])
        assertEquals("Raju", names.flow.value["raju"])
    }

    @Test fun resettingOnlyTheCategoryLeavesTheNameAlone() {
        taught()
        val receipt = edits.clear(listOf("bajaj"), names = false, categories = true)
        assertEquals("Bajaj SIP", names.flow.value["bajaj"])
        assertNull(overrides.flow.value["bajaj"])
        edits.undo(receipt)
        assertEquals(MessageCategory.INVESTMENTS, overrides.flow.value["bajaj"])
    }

    @Test fun resettingOnlyTheNameLeavesTheCategoryAlone() {
        taught()
        val receipt = edits.clear(listOf("bajaj"), names = true, categories = false)
        assertNull(names.flow.value["bajaj"])
        assertEquals(MessageCategory.INVESTMENTS, overrides.flow.value["bajaj"])
        edits.undo(receipt)
        assertEquals("Bajaj SIP", names.flow.value["bajaj"])
    }
}
