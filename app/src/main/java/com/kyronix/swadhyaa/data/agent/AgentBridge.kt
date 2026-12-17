package com.kyronix.swadhyaa.data.agent

import android.webkit.JavascriptInterface
import com.kyronix.swadhyaa.data.nativebridge.NativeEngineProvider
import org.json.JSONObject

/**
 * The ONLY native surface exposed to the agent page (window.SwadhyayAgent).
 * Read-only access to public scripture text + deterministic claim verification;
 * no files, no network, no user data, no secrets.
 * JavascriptInterface methods run on a WebView background thread, so blocking DB work is fine here.
 */
class AgentBridge(private val retriever: GroundedRetriever) {

    @JavascriptInterface
    fun search(requestJson: String): String = try {
        retriever.searchJson(requestJson)
    } catch (e: Exception) {
        JSONObject().put("error", e.message ?: e.javaClass.simpleName).toString()
    }

    @JavascriptInterface
    fun coverage(): String = try {
        retriever.coverageJson()
    } catch (e: Exception) {
        JSONObject().put("error", e.message ?: e.javaClass.simpleName).toString()
    }

    @JavascriptInterface
    fun verifyClaims(claimsJson: String, passagesJson: String, question: String): String = try {
        NativeEngineProvider.verifyClaimsJson(claimsJson, passagesJson, question)
            ?: JSONObject().put("fallback", true).toString()
    } catch (e: Exception) {
        JSONObject().put("fallback", true).put("error", e.message ?: e.javaClass.simpleName).toString()
    }
}
