package app.vii.player

import app.vii.player.data.model.SubtitleFormat
import app.vii.player.player.AssSubtitleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssSubtitleEngineTest {

    @Test
    fun parsesAssStylesAlignmentColorAndTimingDelay() {
        val ass = """
            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, Alignment, Bold, Italic
            Style: Default,Manrope,20,&H00E4D9F0,2,0,0
            Style: Sign,Fraunces,24,&H00ACA0C1,8,-1,0

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:04.50,Default,,0,0,0,,{\i1}Night lanterns\Nunder cherry blossoms
            Dialogue: 0,0:00:02.00,0:00:03.00,Sign,,0,0,0,,{\an8}Kyoto Station
        """.trimIndent()

        val cues = AssSubtitleEngine.parse(ass, SubtitleFormat.ASS)
        assertEquals(2, cues.size)

        val first = cues[0]
        assertEquals(1000L, first.startMs)
        assertEquals(4500L, first.endMs)
        assertEquals("Night lanterns\nunder cherry blossoms", first.text)
        assertTrue(first.italic)
        assertEquals(0xFFF0D9E4L, first.colorArgb)

        val sign = cues[1]
        assertEquals(8, sign.alignment)
        assertTrue(sign.bold)
        assertEquals("Kyoto Station", sign.text)

        // With +500ms delay, cue starting at 1000ms should not appear at 1200ms, but appears at 1600ms.
        assertTrue(AssSubtitleEngine.activeCuesAt(cues, positionMs = 1200L, delayMs = 500L).isEmpty())
        assertEquals(1, AssSubtitleEngine.activeCuesAt(cues, positionMs = 1600L, delayMs = 500L).size)
    }

    @Test
    fun parsesSrtWithHtmlFormatting() {
        val srt = """
            1
            00:00:05,250 --> 00:00:08,750
            <i>Quiet rain</i> on the roof.
        """.trimIndent()

        val cues = AssSubtitleEngine.parse(srt, SubtitleFormat.SRT)
        assertEquals(1, cues.size)
        assertEquals(5250L, cues[0].startMs)
        assertEquals(8750L, cues[0].endMs)
        assertEquals("Quiet rain on the roof.", cues[0].text)
        assertTrue(cues[0].italic)
    }
}
