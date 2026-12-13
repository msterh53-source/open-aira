package com.example.ai

import android.net.Uri
import com.example.privacy.ApiKeySlot
import com.example.privacy.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class WebSearchSnippet(
    val title: String,
    val url: String,
    val content: String
)

data class WebSearchResult(
    val query: String,
    val answer: String?,
    val snippets: List<WebSnippetCompat>,
    val sourceEngine: String
)

typealias WebSnippetCompat = WebSearchSnippet

class WebSearchService(
    private val apiKeyStore: ApiKeyStore,
    private val httpClient: OkHttpClient
) {
    fun isTavilyConfigured(): Boolean = apiKeyStore.hasKey(ApiKeySlot.TAVILY_SEARCH)

    fun isConfigured(): Boolean = true // Free DuckDuckGo/Wikipedia fallback always available

    fun shouldRunSearch(prompt: String): Boolean {
        val text = prompt.trim()
        if (text.length < 4) return false
        val lower = text.lowercase()
        val triggers = listOf(
            "search", "google", "latest", "today", "news", "weather", "price", "rate",
            "score", "live", "current", "who won", "exchange rate", "gold rate", "petrol",
            "تلاش", "سرچ", "تازہ", "خبریں", "موسم", "ریٹ", "قیمت", "آج", "میچ", "گوگل"
        )
        return triggers.any { lower.contains(it) || text.contains(it) }
    }

    suspend fun search(query: String, overrideKey: String? = null): Result<WebSearchResult> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Empty search query"))
            }
            val tavilyKey = (overrideKey?.trim()?.takeIf { it.isNotEmpty() })
                ?: apiKeyStore.getKey(ApiKeySlot.TAVILY_SEARCH)

            if (!tavilyKey.isNullOrBlank()) {
                val tavilyRes = searchWithTavily(cleanQuery, tavilyKey)
                if (tavilyRes.isSuccess || !overrideKey.isNullOrBlank()) {
                    return@withContext tavilyRes
                }
            }

            // Free no-key fallback: DuckDuckGo Instant Answer + Wikipedia summary
            searchFreeDuckDuckGoAndWiki(cleanQuery)
        }

    private fun searchWithTavily(query: String, apiKey: String): Result<WebSearchResult> = runCatching {
        val payload = JSONObject().apply {
            put("api_key", apiKey)
            put("query", query)
            put("search_depth", "basic")
            put("include_answer", true)
            put("max_results", 4)
        }
        val request = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpApiException(response.code, bodyStr)
            }
            val json = JSONObject(bodyStr)
            val answer = json.optString("answer").takeIf { it.isNotBlank() }
            val resultsArr = json.optJSONArray("results")
            val snippets = buildList {
                if (resultsArr != null) {
                    for (i in 0 until resultsArr.length()) {
                        val obj = resultsArr.optJSONObject(i) ?: continue
                        add(
                            WebSearchSnippet(
                                title = obj.optString("title"),
                                url = obj.optString("url"),
                                content = obj.optString("content").take(420)
                            )
                        )
                    }
                }
            }
            WebSearchResult(query = query, answer = answer, snippets = snippets, sourceEngine = "Tavily")
        }
    }

    private fun searchFreeDuckDuckGoAndWiki(query: String): Result<WebSearchResult> = runCatching {
        val encoded = Uri.encode(query)
        val snippets = mutableListOf<WebSearchSnippet>()
        var ddgAnswer: String? = null

        // 1. DuckDuckGo Instant Answer API (free, no key)
        runCatching {
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "JARVIS-Android/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val abstractText = json.optString("AbstractText").trim()
                    val abstractUrl = json.optString("AbstractURL").trim()
                    val heading = json.optString("Heading").trim().ifBlank { query }
                    val directAnswer = json.optString("Answer").trim()
                    if (directAnswer.isNotBlank()) ddgAnswer = directAnswer
                    if (abstractText.isNotBlank()) {
                        snippets += WebSearchSnippet(
                            title = heading,
                            url = abstractUrl.ifBlank { "https://duckduckgo.com/?q=$encoded" },
                            content = abstractText.take(420)
                        )
                    }
                    val related = json.optJSONArray("RelatedTopics")
                    if (related != null) {
                        for (i in 0 until minOf(3, related.length())) {
                            val item = related.optJSONObject(i) ?: continue
                            val text = item.optString("Text").trim()
                            val firstUrl = item.optString("FirstURL").trim()
                            if (text.isNotBlank()) {
                                snippets += WebSearchSnippet(
                                    title = text.take(60),
                                    url = firstUrl.ifBlank { "https://duckduckgo.com/?q=$encoded" },
                                    content = text.take(260)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Wikipedia OpenSearch + Summary (free, no key): try Urdu Wikipedia first for Urdu queries
        if (snippets.isEmpty()) {
            val hosts = if (OfflineCommandEngine.containsUrduScript(query)) {
                listOf("ur.wikipedia.org", "en.wikipedia.org")
            } else {
                listOf("en.wikipedia.org")
            }
            for (host in hosts) {
                if (snippets.isNotEmpty()) break
                runCatching {
                    val wikiUrl = "https://$host/w/api.php?action=opensearch&search=$encoded&limit=3&namespace=0&format=json"
                    val req = Request.Builder()
                        .url(wikiUrl)
                        .header("User-Agent", "AIRA-Android/1.0")
                        .get()
                        .build()
                    httpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val arr = org.json.JSONArray(res.body?.string().orEmpty())
                            val titles = arr.optJSONArray(1)
                            val descs = arr.optJSONArray(2)
                            val urls = arr.optJSONArray(3)
                            if (titles != null) {
                                for (i in 0 until titles.length()) {
                                    val t = titles.optString(i).trim()
                                    val d = descs?.optString(i).orEmpty().trim()
                                    val u = urls?.optString(i).orEmpty().trim()
                                    if (t.isNotBlank()) {
                                        snippets += WebSearchSnippet(
                                            title = t,
                                            url = u,
                                            content = d.ifBlank { t }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        WebSearchResult(
            query = query,
            answer = ddgAnswer,
            snippets = snippets,
            sourceEngine = "DuckDuckGo/Wikipedia (Free)"
        )
    }

    fun formatForPrompt(result: WebSearchResult): String = buildString {
        appendLine("[Web Search (${result.sourceEngine}) for: ${result.query}]")
        if (!result.answer.isNullOrBlank()) {
            appendLine("Direct Answer: ${result.answer}")
        }
        if (result.snippets.isEmpty() && result.answer.isNullOrBlank()) {
            appendLine("No live snippet matched. Suggest [ACTION:web_search|${result.query}] if needed.")
        } else {
            result.snippets.forEachIndexed { index, item ->
                appendLine("${index + 1}. ${item.title} (${item.url})")
                if (item.content.isNotBlank()) {
                    appendLine("   ${item.content}")
                }
            }
        }
    }.trim()

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
