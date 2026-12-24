package io.github.vagrantpi.gymlog

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as GymApp
    private fun data() = runBlocking { app.repository.snapshot() }

    private fun wait(matcher: SemanticsMatcher) = rule.waitUntilAtLeastOneExists(matcher, 10_000)
    private fun tap(text: String) { wait(hasText(text)); rule.onAllNodesWithText(text).onFirst().performClick() }
    private fun scrollTap(text: String) { wait(hasText(text)); rule.onNodeWithText(text).performScrollTo().performClick() }
    private fun scrollTapDesc(d: String) { wait(hasContentDescription(d)); rule.onNodeWithContentDescription(d).performScrollTo().performClick() }
    private fun type(description: String, text: String) {
        wait(hasContentDescription(description))
        rule.onNodeWithContentDescription(description).performClick()
        rule.onNodeWithContentDescription(description).performTextInput(text)
    }
    private fun shot(name: String) { rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png") }

    @Test fun `建立器材、訓練、倒數、加器材到日曆標示`() {
        tap("菜單"); tap("上肢"); tap("編輯"); scrollTap("新增器材")
        type("器材名稱", "胸推機")
        tap("新增")
        wait(hasContentDescription("器材 1 名稱"))
        shot("1-menu-edit")
        tap("日曆")
        wait(hasTestTag("choose-上肢"))
        rule.onNodeWithTag("choose-上肢").performScrollTo().performClick()
        wait(hasTestTag("exercise-name") and hasText("胸推機"))
        shot("2-workout")

        wait(hasContentDescription("重量"))
        rule.onNodeWithContentDescription("重量").performScrollTo()
        type("重量", "42.5")
        scrollTapDesc("重量增加")
        shot("3-set-open")
        scrollTapDesc("完成這組")
        wait(hasTestTag("set-done-1") and hasText("43.5 kg × 10 下"))

        // 還沒到目標組數，完成後自動展開第 2 組
        scrollTap("啞鈴")
        rule.waitUntil(10_000) { data().logs.any { it.equipment.name == "DUMBBELL" && it.weight == 0.0 } }
        type("重量", "14"); scrollTapDesc("完成這組")
        wait(hasTestTag("set-done-2") and hasText("14 kg × 10 下"))

        // 完成第 2 組後會自動展開第 3 組，版面還在移動時點擊可能落空，所以確認倒數真的開始
        wait(hasText("休息 1:00"))
        rule.waitUntil(10_000) {
            if (app.restTimer.state.value == null) rule.onNodeWithText("休息 1:00").performScrollTo().performClick()
            rule.waitForIdle()
            app.restTimer.state.value != null
        }
        wait(hasText("組間休息 · 胸推機"))
        tap("組間休息 · 胸推機")  // 展開才看得到 ±15 秒
        tap("+15 秒")
        rule.waitUntil(10_000) { data().exercises.single().restSeconds == 75 }
        shot("4-resting")
        app.restTimer.onAlarm(app.restTimer.state.value!!.endAt)
        wait(hasText("休息結束！"))
        shot("5-finished")
        tap("休息結束！")

        rule.onNodeWithContentDescription("今天的清單").performClick()
        tap("加器材"); type("搜尋器材", "深蹲"); tap("新增「深蹲」")
        wait(hasTestTag("exercise-name") and hasText("深蹲"))
        rule.onNodeWithContentDescription("今天的清單").performClick()
        wait(hasTestTag("today-1"))
        shot("6-today")
        // 正在做的器材排序後仍停在它
        rule.onNodeWithTag("today-1").performCustomAccessibilityActionWithLabel("上移")
        wait(hasTestTag("today-0") and hasText("深蹲"))
        rule.onNodeWithTag("today-0").performClick()
        wait(hasTestTag("exercise-name") and hasText("深蹲"))
        tap("下一個"); wait(hasTestTag("exercise-name") and hasText("胸推機"))
        // 結束前要確認，按「繼續訓練」留在原地
        tap("結束訓練"); tap("繼續訓練")
        wait(hasTestTag("exercise-name") and hasText("胸推機"))
        // 成果頁：2 個器材做了 1 個、2 組、總重量 43.5×10 + 14×10
        tap("結束訓練"); wait(hasText("今天的訓練")); wait(hasText("575")); wait(hasText("還有 1 個器材沒做"))
        shot("7a-summary")
        tap("結束")
        wait(hasTestTag("day-${LocalDate.now()}") and hasText("上肢+1"))
        wait(hasText("繼續訓練（已完成 2 組）"))
        shot("7-calendar")

        tap("器材")
        wait(hasTestTag("library-胸推機"))
        rule.onNodeWithTag("library-胸推機").assertTextContains("上次 43.5 kg", substring = true).assertIsDisplayed()
        shot("8-library")
        rule.onNodeWithTag("library-胸推機").performClick()
        wait(hasContentDescription("休息秒") and hasText("75"))
        shot("9-exercise")
        assertEquals(listOf(43.5, 14.0), data().sets(1, 1).filter { it.done }.map { it.weight })
        tap("設定"); wait(hasText("匯出備份")); shot("10-settings")
    }

    @Test fun `有氧只記分鐘，沒有休息、不自動加段`() {
        // 新增頁按取消什麼都不留
        tap("器材"); tap("新增器材")
        type("器材名稱", "不要的")
        tap("取消")
        wait(hasText("新增器材"))
        assertEquals(0, data().exercises.size)

        tap("新增器材")
        type("器材名稱", "跑步機")
        tap("有氧")
        wait(hasContentDescription("目標分鐘") and hasText("30"))
        tap("新增")
        rule.waitUntil(10_000) { data().exercises.singleOrNull()?.name == "跑步機" }
        tap("日曆")
        wait(hasTestTag("choose-自由訓練"))
        rule.onNodeWithTag("choose-自由訓練").performScrollTo().performClick()
        tap("加器材")
        wait(hasTestTag("pick-跑步機")); rule.onNodeWithTag("pick-跑步機").performClick()
        wait(hasTestTag("exercise-name") and hasText("跑步機"))
        wait(hasText("目標 30 分鐘"))
        wait(hasText("第一次做這個有氧"))
        scrollTapDesc("時間增加")
        shot("11-cardio-open")
        // 改了數字還沒按完成就要離開，會先提醒
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        wait(hasText("有 1 組填了還沒按完成", substring = true)); tap("回去完成")
        scrollTapDesc("完成這段")
        wait(hasTestTag("set-done-1") and hasText("35 分鐘"))
        wait(hasText("加一段"))
        shot("12-cardio-done")
        assertEquals(0, rule.onAllNodesWithText("休息 1:00").fetchSemanticsNodes().size)

        // 加一段用碼表：按停止就填好分鐘並完成（不到 1 分鐘算 1 分鐘）
        scrollTap("加一段"); scrollTap("開始計時")
        wait(hasTestTag("cardio-clock"))
        shot("13-cardio-timing")
        scrollTap("停止並記錄")
        wait(hasTestTag("set-done-2") and hasText("1 分鐘"))
        assertEquals(listOf(35, 1), data().logs.map { it.minutes })
        assertEquals(null, app.cardioTimer.state.value)
    }
}
