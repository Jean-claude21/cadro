package digital.kete.cadro.domain.filming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoachTest {
    private val coach = Coach()
    private var now = 0L
    private fun hold(sight: Sight, ms: Long): Advice? { var last: Advice? = null; val end = now + ms; while (now <= end) { last = coach.judge(sight, now); now += 100 }; return last }
    private fun face(top: Float) = Face(.4f, top, .6f, top + .15f)

    @Test fun aShortShakeIsNotAProblem() { assertNull(hold(Sight(tilt = 15f), 500)); assertNull(hold(Sight(tilt = 0f), 500)) }

    @Test fun itDoesNotBlinkAroundTheLimit() {
        assertEquals(Advice.TILT, hold(Sight(tilt = 6f), 1_200))
        assertEquals("almost straight is not straight", Advice.TILT, hold(Sight(tilt = 4f), 3_000))
        assertNull(hold(Sight(tilt = 1f), 1_000))
        assertNull(hold(Sight(tilt = 4f), 3_000))
    }

    @Test fun lyingFlatIsAChoice() = assertNull(hold(Sight(tilt = null, lux = 100f), 3_000))

    @Test fun theHairCountsAsTheHead() {
        assertNull(hold(Sight(face = face(.05f)), 2_000))
        assertEquals(Advice.HEAD, hold(Sight(face = face(.01f)), 2_000))
    }

    @Test fun aHeadThatLeftByTheTopIsRemembered() {
        hold(Sight(face = face(.0f)), 300)
        assertEquals(Advice.HEAD, hold(Sight(), 2_000))
        assertNull("after a while nobody is there any more", hold(Sight(), 6_000))
    }

    @Test fun handsOnlyHaveNoHead() = assertNull(hold(Sight(tilt = 0f, lux = 300f), 5_000))

    @Test fun lightFromExposure() {
        // f/1.8, 1/30 s, ISO 200: about 122 lux, a living room in the evening.
        assertEquals(121.5, lux(1 / 30.0, 200, 1.8f).toDouble(), 1.0)
        assertEquals(Advice.DARK, hold(Sight(lux = lux(1 / 15.0, 3200, 1.8f)), 2_000))
    }

    @Test fun aFaceOnTheSensorStandsUpright() {
        // 4:3 sensor on its side, back camera: the top of the picture is the left of the sensor.
        val back = upright(0f, 1400f, 400f, 1600f, 4000f, 3000f, 90)
        assertEquals(0f, back.top, .001f); assertEquals(.1f, back.bottom, .001f); assertEquals(.5f, (back.left + back.right) / 2, .001f)
        // Front camera: the top is the right of the sensor.
        val front = upright(3600f, 1400f, 4000f, 1600f, 4000f, 3000f, 270)
        assertEquals(0f, front.top, .001f); assertEquals(.1f, front.bottom, .001f)
    }

    @Test fun lookingAwayNeedsMostPictures() {
        assertNull("nobody", looksAway(emptyList(), 6))
        assertNull("too few", looksAway(List(3) { 40f to 0f }, 6))
        assertEquals(false, looksAway(List(3) { 0f to 0f } + List(3) { 40f to 0f }, 6))
        assertEquals(true, looksAway(List(1) { 0f to 0f } + List(4) { 40f to 0f }, 6))
    }

    @Test fun aLyingPhoneSeesAnUprightFaceToo() {
        assertEquals(Face(.25f, .1f, .5f, .4f), upright(400f, 90f, 800f, 360f, 1600f, 900f, 0))
        assertEquals(Face(.5f, .6f, .75f, .9f), upright(400f, 90f, 800f, 360f, 1600f, 900f, 180))
    }

    @Test fun aLyingPhoneIsNotLeaning() {
        assertEquals(0f, leanOf(-90f, 1)!!, .01f); assertEquals(0f, leanOf(90f, 3)!!, .01f); assertEquals(8f, leanOf(-82f, 1)!!, .01f)
        assertEquals(-5f, leanOf(-5f, 0)!!, .01f); assertNull(leanOf(null, 1))
    }
}
