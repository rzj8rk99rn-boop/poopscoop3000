package de.schubladen.drawerdb.wled

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class WledClient(
    private val http: OkHttpClient = OkHttpClient()
) {
    private val jsonMedia = "application/json".toMediaType()

    private suspend fun postState(baseUrl: String, payload: JSONObject) = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/json/state"
        val req = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                throw RuntimeException("WLED failed: ${resp.code} ${resp.message} $body")
            }
        }
    }

    suspend fun ensureOn(baseUrl: String, brightness: Int) {
        // IMPORTANT: WLED docs say: turning on + setting individual LEDs in same request won't work.
        // So we do this call first, then set pixels in a second call.
        val p = JSONObject()
            .put("on", true)
            .put("bri", brightness.coerceIn(1, 255))
        postState(baseUrl, p)
    }

    suspend fun setPixels(
        baseUrl: String,
        segmentId: Int,
        pixelColorPairs: List<Pair<Int, String>>
    ) {
        val iArr = JSONArray()
        pixelColorPairs.forEach { (idx, hex) ->
            iArr.put(idx)
            iArr.put(hex.uppercase())
        }

        val segObj = JSONObject()
            .put("id", segmentId)
            .put("i", iArr)

        val p = JSONObject()
            .put("seg", JSONArray().put(segObj))

        postState(baseUrl, p)
    }

    suspend fun unfreezeSegment(baseUrl: String, segmentId: Int) {
        val segObj = JSONObject()
            .put("id", segmentId)
            .put("frz", false)
        val p = JSONObject().put("seg", JSONArray().put(segObj))
        postState(baseUrl, p)
    }
}
