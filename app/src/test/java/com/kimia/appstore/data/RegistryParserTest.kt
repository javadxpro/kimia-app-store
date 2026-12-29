package com.kimia.appstore.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistryParserTest {
    @Test fun parsesMultipleRepositoriesAndPins() {
        val apps = RegistryParser.parse("""{"applications":[{"name":"One","repository":"owner/one","packageName":"com.example.one","trustedSha256":"${"a".repeat(64)}"},{"name":"Two","repository":"owner/two"}]}""")
        assertEquals(2, apps.size)
        assertEquals("owner/one", apps.first().repository)
        assertEquals(64, apps.first().trustedSha256?.length)
    }

    @Test(expected = RegistryException::class)
    fun rejectsInvalidRepository() {
        RegistryParser.parse("""{"applications":[{"name":"Bad","repository":"not-a-repo"}]}""")
    }

    @Test(expected = RegistryException::class)
    fun rejectsDuplicateIds() {
        RegistryParser.parse("""{"applications":[{"id":"same","name":"One","repository":"owner/one"},{"id":"same","name":"Two","repository":"owner/two"}]}""")
    }

    @Test fun parsesExactAssetAndApkVersionMetadata() {
        val app = RegistryParser.parse("""{"applications":[{"name":"Blender","repository":"owner/blender","minAndroid":"8.0","assetName":"blender.apk","versionName":"0.1-m1"}]}""").single()
        assertEquals(26, app.minSdk)
        assertEquals("blender.apk", app.assetName)
        assertEquals("0.1-m1", app.versionName)
    }
}
