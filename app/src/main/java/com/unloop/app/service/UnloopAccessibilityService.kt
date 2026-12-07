package com.unloop.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import com.unloop.app.UnloopApplication
import java.lang.ref.WeakReference

class UnloopAccessibilityService : AccessibilityService() {

    private var cachedImePackages: Set<String> = emptySet()
    private var lastImeRefreshMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        refreshImePackages()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        val activePkg = resolveActiveAppPackage(event) ?: return
        if (shouldIgnorePackage(activePkg)) return

        runCatching {
            UnloopApplication.instance.focusEngine.onForegroundPackageChanged(activePkg)
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onDestroy()
    }

    private fun resolveActiveAppPackage(event: AccessibilityEvent): String? {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && !shouldIgnorePackage(pkg)) {
                return pkg
            }
        }

        // Fallback: inspect active application window
        return runCatching {
            windows?.firstOrNull { w ->
                w.type == AccessibilityWindowInfo.TYPE_APPLICATION && w.isActive
            }?.root?.packageName?.toString()
        }.getOrNull()
    }

    private fun shouldIgnorePackage(pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") {
            return true
        }
        val now = System.currentTimeMillis()
        if (now - lastImeRefreshMs > 60_000L || cachedImePackages.isEmpty()) {
            refreshImePackages()
        }
        return cachedImePackages.contains(pkg)
    }

    private fun refreshImePackages() {
        lastImeRefreshMs = System.currentTimeMillis()
        cachedImePackages = runCatching {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<UnloopAccessibilityService>? = null

        fun isRunning(): Boolean = instanceRef?.get() != null

        fun getServiceInstance(): UnloopAccessibilityService? = instanceRef?.get()

        fun performHomeBounce(context: Context) {
            val service = instanceRef?.get()
            if (service != null) {
                val ok = service.performGlobalAction(GLOBAL_ACTION_HOME)
                if (ok) return
            }
            // Fallback home intent
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(homeIntent) }
        }
    }
}
