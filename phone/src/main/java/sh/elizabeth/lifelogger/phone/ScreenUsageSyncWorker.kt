package sh.elizabeth.lifelogger.phone

import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.time.Instant

class ScreenUsageSyncWorker(
    val appContext: Context,
    workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun doWork(): Result = runBlocking {
        try {
            val usageStatsManager =
                appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            // TODO: replace with manual filtering for reducing API Level
            val rawEvents = usageStatsManager.queryEvents(
                UsageEventsQuery.Builder(
                    Instant.now().minusSeconds(60 * 60 * 24).toEpochMilli(),
                    Instant.now().toEpochMilli()
                ).setEventTypes(
                    UsageEvents.Event.SCREEN_INTERACTIVE,
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.DEVICE_SHUTDOWN,
                    UsageEvents.Event.DEVICE_STARTUP
                ).build()
            )

            if (rawEvents == null) {
                return@runBlocking Result.failure()
            }

            val events = mutableListOf<Pair<String, Boolean>>()
            while (rawEvents.hasNextEvent()) {
                val event = UsageEvents.Event()
                rawEvents.getNextEvent(event)

                events.add(event.timeStamp.toString() to (event.eventType == UsageEvents.Event.SCREEN_INTERACTIVE || event.eventType == UsageEvents.Event.DEVICE_STARTUP))
            }

            val payload = JSONObject(events.toMap()).toString().toByteArray()

            val mqttClient = MqttClientFactory().getClient(appContext)
            mqttClient.connectIfNeeded(appContext)

            mqttClient.publish(SCREEN_TOPIC, payload, 1, false)

            return@runBlocking Result.success()
        } catch (e: Exception) {
            return@runBlocking Result.failure()
        }
    }

}
