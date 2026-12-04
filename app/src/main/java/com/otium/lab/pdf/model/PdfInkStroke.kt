package com.otium.lab.pdf.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class PdfInkStroke(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val colorArgb: Long,
    val strokeWidthNorm: Float = 0.004f,
    val points: List<NormalizedPoint>,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toPointsJson(): String {
        val arr = JSONArray()
        for (p in points) {
            arr.put(JSONObject().apply {
                put("x", p.x.toDouble())
                put("y", p.y.toDouble())
            })
        }
        return arr.toString()
    }

    companion object {
        fun parsePointsJson(json: String): List<NormalizedPoint> {
            val list = mutableListOf<NormalizedPoint>()
            runCatching {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        NormalizedPoint(
                            x = obj.optDouble("x", 0.0).toFloat(),
                            y = obj.optDouble("y", 0.0).toFloat()
                        )
                    )
                }
            }
            return list
        }
    }
}
