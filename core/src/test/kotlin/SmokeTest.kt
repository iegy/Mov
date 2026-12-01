import net.iegy.mov.core.AppInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class SmokeTest {
    @Test fun appIdentity() {
        assertEquals("net.iegy.mov", AppInfo.PACKAGE)
        assertEquals(24000, AppInfo.SAMPLE_RATE)
    }
}
