package sh.elizabeth.lifelogger

import android.content.Context
import android.os.SystemClock
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.UserActivityInfo
import androidx.health.services.client.data.UserActivityState
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.perf.metrics.AddTrace
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.time.Instant

const val ASLEEP_TAG = "asleep"
const val ASLEEP_TIME_TAG = "asleep_time"
const val HEART_RATE_TAG = "heart"
const val CALORIES_TAG = "calories"
const val DISTANCE_TAG = "distance"
const val STEPS_TAG = "steps"

class HandleActivityStateWorker(
    val appContext: Context,
    val workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    @AddTrace(name = "activityStateWorker", enabled = true)
    override fun doWork(): Result = runBlocking {
        try {
            val mqttClient = MqttClientFactory().getClient(appContext)
            mqttClient.connectIfNeeded(appContext)

            val isAsleep = workerParams.inputData.getBoolean(ASLEEP_TAG, false)
            val asleepTime =
                workerParams.inputData.getLong(ASLEEP_TIME_TAG, Instant.now().epochSecond)
            val payload = "$asleepTime:${if (isAsleep) 1 else 0}".toByteArray()

            mqttClient.publish(ASLEEP_TOPIC, payload, 1, false)

            return@runBlocking Result.success()
        } catch (e: Exception) {
            Firebase.crashlytics.recordException(e)
            return@runBlocking Result.failure()
        }
    }

}

class HandleDataPointsWorker(
    val appContext: Context,
    val workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    @AddTrace(name = "datapointsWorker", enabled = true)
    override fun doWork(): Result = runBlocking {
        try {
            val mqttClient = MqttClientFactory().getClient(appContext)
            mqttClient.connectIfNeeded(appContext)

            val heartRateMeasurements = workerParams.inputData.getString(HEART_RATE_TAG) ?: "{}"
            val caloriesMeasurements = workerParams.inputData.getString(CALORIES_TAG) ?: "{}"
            val distanceMeasurements = workerParams.inputData.getString(DISTANCE_TAG) ?: "{}"
            val stepsMeasurements = workerParams.inputData.getString(STEPS_TAG) ?: "{}"

            val payload = JSONObject(
                mapOf(
                    HEART_RATE_TAG to JSONObject(heartRateMeasurements),
                    CALORIES_TAG to JSONObject(caloriesMeasurements),
                    DISTANCE_TAG to JSONObject(distanceMeasurements),
                    STEPS_TAG to JSONObject(stepsMeasurements)
                )
            ).toString().toByteArray()

            mqttClient.publish(DATA_TOPIC, payload, 1, false)

            return@runBlocking Result.success()
        } catch (e: Exception) {
            Firebase.crashlytics.recordException(e)
            return@runBlocking Result.failure()
        }
    }

}

class PassiveDataService : PassiveListenerService() {
    override fun onUserActivityInfoReceived(info: UserActivityInfo) {
        super.onUserActivityInfoReceived(info)

        WorkManager.getInstance(this.applicationContext).beginUniqueWork(
            "handleActivityState",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequest.Builder(HandleActivityStateWorker::class.java).setInputData(
                Data.Builder().putBoolean(
                    ASLEEP_TAG, info.userActivityState == UserActivityState.USER_ACTIVITY_ASLEEP
                ).putLong(ASLEEP_TIME_TAG, info.stateChangeTime.epochSecond).build()
            ).setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
        ).enqueue()
    }

    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        super.onNewDataPointsReceived(dataPoints)

        val bootInstant =
            Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())

        val heartRateMeasurements = JSONObject(
            dataPoints.getData(DataType.HEART_RATE_BPM)
                .associate { it.getTimeInstant(bootInstant).epochSecond.toString() to it.value })

        val caloriesMeasurements = JSONObject(
            dataPoints.getData(DataType.CALORIES).associate {
                "${it.getStartInstant(bootInstant).epochSecond}:${
                    it.getEndInstant(bootInstant).epochSecond
                }" to it.value
            })

        val distanceMeasurements = JSONObject(
            dataPoints.getData(DataType.DISTANCE).associate {
                "${it.getStartInstant(bootInstant).epochSecond}:${
                    it.getEndInstant(bootInstant).epochSecond
                }" to it.value
            })

        val stepsMeasurements = JSONObject(
            dataPoints.getData(DataType.STEPS).associate {
                "${it.getStartInstant(bootInstant).epochSecond}:${
                    it.getEndInstant(bootInstant).epochSecond
                }" to it.value
            })

        WorkManager.getInstance(this.applicationContext).beginUniqueWork(
            "handleDatapoints",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequest.Builder(HandleDataPointsWorker::class.java).setInputData(


                Data.Builder()
                    .putString(HEART_RATE_TAG, heartRateMeasurements.toString())
                    .putString(CALORIES_TAG, caloriesMeasurements.toString())
                    .putString(DISTANCE_TAG, distanceMeasurements.toString())
                    .putString(STEPS_TAG, stepsMeasurements.toString())
                    .build()

            ).build()
        ).enqueue()
    }
}
