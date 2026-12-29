package com.kimia.appstore.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RegistryAndroidVersionTest {
    @Test fun mapsPublicAndroidNamesToApiLevels() {
        val apps = RegistryParser.parse("""{"applications":[{"name":"App","repository":"owner/repo","minAndroid":"10"}]}""")
        assertEquals(29, apps.single().minSdk)
    }
}
