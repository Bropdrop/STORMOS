package com.stackbleedctrl.pollen.tasks

import org.junit.Assert.*
import org.junit.Test

class FieldMissionReceiptsTest {
    @Test fun transportAndEarlierMessagesCannotConfirmTheCurrentReply() {
        val receipts = FieldMissionReceipts()
        receipts.start("first", "samsung")
        receipts.transfer("first", true)
        assertEquals(0, receipts.replyCount)
        assertFalse(receipts.reply("first", "different session"))
        assertFalse(receipts.reply("other message", "samsung"))
        assertTrue(receipts.reply("first", "samsung"))
        assertFalse(receipts.reply("first", "samsung"))
        receipts.start("next", "samsung")
        receipts.transfer("next", true)
        assertEquals("next", receipts.latestSentId)
        assertFalse(receipts.confirmed("next"))
        assertEquals(1, receipts.replyCount)
    }

    @Test fun fastReplySurvivesALateTransportCallback() {
        val receipts = FieldMissionReceipts()
        receipts.start("request", "motorola")
        assertTrue(receipts.reply("request", "motorola"))
        receipts.transfer("request", false)
        assertTrue(receipts.confirmed("request"))
        receipts.start("failed", "motorola")
        receipts.transfer("failed", false)
        assertEquals("request", receipts.latestSentId)
        assertEquals(1, receipts.sentCount)
        assertTrue(receipts.reply("failed", "motorola"))
        assertEquals("failed", receipts.latestSentId)
    }
}
