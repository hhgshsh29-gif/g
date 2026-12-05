package com.example.bridge.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.bridge.security.BridgeSecurityPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class TapResult(
    val success: Boolean,
    val message: String,
    val x: Int? = null,
    val y: Int? = null,
    val matchedText: String? = null
)

data class TypeResult(
    val success: Boolean,
    val message: String,
    val targetIsPassword: Boolean = false
)

sealed class BridgeScreenshotResult {
    data class Success(val pngBytes: ByteArray) : BridgeScreenshotResult()
    data class Forbidden(val reason: String) : BridgeScreenshotResult()
    data class Error(val code: Int, val reason: String) : BridgeScreenshotResult()
}

class BridgeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance.value = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand queries only; no background scraping or logging.
    }

    override fun onInterrupt() {
        // Nothing to interrupt.
    }

    override fun onDestroy() {
        if (_instance.value === this) {
            _instance.value = null
        }
        super.onDestroy()
    }

    fun readScreenTree(activeToken: String?, isTokenRevealedInApp: Boolean): JSONObject {
        val root = rootInActiveWindow
            ?: return JSONObject().apply {
                put("available", false)
                put("error", "Nenhuma janela ativa disponível no momento.")
            }

        val activePackage = root.packageName?.toString().orEmpty()
        var nodeCount = 0
        var redactedCount = 0
        val maxNodes = 550
        val maxDepth = 30

        fun serializeNode(node: AccessibilityNodeInfo, depth: Int): JSONObject {
            nodeCount++
            val bounds = Rect()
            node.getBoundsInScreen(bounds)

            val viewId = node.viewIdResourceName
            val className = node.className?.toString()
            val hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()
            } else {
                null
            }
            val rawText = node.text?.toString()
            val rawDesc = node.contentDescription?.toString()

            val isSensitiveField = BridgeSecurityPolicy.isSensitiveUiNode(
                isPassword = node.isPassword,
                viewIdResourceName = viewId,
                hintText = hintText,
                contentDescription = rawDesc,
                className = className
            )

            val containsToken = BridgeSecurityPolicy.containsBridgeToken(rawText, activeToken) ||
                BridgeSecurityPolicy.containsBridgeToken(rawDesc, activeToken) ||
                BridgeSecurityPolicy.containsBridgeToken(hintText, activeToken)

            val isOwnAppSensitiveTokenArea = activePackage == packageName &&
                isTokenRevealedInApp &&
                (rawDesc?.contains("token", ignoreCase = true) == true ||
                    viewId?.contains("token", ignoreCase = true) == true)

            val shouldRedactPassword = isSensitiveField
            val shouldRedactToken = containsToken || isOwnAppSensitiveTokenArea

            val safeText = when {
                shouldRedactToken -> BridgeSecurityPolicy.REDACTED_TOKEN
                shouldRedactPassword -> BridgeSecurityPolicy.REDACTED_PASSWORD
                else -> BridgeSecurityPolicy.scrubBridgeToken(rawText, activeToken)
            }
            val safeDesc = when {
                shouldRedactToken -> BridgeSecurityPolicy.REDACTED_TOKEN
                shouldRedactPassword -> BridgeSecurityPolicy.REDACTED_PASSWORD
                else -> BridgeSecurityPolicy.scrubBridgeToken(rawDesc, activeToken)
            }
            val safeHint = when {
                shouldRedactToken -> BridgeSecurityPolicy.REDACTED_TOKEN
                else -> BridgeSecurityPolicy.scrubBridgeToken(hintText, activeToken)
            }

            if (shouldRedactPassword || shouldRedactToken) {
                redactedCount++
            }

            val obj = JSONObject()
            obj.put("className", className ?: "")
            if (!viewId.isNullOrBlank()) obj.put("viewId", viewId)
            if (!safeText.isNullOrEmpty()) obj.put("text", safeText)
            if (!safeDesc.isNullOrEmpty()) obj.put("contentDescription", safeDesc)
            if (!safeHint.isNullOrEmpty()) obj.put("hint", safeHint)
            obj.put("clickable", node.isClickable)
            obj.put("editable", node.isEditable)
            obj.put("scrollable", node.isScrollable)
            obj.put("focused", node.isFocused)
            obj.put("checked", node.isChecked)
            obj.put("enabled", node.isEnabled)
            if (shouldRedactPassword || shouldRedactToken) {
                obj.put("redacted", true)
                obj.put(
                    "redactedReason",
                    if (shouldRedactToken) "bridge_token" else "password_or_secret"
                )
            }

            obj.put(
                "bounds",
                JSONObject().apply {
                    put("left", bounds.left)
                    put("top", bounds.top)
                    put("right", bounds.right)
                    put("bottom", bounds.bottom)
                    put("centerX", bounds.centerX())
                    put("centerY", bounds.centerY())
                }
            )

            if (depth < maxDepth && nodeCount < maxNodes && node.childCount > 0) {
                val children = JSONArray()
                for (i in 0 until node.childCount) {
                    if (nodeCount >= maxNodes) break
                    val child = node.getChild(i) ?: continue
                    children.put(serializeNode(child, depth + 1))
                }
                if (children.length() > 0) {
                    obj.put("children", children)
                }
            }
            return obj
        }

        val tree = serializeNode(root, 0)
        return JSONObject().apply {
            put("available", true)
            put("packageName", activePackage)
            put("nodeCount", nodeCount)
            put("redactedNodeCount", redactedCount)
            put("root", tree)
        }
    }

    suspend fun tapCoordinate(x: Float, y: Float): TapResult {
        if (x < 0f || y < 0f) {
            return TapResult(false, "Coordenadas devem ser positivas.")
        }
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGestureAsync(gesture)
        return TapResult(
            success = ok,
            message = if (ok) "Toque executado em (${x.toInt()}, ${y.toInt()})." else "Falha ao despachar toque.",
            x = x.toInt(),
            y = y.toInt()
        )
    }

    suspend fun tapByText(
        query: String,
        exact: Boolean,
        index: Int,
        activeToken: String?
    ): TapResult {
        val root = rootInActiveWindow
            ?: return TapResult(false, "Nenhuma janela ativa para localizar texto.")

        if (BridgeSecurityPolicy.containsBridgeToken(query, activeToken)) {
            return TapResult(false, "Busca recusada por política de segurança.")
        }

        val matches = mutableListOf<AccessibilityNodeInfo>()
        collectMatchingNodes(root, query, exact, activeToken, matches)

        if (matches.isEmpty()) {
            return TapResult(false, "Nenhum elemento encontrado com o texto \"$query\".")
        }
        val safeIndex = index.coerceIn(0, matches.lastIndex)
        val target = matches[safeIndex]
        val bounds = Rect()
        target.getBoundsInScreen(bounds)

        var clickableNode: AccessibilityNodeInfo? = target
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        val clickedByAction = clickableNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (clickedByAction) {
            return TapResult(
                success = true,
                message = "Toque por texto executado.",
                x = bounds.centerX(),
                y = bounds.centerY(),
                matchedText = target.text?.toString() ?: target.contentDescription?.toString()
            )
        }

        if (bounds.centerX() >= 0 && bounds.centerY() >= 0) {
            val gestureResult = tapCoordinate(bounds.centerX().toFloat(), bounds.centerY().toFloat())
            return gestureResult.copy(
                matchedText = target.text?.toString() ?: target.contentDescription?.toString()
            )
        }
        return TapResult(false, "Elemento encontrado, mas não clicável.")
    }

    fun typeText(text: String, targetText: String?, activeToken: String?): TypeResult {
        val root = rootInActiveWindow
            ?: return TypeResult(false, "Nenhuma janela ativa para digitação.")

        val targetNode: AccessibilityNodeInfo? = when {
            !targetText.isNullOrBlank() -> {
                val matches = mutableListOf<AccessibilityNodeInfo>()
                collectMatchingNodes(root, targetText, exact = false, activeToken = activeToken, out = matches)
                matches.firstOrNull { it.isEditable }
                    ?: matches.firstOrNull()
            }
            else -> {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: findFirstEditable(root)
            }
        }

        if (targetNode == null) {
            return TypeResult(false, "Nenhum campo editável localizado na tela.")
        }

        val isPassword = targetNode.isPassword || BridgeSecurityPolicy.isSensitiveUiNode(
            isPassword = targetNode.isPassword,
            viewIdResourceName = targetNode.viewIdResourceName,
            hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) targetNode.hintText?.toString() else null,
            contentDescription = targetNode.contentDescription?.toString(),
            className = targetNode.className?.toString()
        )

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val success = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return TypeResult(
            success = success,
            message = if (success) "Texto inserido no campo." else "O campo recusou ACTION_SET_TEXT.",
            targetIsPassword = isPassword
        )
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val safeDuration = durationMs.coerceIn(50L, 3000L)
        val path = Path().apply {
            moveTo(x1.coerceAtLeast(0f), y1.coerceAtLeast(0f))
            lineTo(x2.coerceAtLeast(0f), y2.coerceAtLeast(0f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAsync(gesture)
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    suspend fun captureScreenshotPng(isTokenRevealedInApp: Boolean): BridgeScreenshotResult {
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (isTokenRevealedInApp && activePkg == packageName) {
            return BridgeScreenshotResult.Forbidden(
                "Captura recusada: o token da sessão está visível na tela do Ponte Local."
            )
        }
        if (hasFocusedOrVisiblePasswordField(rootInActiveWindow)) {
            return BridgeScreenshotResult.Forbidden(
                "Captura recusada: um campo de senha está em foco na tela atual."
            )
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return BridgeScreenshotResult.Error(
                501,
                "Captura de tela via AccessibilityService requer Android 11 (API 30) ou superior."
            )
        }

        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                            if (hwBitmap == null) {
                                if (cont.isActive) {
                                    cont.resume(
                                        BridgeScreenshotResult.Error(
                                            500,
                                            "Não foi possível converter buffer da captura."
                                        )
                                    )
                                }
                                return
                            }
                            val softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            val out = ByteArrayOutputStream()
                            softBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            softBitmap.recycle()
                            if (cont.isActive) {
                                cont.resume(BridgeScreenshotResult.Success(out.toByteArray()))
                            }
                        } catch (e: Exception) {
                            if (cont.isActive) {
                                cont.resume(
                                    BridgeScreenshotResult.Error(
                                        500,
                                        "Erro ao codificar PNG: ${e.message}"
                                    )
                                )
                            }
                        } finally {
                            buffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) {
                            cont.resume(
                                BridgeScreenshotResult.Error(
                                    500,
                                    "Falha na captura de tela (código $errorCode)."
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    private fun hasFocusedOrVisiblePasswordField(node: AccessibilityNodeInfo?, depth: Int = 0): Boolean {
        if (node == null || depth > 20) return false
        if (node.isPassword && node.isFocused) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (hasFocusedOrVisiblePasswordField(child, depth + 1)) return true
        }
        return false
    }

    private fun collectMatchingNodes(
        node: AccessibilityNodeInfo,
        query: String,
        exact: Boolean,
        activeToken: String?,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int = 0
    ) {
        if (depth > 30 || out.size >= 40) return
        val hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() else null
        val isSensitive = BridgeSecurityPolicy.isSensitiveUiNode(
            isPassword = node.isPassword,
            viewIdResourceName = node.viewIdResourceName,
            hintText = hintText,
            contentDescription = node.contentDescription?.toString(),
            className = node.className?.toString()
        )
        if (!isSensitive) {
            val candidates = listOfNotNull(
                node.text?.toString(),
                node.contentDescription?.toString(),
                hintText
            ).filterNot { BridgeSecurityPolicy.containsBridgeToken(it, activeToken) }

            val matched = candidates.any { candidate ->
                if (exact) candidate.equals(query, ignoreCase = true)
                else candidate.contains(query, ignoreCase = true)
            }
            if (matched) {
                out.add(node)
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectMatchingNodes(child, query, exact, activeToken, out, depth + 1)
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 25) return null
        if (node.isEditable && node.isEnabled) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstEditable(child, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private suspend fun dispatchGestureAsync(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    companion object {
        private val _instance = MutableStateFlow<BridgeAccessibilityService?>(null)
        val instance: StateFlow<BridgeAccessibilityService?> = _instance.asStateFlow()
    }
}
