package com.example.ai

import com.example.data.model.McpToolInfo
import com.example.privacy.ApiKeySlot
import com.example.privacy.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight Remote Model Context Protocol (MCP) JSON-RPC 2.0 client over HTTP / SSE.
 * Lets JARVIS connect to external MCP servers (Playwright browser automation, CRM/HR/Sales APIs,
 * n8n workflows, desktop bridges, etc.) without executing any dynamic binaries on device.
 */
class McpClient(
    private val apiKeyStore: ApiKeyStore,
    private val httpClient: OkHttpClient
) {
    suspend fun discoverTools(
        serverUrl: String,
        overrideToken: String? = null
    ): Result<List<McpToolInfo>> = withContext(Dispatchers.IO) {
        val cleanUrl = serverUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("MCP server URL must start with http:// or https://"))
        }
        val token = overrideToken?.trim()?.ifEmpty { null } ?: apiKeyStore.getKey(ApiKeySlot.MCP_TOKEN)

        runCatching {
            val initParams = JSONObject().apply {
                put("protocolVersion", "2024-11-05")
                put("capabilities", JSONObject())
                put(
                    "clientInfo",
                    JSONObject()
                        .put("name", "JARVIS-Android")
                        .put("version", "1.0")
                )
            }
            // Best-effort initialize (some stateless HTTP MCP proxies skip initialize)
            var sessionId: String? = null
            runCatching {
                val initRes = postJsonRpc(
                    url = cleanUrl,
                    token = token,
                    sessionId = null,
                    method = "initialize",
                    params = initParams,
                    id = 1
                )
                sessionId = initRes.sessionId
                postJsonRpcNotification(
                    url = cleanUrl,
                    token = token,
                    sessionId = sessionId,
                    method = "notifications/initialized"
                )
            }

            val toolsRes = postJsonRpc(
                url = cleanUrl,
                token = token,
                sessionId = sessionId,
                method = "tools/list",
                params = JSONObject(),
                id = 2
            )
            val json = JSONObject(toolsRes.payloadJson)
            val err = json.optJSONObject("error")
            if (err != null) {
                throw IllegalStateException(err.optString("message", "MCP tools/list error"))
            }
            val toolsArr = json.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            buildList {
                for (i in 0 until toolsArr.length()) {
                    val obj = toolsArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isNotEmpty()) {
                        add(
                            McpToolInfo(
                                name = name,
                                description = obj.optString("description").trim()
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun callTool(
        serverUrl: String,
        toolName: String,
        argumentsJson: String,
        overrideToken: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = serverUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("MCP server URL is not configured."))
        }
        val token = overrideToken?.trim()?.ifEmpty { null } ?: apiKeyStore.getKey(ApiKeySlot.MCP_TOKEN)

        runCatching {
            val argsObj = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrElse { JSONObject() }
            val params = JSONObject().apply {
                put("name", toolName.trim())
                put("arguments", argsObj)
            }
            val rpcRes = postJsonRpc(
                url = cleanUrl,
                token = token,
                sessionId = null,
                method = "tools/call",
                params = params,
                id = 3
            )
            val json = JSONObject(rpcRes.payloadJson)
            val err = json.optJSONObject("error")
            if (err != null) {
                throw IllegalStateException(err.optString("message", "MCP tool error"))
            }
            val resultObj = json.optJSONObject("result") ?: return@runCatching json.toString()
            val contentArr = resultObj.optJSONArray("content")
            if (contentArr != null && contentArr.length() > 0) {
                buildString {
                    for (i in 0 until contentArr.length()) {
                        val part = contentArr.optJSONObject(i) ?: continue
                        val text = part.optString("text")
                        if (text.isNotBlank()) {
                            if (isNotEmpty()) appendLine()
                            append(text)
                        }
                    }
                }.ifBlank { resultObj.toString() }
            } else {
                resultObj.toString()
            }
        }
    }

    private data class RpcHttpResult(
        val payloadJson: String,
        val sessionId: String?
    )

    private fun postJsonRpc(
        url: String,
        token: String?,
        sessionId: String?,
        method: String,
        params: JSONObject,
        id: Int
    ): RpcHttpResult {
        val bodyObj = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }

        httpClient.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpApiException(response.code, raw.take(280))
            }
            val extracted = extractJsonRpcPayload(raw)
                ?: throw IllegalStateException("Empty or invalid MCP JSON-RPC response")
            return RpcHttpResult(
                payloadJson = extracted,
                sessionId = response.header("Mcp-Session-Id") ?: sessionId
            )
        }
    }

    private fun postJsonRpcNotification(
        url: String,
        token: String?,
        sessionId: String?,
        method: String
    ) {
        val bodyObj = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }
        httpClient.newCall(builder.build()).execute().close()
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        /**
         * Extracts the JSON-RPC payload either directly from JSON or from an SSE `data: {...}` stream.
         */
        fun extractJsonRpcPayload(rawBody: String): String? {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("{")) return trimmed

            val dataPayloads = trimmed.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .filter { it.startsWith("{") }
                .toList()
            return dataPayloads.lastOrNull()
        }
    }
}
