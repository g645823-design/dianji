package com.example.autoclicker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedScript(
    val id: String,
    val name: String,
    val mode: String,
    val loopCount: Int = 0,
    val speedFactor: Float = 1.0f,
    val updatedAt: Long = System.currentTimeMillis(),
    val steps: List<ActionStep>
)

class ScriptStorageManager(context: Context) {

    private val saveDir = File(context.filesDir, "scripts").apply {
        if (!exists()) mkdirs()
    }

    fun saveScript(script: SavedScript): Boolean {
        return try {
            val json = JSONObject().apply {
                put("id", script.id)
                put("name", script.name)
                put("mode", script.mode)
                put("loopCount", script.loopCount)
                put("speedFactor", script.speedFactor.toDouble())
                put("updatedAt", System.currentTimeMillis())

                val stepArray = JSONArray()
                script.steps.forEach { step ->
                    stepArray.put(
                        JSONObject().apply {
                            put("startX", step.startX.toDouble())
                            put("startY", step.startY.toDouble())
                            put("endX", step.endX.toDouble())
                            put("endY", step.endY.toDouble())
                            put("durationMs", step.durationMs)
                            put("delayAfterMs", step.delayAfterMs)
                            put("type", step.type.name)
                        }
                    )
                }
                put("steps", stepArray)
            }

            val file = File(saveDir, "${sanitizeFileName(script.id)}.json")
            file.writeText(json.toString(2), Charsets.UTF_8)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun loadAllScripts(): List<SavedScript> {
        val files = saveDir.listFiles { file -> file.extension == "json" } ?: return emptyList()
        return files.mapNotNull { parseFile(it) }
            .sortedByDescending { it.updatedAt }
    }

    fun deleteScript(id: String): Boolean {
        val file = File(saveDir, "${sanitizeFileName(id)}.json")
        return file.exists() && file.delete()
    }

    private fun parseFile(file: File): SavedScript? {
        return try {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            val stepArray = json.optJSONArray("steps") ?: JSONArray()
            val steps = mutableListOf<ActionStep>()

            for (i in 0 until stepArray.length()) {
                val item = stepArray.getJSONObject(i)
                val typeStr = item.optString("type", ActionType.CLICK.name)
                val type = runCatching { ActionType.valueOf(typeStr) }.getOrDefault(ActionType.CLICK)

                steps.add(
                    ActionStep(
                        startX = item.getDouble("startX").toFloat(),
                        startY = item.getDouble("startY").toFloat(),
                        endX = item.optDouble("endX", item.getDouble("startX")).toFloat(),
                        endY = item.optDouble("endY", item.getDouble("startY")).toFloat(),
                        durationMs = item.optLong("durationMs", 25L),
                        delayAfterMs = item.optLong("delayAfterMs", 100L),
                        type = type
                    )
                )
            }

            SavedScript(
                id = json.getString("id"),
                name = json.optString("name", "未命名存档"),
                mode = json.optString("mode", "RECORD"),
                loopCount = json.optInt("loopCount", 0),
                speedFactor = json.optDouble("speedFactor", 1.0).toFloat(),
                updatedAt = json.optLong("updatedAt", file.lastModified()),
                steps = steps
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}
