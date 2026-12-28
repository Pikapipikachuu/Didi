package com.didi.coach

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DidiAdvice(
    val say: String,
    val x: Float?,
    val y: Float?,
    val mistake: Boolean
)

class GeminiMentorClient(private val proxyUrl: String) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private var lastAdviceSay: String = ""

    fun askNextStep(jpegBase64: String, goal: String): DidiAdvice {
        val payload = JSONObject()
            .put("jpegBase64", jpegBase64)
            .put("goal", goal)

        val req = Request.Builder()
            .url(proxyUrl)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val root = JSONObject(raw)
            val text = root
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()

            val parsed = JSONObject(text)
            var say = parsed.optString("say", "Screen thoda blur hai, scroll karke dekho.")
            if (say == lastAdviceSay) {
                say = "Wahi step abhi bhi open hai — upar ya neeche check karo."
            }
            lastAdviceSay = say

            val x = if (parsed.isNull("x")) null else parsed.optDouble("x").toFloat()
            val y = if (parsed.isNull("y")) null else parsed.optDouble("y").toFloat()
            val mistake = parsed.optBoolean("mistake", false)
            return DidiAdvice(say, x, y, mistake)
        }
    }
}
