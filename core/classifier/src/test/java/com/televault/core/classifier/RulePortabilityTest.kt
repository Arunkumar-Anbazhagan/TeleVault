package com.televault.core.classifier

import com.televault.core.common.model.DestinationType
import com.televault.core.data.database.entity.RuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulePortabilityTest {

    private val sampleRules = listOf(
        RuleEntity(
            id = 1,
            priority = 5,
            name = "Work, Receipts",
            pathPattern = "(?i).*receipts.*",
            filenamePattern = "*.pdf",
            mimeTypePattern = "application/pdf",
            minSizeBytes = 1024L,
            maxSizeBytes = 10485760L,
            destinationTopic = "Receipts",
            destinationType = DestinationType.TELEGRAM_TOPIC,
            isEncrypted = true,
            isEnabled = true
        ),
        RuleEntity(
            id = 2,
            priority = 20,
            name = "Screenshots",
            pathPattern = "(?i).*screenshots.*",
            destinationTopic = "Screenshots",
            destinationType = DestinationType.TELEGRAM_TOPIC,
            isEncrypted = false,
            isEnabled = true
        )
    )

    @Test
    fun roundTripJson_preservesAllFields() {
        val json = RulePortability.exportToJson(sampleRules)
        val imported = RulePortability.importRules(json, RuleFormat.JSON)

        assertEquals(2, imported.size)
        assertEquals("Work, Receipts", imported[0].name)
        assertEquals("(?i).*receipts.*", imported[0].pathPattern)
        assertEquals("*.pdf", imported[0].filenamePattern)
        assertEquals("application/pdf", imported[0].mimeTypePattern)
        assertEquals(1024L, imported[0].minSizeBytes)
        assertEquals(10485760L, imported[0].maxSizeBytes)
        assertEquals("Receipts", imported[0].destinationTopic)
        assertTrue(imported[0].isEncrypted)
        assertEquals(0L, imported[0].id)
    }

    @Test
    fun roundTripCsv_preservesQuotedCommasAndFields() {
        val csv = RulePortability.exportToCsv(sampleRules)
        val imported = RulePortability.importRules(csv, RuleFormat.CSV)

        assertEquals(2, imported.size)
        assertEquals("Work, Receipts", imported[0].name)
        assertEquals("Receipts", imported[0].destinationTopic)
        assertTrue(imported[0].isEncrypted)
        assertEquals("Screenshots", imported[1].name)
        assertEquals(null, imported[1].filenamePattern)
    }

    @Test
    fun autoDetectsFormatWithoutHint() {
        val json = RulePortability.exportToJson(sampleRules)
        val csv = RulePortability.exportToCsv(sampleRules)

        assertEquals(2, RulePortability.importRules(json).size)
        assertEquals(2, RulePortability.importRules(csv).size)
    }
}
