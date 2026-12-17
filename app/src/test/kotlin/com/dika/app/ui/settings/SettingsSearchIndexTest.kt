package com.dika.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {

    private fun assertMatchesSection(query: String, expected: SettingsSection) {
        val results = SettingsSearchIndex.search(query)
        assertTrue(
            "Expected section $expected for query '$query', got ${results.map { it.destination }}",
            results.any { it.destination.section == expected },
        )
    }

    private fun assertMatchesDestination(query: String, section: SettingsSection, subpage: String) {
        val expected = SettingsDestination(section = section, subpage = subpage)
        val results = SettingsSearchIndex.search(query)
        assertTrue(
            "Expected destination $expected for query '$query', got ${results.map { it.destination }}",
            results.any { it.destination == expected },
        )
    }

    @Test
    fun `settingsSection has exactly the seven rail sections`() {
        val expectedOrder = listOf(
            SettingsSection.STATUS,
            SettingsSection.APPEARANCE,
            SettingsSection.CAR_TARIFFS,
            SettingsSection.ASSISTANT,
            SettingsSection.SCREENS_WIDGET,
            SettingsSection.DATA_SERVICES,
            SettingsSection.HELP_ABOUT,
        )
        assertEquals(expectedOrder, SettingsSection.entries)
    }

    @Test
    fun `entries cover all sections and every section has an entry`() {
        val entries: List<SettingsSearchEntry> = SettingsSearchIndex.entries
        assertTrue(entries.isNotEmpty())

        val visibleSections = setOf(
            SettingsSection.STATUS,
            SettingsSection.APPEARANCE,
            SettingsSection.CAR_TARIFFS,
            SettingsSection.ASSISTANT,
            SettingsSection.SCREENS_WIDGET,
            SettingsSection.DATA_SERVICES,
            SettingsSection.HELP_ABOUT,
        )
        assertEquals(visibleSections, entries.map { it.destination.section }.toSet())
        assertEquals(visibleSections, SettingsSection.entries.toSet())

        val ids = entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(entries.all { it.id.isNotBlank() && it.titleRu.isNotBlank() && it.titleEn.isNotBlank() })
        assertTrue(entries.any { it.keywords.isNotEmpty() })

        val defaultDest = SettingsDestination(SettingsSection.APPEARANCE)
        assertNull(defaultDest.subpage)
    }

    @Test
    fun `blank query returns empty list and limit caps results`() {
        assertTrue(SettingsSearchIndex.search("").isEmpty())
        assertTrue(SettingsSearchIndex.search("   \t\n  ").isEmpty())
        assertTrue(SettingsSearchIndex.search("a", limit = 2).size <= 2)
        assertTrue(SettingsSearchIndex.search("a").size <= 12)
    }

    @Test
    fun `search is case-insensitive across Russian, English, and keywords`() {
        assertMatchesSection("ТЕМА", SettingsSection.APPEARANCE)
        assertMatchesSection("Theme", SettingsSection.APPEARANCE)
        assertMatchesDestination("WEBHOOK", SettingsSection.DATA_SERVICES, "webhook")
        assertMatchesDestination("HuD", SettingsSection.SCREENS_WIDGET, "hud")
    }

    @Test
    fun `search resolves section queries for appearance, tariffs, status, assistant, and help`() {
        listOf("тема", "theme", "автомобиль", "силуэт", "car").forEach {
            assertMatchesSection(it, SettingsSection.APPEARANCE)
        }
        listOf("тариф", "tariff").forEach {
            assertMatchesSection(it, SettingsSection.CAR_TARIFFS)
        }
        listOf("монитор", "процессор", "adb", "лог").forEach {
            assertMatchesSection(it, SettingsSection.STATUS)
        }
        listOf("голос", "помощник", "voice").forEach {
            assertMatchesSection(it, SettingsSection.ASSISTANT)
        }
        listOf("обновлен", "верси", "справк").forEach {
            assertMatchesSection(it, SettingsSection.HELP_ABOUT)
        }
    }

    @Test
    fun `search resolves subpage queries for screens, widget, and data services`() {
        listOf("виджет", "белый список", "whitelist").forEach {
            assertMatchesDestination(it, SettingsSection.SCREENS_WIDGET, "widget")
        }
        listOf("приборка", "cluster").forEach {
            assertMatchesDestination(it, SettingsSection.SCREENS_WIDGET, "cluster")
        }
        listOf("hud", "проекц").forEach {
            assertMatchesDestination(it, SettingsSection.SCREENS_WIDGET, "hud")
        }
        listOf("слепые", "blind").forEach {
            assertMatchesDestination(it, SettingsSection.SCREENS_WIDGET, "blind_spot")
        }
        listOf("сплит", "разделен").forEach {
            assertMatchesDestination(it, SettingsSection.SCREENS_WIDGET, "split")
        }
        listOf("telegram", "телеграм").forEach {
            assertMatchesDestination(it, SettingsSection.DATA_SERVICES, "telegram")
        }
        listOf("вебхук", "webhook", "телеметрия").forEach {
            assertMatchesDestination(it, SettingsSection.DATA_SERVICES, "webhook")
        }
        listOf("бэкап", "пресет", "backup").forEach {
            assertMatchesDestination(it, SettingsSection.DATA_SERVICES, "backup")
        }
    }
}
