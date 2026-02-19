package de.schubladen.drawerdb.ha

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class HomeAssistantClient(
    private val http: OkHttpClient = OkHttpClient()
) {
    private val jsonMedia = "application/json".toMediaType()

    suspend fun setEntityState(
        baseUrl: String,
        token: String,
        entityId: String,
        state: String,
        attributes: JSONObject
    ) = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/api/states/$entityId"
        val bodyJson = JSONObject()
            .put("state", state)
            .put("attributes", attributes)

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw RuntimeException("HA set state failed: ${resp.code} ${resp.message}")
            }
        }
    }

    suspend fun getEntityState(
        baseUrl: String,
        token: String,
        entityId: String
    ): JSONObject = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/api/states/$entityId"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw RuntimeException("HA get state failed: ${resp.code} ${resp.message} $body")
            }
            JSONObject(body)
        }
    }
}
