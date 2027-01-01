package me.kavishdevar.librepods.core.bluetooth.aacp

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandshakeAnswersTest {
    private val answers = HandshakeAnswers()
    private var sends = 0

    private fun TestScope.answerAfter(ms: Long, on: HandshakeAnswers = answers) = launch {
        delay(ms)
        on.received()
    }

    @Test
    fun anAnswerAtOnce() = runTest {
        // It can come in before the waiting starts
        assertTrue(answers.sendAndAwait { sends++; answers.received() })
        assertEquals(1, sends)
        assertEquals(0, currentTime)
    }

    @Test
    fun aLateAnswer() = runTest {
        answerAfter(840)
        assertTrue(answers.sendAndAwait { sends++ })
        assertEquals(1, sends)
        assertEquals(840, currentTime)
    }

    @Test
    fun anAnswerAfterTheResend() = runTest {
        answerAfter(1_500)
        assertTrue(answers.sendAndAwait { sends++ })
        assertEquals(2, sends)
        assertEquals(1_500, currentTime)
    }

    @Test
    fun noAnswer() = runTest {
        assertFalse(answers.sendAndAwait { sends++ })
        assertEquals(2, sends)
        assertEquals(2_000, currentTime)
    }

    @Test
    fun anOlderSocketsAnswerReleasesNothing() = runTest {
        answerAfter(100, on = HandshakeAnswers())
        assertFalse(answers.sendAndAwait { sends++ })
        assertEquals(2_000, currentTime)
    }

    @Test
    fun theSecondSetupWaitsForItsOwnAnswer() = runTest {
        answers.received()
        answerAfter(300)
        assertTrue(answers.sendAndAwait { sends++ })
        assertEquals(300, currentTime)
    }
}
