package sh.elizabeth.lifelogger

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.perf.performance
import com.google.firebase.perf.trace
import info.mqtt.android.service.MqttAndroidClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions


class MqttClientFactory {
    fun getClient(context: Context): MqttAndroidClient {
        return MqttAndroidClient(context, mqttServerUri, MqttClient.generateClientId())
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@OptIn(ExperimentalCoroutinesApi::class)
suspend fun MqttAndroidClient.connectIfNeeded(context: Context) {
    Firebase.performance.newTrace("mqttConnect").trace {
        putAttribute("connected", isConnected.toString())

        if (!this@connectIfNeeded.isConnected) {
            val mqttConnectOptions = MqttConnectOptions()
            mqttConnectOptions.isAutomaticReconnect = false
            mqttConnectOptions.isCleanSession = false

            try {
                mqttConnectOptions.socketFactory = createSslSocketFactory(context)
            } catch (e: Exception) {
                Firebase.crashlytics.recordException(e)
                e.printStackTrace()
            }

            suspendCancellableCoroutine { cont ->
                this@connectIfNeeded.connect(
                    mqttConnectOptions,
                    null,
                    object : IMqttActionListener {
                        override fun onSuccess(asyncActionToken: IMqttToken?) {
                            if (!cont.isCompleted) cont.resume(Unit) { cause, _, _ -> }
                        }

                        override fun onFailure(
                            asyncActionToken: IMqttToken?,
                            exception: Throwable?
                        ) {
                            if (this@connectIfNeeded.isConnected) {
                                if (!cont.isCompleted) cont.resume(Unit) { cause, _, _ -> }
                                return
                            }
                            Firebase.crashlytics.recordException(exception ?: Exception("Unknown error during MQTT connect"))
                            if (!cont.isCompleted) cont.resumeWith(
                                Result.failure(
                                    exception ?: Exception("Unknown error during MQTT connect")
                                )
                            )
                        }
                    })
                cont.invokeOnCancellation {
                    try {
                        this@connectIfNeeded.disconnect()
                    } catch (e: Exception) {
                        Firebase.crashlytics.recordException(e)
                        e.printStackTrace()
                    }
                }
            }
        }
    }
}