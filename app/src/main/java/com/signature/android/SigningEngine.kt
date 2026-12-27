package com.signature.android

import com.android.apksig.ApkSigner
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.X500NameBuilder
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class KeyAlgorithm(val label: String) { RSA2048("RSA 2048"), RSA4096("RSA 4096"), EC_P256("EC P-256"), EC_P384("EC P-384") }
data class KeyRequest(val alias: String, val name: String, val organization: String, val country: String, val password: CharArray, val days: Int, val algorithm: KeyAlgorithm = KeyAlgorithm.RSA2048)
data class SignOptions(val v1: Boolean, val v2: Boolean, val v3: Boolean, val v4: Boolean)

object SigningEngine {
    fun createKey(request: KeyRequest, repository: KeyStoreRepository, progress: AtomicReference<Pair<Float, String>>? = null): SavedKey {
        progress?.set(.08f to "校验密钥参数")
        require(request.alias.matches(Regex("[A-Za-z0-9._-]{1,40}"))) { "别名只能包含字母、数字、点、下划线和短横线" }
        require(request.name.isNotBlank() && request.name.length <= 200 && request.name.none { it.isISOControl() }) { "证书名称无效" }
        require(request.organization.isNotBlank() && request.organization.length <= 200 && request.organization.none { it.isISOControl() }) { "组织名无效" }
        require(request.country.matches(Regex("[A-Za-z]{2}"))) { "国家代码必须是 2 位字母，例如 CN" }
        require(request.password.size >= 6) { "密钥密码至少 6 位" }
        // Use the bundled provider instance directly. Android's built-in "BC" provider
        // can shadow the dependency when resolved by name and may lack SHA256withRSA.
        val provider = BouncyCastleProvider()
        progress?.set(.2f to "生成 RSA 2048 密钥")
        val pair = when (request.algorithm) {
            KeyAlgorithm.RSA2048 -> KeyPairGenerator.getInstance("RSA", provider).apply { initialize(2048) }.generateKeyPair()
            KeyAlgorithm.RSA4096 -> KeyPairGenerator.getInstance("RSA", provider).apply { initialize(4096) }.generateKeyPair()
            KeyAlgorithm.EC_P256 -> KeyPairGenerator.getInstance("EC", provider).apply { initialize(256) }.generateKeyPair()
            KeyAlgorithm.EC_P384 -> KeyPairGenerator.getInstance("EC", provider).apply { initialize(384) }.generateKeyPair()
        }
        val now = Date(); val end = Date(now.time + TimeUnit.DAYS.toMillis(request.days.toLong().coerceIn(1, 36500)))
        progress?.set(.65f to "生成 X.509 证书")
        val subject = X500NameBuilder(BCStyle.INSTANCE)
            .addRDN(BCStyle.CN, request.name)
            .addRDN(BCStyle.O, request.organization)
            .addRDN(BCStyle.C, request.country.uppercase())
            .build()
        val builder = JcaX509v3CertificateBuilder(subject, BigInteger.valueOf(now.time), now, end, subject, pair.public)
        val signatureAlgorithm = if (request.algorithm == KeyAlgorithm.EC_P256 || request.algorithm == KeyAlgorithm.EC_P384) "SHA256withECDSA" else "SHA256withRSA"
        val signer = JcaContentSignerBuilder(signatureAlgorithm).setProvider(provider).build(pair.private)
        val cert = JcaX509CertificateConverter().setProvider(provider).getCertificate(builder.build(signer))
        val ks = java.security.KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry(request.alias, pair.private, request.password, arrayOf<X509Certificate>(cert))
        val out = ByteArrayOutputStream(); ks.store(out, request.password)
        progress?.set(.9f to "加密保存密钥库")
        return repository.save(request.alias, request.name, out.toByteArray())
    }

    fun sign(input: File, output: File, p12: ByteArray, alias: String, password: CharArray, options: SignOptions) {
        require(options.v1 || options.v2 || options.v3 || options.v4) { "至少选择一种签名方案" }
        val ks = java.security.KeyStore.getInstance("PKCS12").apply { load(p12.inputStream(), password) }
        val key = ks.getKey(alias, password) as? java.security.PrivateKey ?: error("找不到密钥：$alias")
        val certs = ks.getCertificateChain(alias)?.map { it as? X509Certificate ?: error("证书链不是 X.509 格式") } ?: error("找不到证书链")
        val signer = ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder(alias, key, certs).build()))
            .setInputApk(input).setOutputApk(output).setV1SigningEnabled(options.v1).setV2SigningEnabled(options.v2 || options.v4).setV3SigningEnabled(options.v3).setV4SigningEnabled(options.v4).build()
        signer.sign()
    }
}
