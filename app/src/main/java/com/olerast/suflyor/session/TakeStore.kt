package com.olerast.suflyor.session

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** One compressed atomic snapshot per script. Call only on the serial history worker. */
internal class TakeStore(private val root: File) {
    private fun file(id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9_-]+")))
        return File(root, "$id.gz")
    }

    fun exists(id: String) = file(id).isFile

    fun delete(id: String) {
        Files.deleteIfExists(file(id).toPath())
    }

    fun read(id: String): JSONArray {
        if (!exists(id)) return JSONArray()
        val json = GZIPInputStream(file(id).inputStream().buffered()).bufferedReader().use { it.readText() }
        val obj = JSONObject(json)
        val texts = obj.getJSONArray("texts")
        val takes = obj.getJSONArray("takes")
        repeat(takes.length()) {
            val take = takes.getJSONObject(it)
            take.put("text", texts.getString(take.getInt("text")))
        }
        return takes
    }

    fun write(id: String, takes: JSONArray) {
        val texts = mutableListOf<String>()
        val packed = JSONArray()
        repeat(minOf(5, takes.length())) { i ->
            val take = takes.getJSONObject(i)
            val text = take.getString("text")
            val index = texts.indexOf(text).takeIf { it >= 0 } ?: texts.size.also { texts.add(text) }
            val entry = JSONObject()
            for (key in take.keys()) if (key != "text") entry.put(key, take.get(key))
            packed.put(entry.put("text", index))
        }
        val target = file(id)
        root.mkdirs()
        val tmp = File(root, "$id.tmp")
        try {
            GZIPOutputStream(tmp.outputStream().buffered()).bufferedWriter().use {
                it.write(JSONObject().put("texts", JSONArray(texts)).put("takes", packed).toString())
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
}
