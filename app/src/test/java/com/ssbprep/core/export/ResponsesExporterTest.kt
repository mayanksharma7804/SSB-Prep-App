package com.ssbprep.core.export

import com.ssbprep.core.model.TestType
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsesExporterTest {
    @Test fun watAndSrtTextFormat() {
        val text = ResponsesExporter.toText(
            listOf(
                ExportSection(TestType.WAT, 3, listOf("Courage", "Team"), listOf("Courage helps a leader act.", "")),
                ExportSection(TestType.SRT, 3, listOf("He saw a fire in the village."), listOf("Called for help and organised buckets.")),
            ),
        )
        assertTrue(text.contains("WAT Test 3\n"))
        assertTrue(text.contains("1. Courage - Courage helps a leader act.\n"))
        assertTrue(text.contains("2. Team - (no response)\n"))
        assertTrue(text.contains("SRT Test 3\n"))
        assertTrue(text.contains("1. He saw a fire in the village.\n   Response: Called for help and organised buckets.\n"))
    }

    @Test fun tatLabels() {
        assertTrue(itemLabel(TestType.TAT, 0, "res:tat_1_01") == "Picture 1")
        assertTrue(itemLabel(TestType.TAT, 11, "blank") == "Picture 12 (blank slide)")
    }
}
