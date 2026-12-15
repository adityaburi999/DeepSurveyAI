package com.deepsurvey.ai

import com.deepsurvey.ai.data.remote.SurveyAnalysisResult
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyAnalysisResultTest {

    @Test
    fun parsesDeepSeekJsonCorrectly() {
        val json = """
            {
              "question": "Which shopping category do you purchase most frequently?",
              "type": "multiple_choice",
              "profile_match": true,
              "suggested_answer": "Electronics",
              "confidence": 0.95,
              "reason": "Matches the user's recorded preferences",
              "requires_user_input": false,
              "contradiction_detected": false
            }
        """.trimIndent()

        val result = Gson().fromJson(json, SurveyAnalysisResult::class.java)
        assertEquals("Which shopping category do you purchase most frequently?", result.question)
        assertEquals("multiple_choice", result.type)
        assertTrue(result.profileMatch)
        assertEquals("Electronics", result.suggestedAnswer)
        assertEquals(0.95, result.confidence, 0.001)
        assertFalse(result.requiresUserInput)
        assertFalse(result.contradictionDetected)
    }
}
