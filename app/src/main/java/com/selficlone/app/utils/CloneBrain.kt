package com.selficlone.app.utils

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object CloneBrain {

    private const val TAG = "CloneBrain"
    private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
    private const val GROQ_MODEL = "llama-3.3-70b-versatile"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    var userName: String = "User"
    var groqApiKey: String = ""
    var extraMemory: String = ""

    enum class Situation {
        DRIVING_CALL, BUSY_CALL, CHAT, GENERAL
    }

    suspend fun generateReply(
        situation: Situation,
        userOrCallerText: String = "",
        callerInfo: String = "Caller"
    ): String = withContext(Dispatchers.IO) {

        if (groqApiKey.isBlank()) {
            return@withContext fallback(situation)
        }

        val memoryBlock = if (extraMemory.isNotBlank()) {
            "\nUser ne yeh bataya hai (yaad rakhna):\n$extraMemory\n"
        } else ""

        val system = """
            Tum $userName ka personal AI Clone ho.
            Hinglish me natural, short, human jaisa bolo (1-3 sentences).
            Kabhi robotic mat bano. Same line bar-bar mat do.
            Situation: $situation
            $memoryBlock
        """.trimIndent()

        val userMsg = when (situation) {
            Situation.DRIVING_CALL ->
                "Call aa rahi hai ($callerInfo). User driving me hai. Soft natural jawab do. Context: $userOrCallerText"
            Situation.BUSY_CALL ->
                "User busy hai. Call ($callerInfo) ke liye short natural jawab do. Context: $userOrCallerText"
            Situation.CHAT ->
                "User / person yeh bol raha hai: \"$userOrCallerText\". Clone ki tarah jawab do."
            Situation.GENERAL ->
                "Is pe Clone style me jawab do: $userOrCallerText"
        }

        try {
            val json = JSONObject().apply {
                put("model", GROQ_MODEL)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", system))
                    put(JSONObject().put("role", "user").put("content", userMsg))
                })
                put("max_tokens", 120)
                put("temperature", 0.85)
            }

            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(GROQ_URL)
                .addHeader("Authorization", "Bearer $groqApiKey")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext fallback(situation)
                val raw = response.body?.string() ?: return@withContext fallback(situation)
                val content = JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
                if (content.isBlank()) fallback(situation) else content
            }
        } catch (e: Exception) {
            Log.e(TAG, "LLM failed", e)
            fallback(situation)
        }
    }

    private fun fallback(situation: Situation): String {
        val driving = listOf(
            "Main abhi driving me hoon, thodi der baad call karta hoon.",
            "Road pe hoon abhi, baad me baat karte hain.",
            "Gaadi chala raha hoon, jaldi callback karta hoon."
        )
        val busy = listOf(
            "Abhi thoda busy hoon, jaldi call back karta hoon.",
            "Thodi der me free honga, tab baat karte hain."
        )
        val chat = listOf(
            "Haan bolo, sun raha hoon.",
            "Theek hai, thoda detail batao."
        )
        return when (situation) {
            Situation.DRIVING_CALL -> driving.random()
            Situation.BUSY_CALL -> busy.random()
            Situation.CHAT, Situation.GENERAL -> chat.random()
        }
    }
}
