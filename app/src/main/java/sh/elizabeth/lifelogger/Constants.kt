package sh.elizabeth.lifelogger

import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig

val passiveListenerConfig =
    PassiveListenerConfig.builder().setShouldUserActivityInfoBeRequested(true).setDataTypes(
        setOf(
            DataType.HEART_RATE_BPM, DataType.CALORIES, DataType.DISTANCE, DataType.STEPS
        )
    ).build()

const val mqttServerUri = "ssl://mqtt.foxfox.cat:30001"
const val ASLEEP_TOPIC = "user/sleep"
const val DATA_TOPIC = "user/datapoints"
