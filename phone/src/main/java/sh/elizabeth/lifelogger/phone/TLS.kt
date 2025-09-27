package sh.elizabeth.lifelogger.phone

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.security.KeyFactory
import java.security.KeyStore
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory

private fun createCACertificate(context: Context): Certificate {
    val caCertIS = context.resources.openRawResource(
        R.raw.ca
    )
    val cf = CertificateFactory.getInstance("X.509")
    return cf.generateCertificate(caCertIS)
}

private fun createCAKeyStore(context: Context): KeyStore {
    val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
    keyStore.load(null, null)
    val caCert = createCACertificate(context)
    // config key store with ca certificate
    keyStore.setCertificateEntry("ca_cert_alias", caCert)
    return keyStore
}

private fun createClientCertificate(context: Context): Certificate {
    val clientCertIS = context.resources.openRawResource(
        R.raw.cert
    )
    val cf = CertificateFactory.getInstance("X.509")
    return cf.generateCertificate(clientCertIS)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createEncodedKeySpec(context: Context): PKCS8EncodedKeySpec {
    val privateKey =
        """(insert privkey)""" // your key
    val pkcs8PemByteArray = android.util.Base64.decode(privateKey, android.util.Base64.DEFAULT)
    return PKCS8EncodedKeySpec(pkcs8PemByteArray)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createKeyStoreClient(context: Context): KeyStore {
    /** get client's key **/
    val keyFactory = KeyFactory.getInstance("EC")
    val clientPrivateKey = keyFactory.generatePrivate(createEncodedKeySpec(context))

    /** get client's certificate **/
    val clientCert = createClientCertificate(context)
    val certChain = arrayOf(clientCert)

    /** create and init key store **/
    val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
    /** clear key store before use**/
    keyStore.load(null, null)
    /** init key store with client's certificate and key**/
    keyStore.setKeyEntry("client_key_alias", clientPrivateKey, null, certChain)
    return keyStore
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createSslSocketFactory(context: Context): SSLSocketFactory {
    // client key manager
    val clientKeyStore = createKeyStoreClient(context)
    val keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
    keyManagerFactory.init(clientKeyStore, null) // save key material
    // ca key manager
    val caKeyStore = createCAKeyStore(context)
    val trustManagerFactory =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    trustManagerFactory.init(caKeyStore)
    /** create and init sslContext **/
    val sslContext = SSLContext.getInstance("TLS")
    sslContext.init(
        keyManagerFactory.keyManagers, trustManagerFactory.trustManagers, null
    )
    return sslContext.socketFactory
}
