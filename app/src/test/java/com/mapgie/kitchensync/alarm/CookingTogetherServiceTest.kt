package com.mapgie.kitchensync.alarm

import android.content.pm.ServiceInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.notification.NotificationHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CookingTogetherServiceTest {
    private val app = ApplicationProvider.getApplicationContext<KitchenSyncApplication>()

    private fun settle(until: () -> Boolean) {
        repeat(100) { if (until()) return; Thread.sleep(50); shadowOf(Looper.getMainLooper()).idle() }
    }

    @Test
    fun `a phone listens with a quiet notification and stops when it isn't sharing`() {
        val planner = app.plannerRepository
        val serve = LocalDateTime.now().plusMinutes(10)
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
            planner.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 15.0))))
            planner.addMeal(
                Meal("tea", "Tea", date = "${serve.toLocalDate()}", serve = "%02d:%02d".format(serve.hour, serve.minute), items = listOf(MealItem("peas")), ringBoth = true),
            )
        }
        val service = Robolectric.buildService(CookingTogetherService::class.java).create().startCommand(0, 1)
        val shadow = shadowOf(service.get())
        assertEquals(NotificationHelper.TOGETHER_ID, shadow.lastForegroundNotificationId)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, service.get().foregroundServiceType)
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)

        // Not sharing with anyone, so there's nothing to listen for
        settle { shadow.isStoppedBySelf }
        assertTrue(shadow.isStoppedBySelf)
        service.destroy()
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)
    }
}
