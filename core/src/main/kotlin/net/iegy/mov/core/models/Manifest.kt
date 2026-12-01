package net.iegy.mov.core.models

import org.json.JSONObject

data class ManifestFile(val name: String, val size: Long, val sha256: String, val url: String)
data class Manifest(val version: Int, val files: List<ManifestFile>)

fun parseManifest(json: String): Manifest {
    val o = JSONObject(json)
    val version = o.getInt("version")
    require(version == 1) { "unsupported manifest version $version" }
    val arr = o.getJSONArray("files")
    val files = (0 until arr.length()).map {
        val f = arr.getJSONObject(it)
        val name = f.getString("name")
        require(name.isNotEmpty() && !name.contains('/') && !name.contains('\\') && name != ".." && name != ".") { "bad file name: $name" }
        ManifestFile(name, f.getLong("size"), f.getString("sha256").lowercase(), f.getString("url"))
    }
    return Manifest(version, files)
}
