package com.nihad64.rotam

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class CreationEntryTest {
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun find(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString() == label || node.contentDescription?.toString() == label) return node
        for (i in 0 until node.childCount) find(node.getChild(i), label)?.let { return it }
        return null
    }

    private fun awaitLabel(label: String): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 12000
        while (SystemClock.elapsedRealtime() < deadline) {
            find(automation.rootInActiveWindow, label)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("Ekranda bulunamadı: $label")
    }

    private fun tap(label: String) {
        val action = generateSequence(awaitLabel(label)) { it.parent }.first { it.isClickable }
        check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { label }
    }

    @Test fun routineAndPlanStartWithTheirOwnAssistant() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Rutinler")
            tap("Yeni rutin oluştur")
            awaitLabel("Nasıl bir rutin kurmak istiyorsun?")
            tap("Kendin oluştur")
            awaitLabel("Tekrar düzeni")
            tap("Geri")
            awaitLabel("Nasıl bir rutin kurmak istiyorsun?")
            tap("Geri")
            tap("Bugün")
            tap("Plan ekle")
            awaitLabel("Ne planlıyorsun?")
            check(find(automation.rootInActiveWindow, "Hafta içi her sabah yürümek istiyorum") == null)
        }
    }
}
