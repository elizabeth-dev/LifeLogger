package sh.elizabeth.lifelogger.phone

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import info.mqtt.android.service.MqttAndroidClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import java.io.InputStream


class MqttClientFactory {
    fun getClient(context: Context): MqttAndroidClient {
        return MqttAndroidClient(context, mqttServerUri, MqttClient.generateClientId())
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@OptIn(ExperimentalCoroutinesApi::class)
suspend fun MqttAndroidClient.connectIfNeeded(context: Context) {
    if (!this.isConnected) {
        val mqttConnectOptions = MqttConnectOptions()
        mqttConnectOptions.isAutomaticReconnect = false
        mqttConnectOptions.isCleanSession = false

        try {
            mqttConnectOptions.socketFactory = createSslSocketFactory(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        suspendCancellableCoroutine { cont ->
            this.connect(mqttConnectOptions, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    cont.resume(Unit) {}
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    cont.resumeWith(
                        Result.failure(
                            exception ?: Exception("Unknown error during MQTT connect")
                        )
                    )
                }
            })
            cont.invokeOnCancellation {
                try {
                    this.disconnect()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
}