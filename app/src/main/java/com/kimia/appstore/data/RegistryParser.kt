package com.kimia.appstore.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class RegistryException(message: String) : Exception(message)

object RegistryParser {
    private val repoPart = Regex("^[A-Za-z0-9_.-]+$")
    private val packagePart = Regex("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+$")
    private val sha256 = Regex("^[0-9a-fA-F]{64}$")

    fun parse(text: String): List<RegistryApp> {
        if (text.length > 2_000_000) throw RegistryException("Registry is too large")
        val root = runCatching { JSONObject(text) }.getOrElse {
            val array = runCatching { JSONArray(text) }.getOrElse {
                throw RegistryException("Registry must be a JSON object or array")
            }
            return parseArray(array)
        }
        val array = root.optJSONArray("applications")
            ?: throw RegistryException("Missing applications array")
        return parseArray(array)
    }

    private fun parseArray(array: JSONArray): List<RegistryApp> {
        if (array.length() == 0) throw RegistryException("Registry contains no applications")
        val result = mutableListOf<RegistryApp>()
        val ids = mutableSetOf<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw RegistryException("Application entry $index is not an object")
            val app = parseApp(item, index)
            if (!ids.add(app.id)) throw RegistryException("Duplicate application id: ${app.id}")
            result.add(app)
        }
        return result
    }

    private fun parseApp(item: JSONObject, index: Int): RegistryApp {
        val name = item.optString("name").trim()
        if (name.isBlank()) throw RegistryException("Application $index has no name")
        val repository = readRepository(item)
        val packageName = item.optString("packageName", "").trim()
        if (packageName.isNotEmpty() && !packagePart.matches(packageName)) {
            throw RegistryException("Invalid package name for $name")
        }
        val id = item.optString("id", packageName.ifBlank { repository.replace('/', '.') }).trim()
        if (id.isBlank() || !id.matches(Regex("^[A-Za-z0-9_.-]+$"))) {
            throw RegistryException("Invalid application id for $name")
        }
        val minSdk = when {
            item.has("minSdk") -> item.optInt("minSdk", 33).coerceAtLeast(33)
            else -> parseAndroidVersion(item.optString("minAndroid", "13"))
        }
        val trustedSha = item.optString("trustedSha256", null).orEmpty().lowercase(Locale.ROOT)
        val trustedCertificate = item.optString("trustedCertificateSha256", null)
            .orEmpty().lowercase(Locale.ROOT)
        if (trustedSha.isNotEmpty() && !sha256.matches(trustedSha)) {
            throw RegistryException("Invalid trustedSha256 for $name")
        }
        if (trustedCertificate.isNotEmpty() && !sha256.matches(trustedCertificate)) {
            throw RegistryException("Invalid trustedCertificateSha256 for $name")
        }
        val icon = item.optString("iconUrl", null).orEmpty()
        if (icon.isNotEmpty() && !icon.startsWith("https://")) {
            throw RegistryException("Icon URL must use HTTPS for $name")
        }
        val screenshots = stringArray(item.optJSONArray("screenshots")).map { url ->
            if (!url.startsWith("https://")) throw RegistryException("Screenshot URL must use HTTPS for $name")
            url
        }
        val channel = runCatching {
            ReleaseChannel.valueOf(item.optString("channel", "STABLE").uppercase(Locale.ROOT))
        }.getOrDefault(ReleaseChannel.STABLE)
        val assetName = item.optString("assetName", null).orEmpty().trim().ifBlank { null }
        if (assetName != null && (assetName.contains('/') || assetName.contains('\\') || !assetName.endsWith(".apk", ignoreCase = true))) {
            throw RegistryException("assetName must be a standalone APK file name for $name")
        }
        val versionName = item.optString("versionName", null).orEmpty().trim().ifBlank { null }
        return RegistryApp(
            id = id,
            name = name,
            packageName = packageName,
            owner = repository.substringBefore('/'),
            repo = repository.substringAfter('/'),
            category = item.optString("category", "Other").ifBlank { "Other" },
            description = item.optString("description", ""),
            features = stringArray(item.optJSONArray("features")),
            iconUrl = icon.ifBlank { null },
            screenshotUrls = screenshots,
            featured = item.optBoolean("featured", false),
            minSdk = minSdk,
            supportedAbis = stringArray(item.optJSONArray("supportedAbis")),
            channel = channel,
            trustedSha256 = trustedSha.ifBlank { null },
            trustedCertificateSha256 = trustedCertificate.ifBlank { null },
            assetName = assetName,
            versionName = versionName,
        )
    }

    private fun readRepository(item: JSONObject): String {
        val direct = item.optString("repository", "").trim()
        if (direct.isNotEmpty()) return validateRepository(direct)
        val obj = item.optJSONObject("repository")
        if (obj != null) {
            return validateRepository("${obj.optString("owner")}/${obj.optString("name")}")
        }
        val owner = item.optString("owner", "").trim()
        val repo = item.optString("repo", item.optString("repositoryName", "")).trim()
        return validateRepository("$owner/$repo")
    }

    private fun validateRepository(value: String): String {
        val parts = value.split('/')
        if (parts.size != 2 || parts.any { !repoPart.matches(it) }) {
            throw RegistryException("Invalid GitHub repository: $value")
        }
        return value
    }

    private fun parseAndroidVersion(value: String): Int {
        val match = Regex("(\\d+)(?:\\.(\\d+))?").find(value) ?: return 33
        val major = match.groupValues[1].toIntOrNull() ?: return 33
        val minor = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
        return when (major) {
            4 -> 14
            5 -> 21
            6 -> 23
            7 -> 24
            8 -> 26
            9 -> 28
            10 -> 29
            11 -> 30
            12 -> if (minor == 1) 32 else 31
            13 -> 33
            14 -> 34
            15 -> 35
            else -> if (major in 1..3) major else 35
        }
    }

    private fun stringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }
}
