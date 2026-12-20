package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.Date

/**
 * Cryptographic PDF Digital Signature Engine (BouncyCastle 1.72, MIT-style)
 * + Offline Vector QR Code / Barcode Engine (Apache ZXing 3.5.4, Apache-2.0).
 *
 * Every operation executes 100% locally offline on-device.
 */
object DockyardCryptoAndQrEngine {

    private fun ensureBcProvider() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    data class SignatureVerificationResult(
        val name: String,
        val filter: String,
        val subFilter: String,
        val reason: String,
        val location: String,
        val signerSubject: String,
        val issuer: String,
        val validFrom: String,
        val validUntil: String,
        val cryptoValid: Boolean,
        val note: String
    )

    data class DecodedCodeItem(
        val page: Int,
        val format: String,
        val text: String
    )

    // ── 1. Self-Signed X.509 + PKCS#12 Keystore Generator ─────────────────────

    suspend fun generateSelfSignedPkcs12(
        commonName: String,
        organization: String,
        password: String,
        outputFile: File,
        validYears: Int = 3
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureBcProvider()
            val cleanCn = commonName.trim().ifBlank { "Swadhyay Signer" }
            val cleanOrg = organization.trim().ifBlank { "Swadhyay Local" }
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val keyPair = kpg.generateKeyPair()

            val now = Date()
            val cal = Calendar.getInstance().apply { time = now; add(Calendar.YEAR, validYears.coerceIn(1, 10)) }
            val subject = X500Name("CN=$cleanCn, O=$cleanOrg")
            val serial = BigInteger.valueOf(System.currentTimeMillis())

            val certBuilder = JcaX509v3CertificateBuilder(
                subject, serial, now, cal.time, subject, keyPair.public
            )
            val signer = JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build(keyPair.private)
            val certHolder = certBuilder.build(signer)
            val cert = JcaX509CertificateConverter()
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .getCertificate(certHolder)

            val ks = KeyStore.getInstance("PKCS12")
            ks.load(null, null)
            val pwd = password.toCharArray()
            ks.setKeyEntry("swadhyay_sig", keyPair.private, pwd, arrayOf(cert))
            outputFile.parentFile?.mkdirs()
            outputFile.outputStream().use { ks.store(it, pwd) }
            outputFile
        }
    }

    // ── 2. Real CMS/PKCS#7 Detached PDF Digital Signing ───────────────────────

    suspend fun signPdfWithPkcs12(
        context: Context,
        sourcePdf: File,
        p12File: File,
        password: String,
        reason: String,
        location: String,
        outputPdf: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureBcProvider()
            DockyardVectorEngine.ensureInit(context)
            val pwd = password.toCharArray()
            val ks = KeyStore.getInstance("PKCS12")
            p12File.inputStream().use { ks.load(it, pwd) }
            val alias = ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
                ?: error("No private key entry found in PKCS#12 file")
            val privateKey = ks.getKey(alias, pwd) as PrivateKey
            val certChain = ks.getCertificateChain(alias)
                ?: error("Certificate chain missing in PKCS#12 file")
            val signingCert = certChain.first() as X509Certificate

            val sigInterface = SignatureInterface { content: InputStream ->
                val dataBytes = content.readBytes()
                val gen = CMSSignedDataGenerator()
                val sha256Signer = JcaContentSignerBuilder("SHA256withRSA")
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .build(privateKey)
                gen.addSignerInfoGenerator(
                    JcaSignerInfoGeneratorBuilder(
                        JcaDigestCalculatorProviderBuilder()
                            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                            .build()
                    ).build(sha256Signer, signingCert)
                )
                gen.addCertificates(JcaCertStore(certChain.toList()))
                val signedData = gen.generate(CMSProcessableByteArray(dataBytes), false)
                signedData.encoded
            }

            PDDocument.load(sourcePdf).use { doc ->
                val sig = PDSignature().apply {
                    setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                    setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED)
                    name = signingCert.subjectX500Principal.name
                    this.reason = reason.ifBlank { "Signed offline with Swadhyay Dockyard" }
                    this.location = location.ifBlank { "Local Device" }
                    signDate = Calendar.getInstance()
                }
                doc.addSignature(sig, sigInterface)
                outputPdf.parentFile?.mkdirs()
                outputPdf.outputStream().use { out ->
                    doc.saveIncremental(out)
                }
            }
            signingCert.subjectX500Principal.name
        }
    }

    // ── 3. Real Cryptographic CMS Signature Verification ──────────────────────

    suspend fun verifyPdfSignatures(
        context: Context,
        sourcePdf: File
    ): Result<List<SignatureVerificationResult>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureBcProvider()
            DockyardVectorEngine.ensureInit(context)
            val rawBytes = sourcePdf.readBytes()
            val results = mutableListOf<SignatureVerificationResult>()
            PDDocument.load(sourcePdf).use { doc ->
                val sigs = doc.signatureDictionaries
                for (sig in sigs) {
                    val contents = runCatching { sig.getContents(rawBytes) }.getOrNull()
                    val signedContent = runCatching { sig.getSignedContent(rawBytes) }.getOrNull()
                    if (contents == null || signedContent == null || contents.isEmpty()) {
                        results += SignatureVerificationResult(
                            name = sig.name.orEmpty(),
                            filter = sig.filter.orEmpty(),
                            subFilter = sig.subFilter.orEmpty(),
                            reason = sig.reason.orEmpty(),
                            location = sig.location.orEmpty(),
                            signerSubject = "",
                            issuer = "",
                            validFrom = "",
                            validUntil = "",
                            cryptoValid = false,
                            note = "Signature bytes unreadable or incomplete."
                        )
                        continue
                    }
                    try {
                        val cms = CMSSignedData(CMSProcessableByteArray(signedContent), contents)
                        val store = cms.certificates
                        val signers = cms.signerInfos.signers
                        val si = signers.firstOrNull()
                        if (si == null) {
                            results += SignatureVerificationResult(
                                sig.name.orEmpty(), sig.filter.orEmpty(), sig.subFilter.orEmpty(),
                                sig.reason.orEmpty(), sig.location.orEmpty(),
                                "", "", "", "", false, "No SignerInfo entry inside CMS."
                            )
                            continue
                        }
                        @Suppress("UNCHECKED_CAST")
                        val matches = store.getMatches(si.sid as org.bouncycastle.util.Selector<X509CertificateHolder>)
                        val certHolder = matches.firstOrNull()
                        if (certHolder == null) {
                            results += SignatureVerificationResult(
                                sig.name.orEmpty(), sig.filter.orEmpty(), sig.subFilter.orEmpty(),
                                sig.reason.orEmpty(), sig.location.orEmpty(),
                                "", "", "", "", false, "Signer certificate not embedded."
                            )
                            continue
                        }
                        val cert = JcaX509CertificateConverter()
                            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                            .getCertificate(certHolder)
                        val verifier = JcaSimpleSignerInfoVerifierBuilder()
                            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                            .build(cert)
                        val valid = si.verify(verifier)
                        val selfSigned = cert.subjectX500Principal == cert.issuerX500Principal
                        results += SignatureVerificationResult(
                            name = sig.name.orEmpty(),
                            filter = sig.filter.orEmpty(),
                            subFilter = sig.subFilter.orEmpty(),
                            reason = sig.reason.orEmpty(),
                            location = sig.location.orEmpty(),
                            signerSubject = cert.subjectX500Principal.name,
                            issuer = cert.issuerX500Principal.name,
                            validFrom = cert.notBefore.toString(),
                            validUntil = cert.notAfter.toString(),
                            cryptoValid = valid,
                            note = when {
                                !valid -> "Digest/signature mismatch — document may have been altered."
                                selfSigned -> "Cryptographically valid (self-signed local certificate, not CA-trusted)."
                                else -> "Cryptographically valid (offline check — online CRL/OCSP not queried)."
                            }
                        )
                    } catch (e: Exception) {
                        results += SignatureVerificationResult(
                            sig.name.orEmpty(), sig.filter.orEmpty(), sig.subFilter.orEmpty(),
                            sig.reason.orEmpty(), sig.location.orEmpty(),
                            "", "", "", "", false, "CMS verification error: ${e.message}"
                        )
                    }
                }
            }
            results
        }
    }

    // ── 4. Vector QR Code & Code 128 Barcode PDF Stamping (ZXing) ─────────────

    suspend fun stampQrCodeVector(
        context: Context,
        sourcePdf: File,
        payload: String,
        pageIndexZeroBased: Int,
        sizePt: Float = 96f,
        outputPdf: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            DockyardVectorEngine.ensureInit(context)
            require(payload.isNotBlank()) { "QR payload cannot be empty" }
            val matrix = QRCodeWriter().encode(
                payload, BarcodeFormat.QR_CODE, 0, 0,
                mapOf(EncodeHintType.MARGIN to 1)
            )
            val cols = matrix.width
            val rows = matrix.height
            val cell = sizePt / maxOf(cols, rows).toFloat()

            PDDocument.load(sourcePdf).use { doc ->
                require(doc.numberOfPages > 0) { "PDF has no pages" }
                val page = doc.getPage(pageIndexZeroBased.coerceIn(0, doc.numberOfPages - 1))
                val box = page.mediaBox
                val ox = box.width - sizePt - 28f
                val oy = 28f
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(255, 255, 255)
                    cs.addRect(ox - 6f, oy - 6f, sizePt + 12f, sizePt + 12f)
                    cs.fill()
                    cs.setNonStrokingColor(20, 20, 22)
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            if (matrix.get(c, r)) {
                                val x = ox + c * cell
                                val y = oy + (rows - 1 - r) * cell
                                cs.addRect(x, y, cell + 0.05f, cell + 0.05f)
                            }
                        }
                    }
                    cs.fill()
                }
                outputPdf.parentFile?.mkdirs()
                doc.save(outputPdf)
                doc.numberOfPages
            }
        }
    }

    suspend fun stampBarcodeVector(
        context: Context,
        sourcePdf: File,
        payload: String,
        pageIndexZeroBased: Int,
        outputPdf: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            DockyardVectorEngine.ensureInit(context)
            require(payload.isNotBlank()) { "Barcode payload cannot be empty" }
            val matrix = Code128Writer().encode(payload, BarcodeFormat.CODE_128, 220, 48)
            val cols = matrix.width
            val barW = 168f / cols.toFloat()
            val barH = 40f

            PDDocument.load(sourcePdf).use { doc ->
                require(doc.numberOfPages > 0) { "PDF has no pages" }
                val page = doc.getPage(pageIndexZeroBased.coerceIn(0, doc.numberOfPages - 1))
                val box = page.mediaBox
                val ox = box.width - 196f
                val oy = 26f
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(255, 255, 255)
                    cs.addRect(ox - 6f, oy - 6f, 180f, barH + 12f)
                    cs.fill()
                    cs.setNonStrokingColor(20, 20, 22)
                    for (c in 0 until cols) {
                        if (matrix.get(c, 0)) {
                            cs.addRect(ox + c * barW, oy, barW + 0.05f, barH)
                        }
                    }
                    cs.fill()
                }
                outputPdf.parentFile?.mkdirs()
                doc.save(outputPdf)
                doc.numberOfPages
            }
        }
    }

    suspend fun generateQrPng(
        payload: String,
        sizePx: Int = 640,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(payload.isNotBlank()) { "QR payload cannot be empty" }
            val matrix = QRCodeWriter().encode(
                payload, BarcodeFormat.QR_CODE, sizePx, sizePx,
                mapOf(EncodeHintType.MARGIN to 2)
            )
            val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    pixels[y * matrix.width + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            bmp.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
            outputFile.parentFile?.mkdirs()
            outputFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            outputFile
        }
    }

    // ── 5. Offline QR / Barcode Decoding (Images & PDF Pages) ─────────────────

    private fun decodeBitmap(bmp: Bitmap): Pair<String, String>? {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val bin = BinaryBitmap(HybridBinarizer(source))
        return runCatching {
            val res = MultiFormatReader().decode(bin)
            res.barcodeFormat.name to res.text
        }.getOrNull()
    }

    suspend fun decodeCodesInPdf(
        sourcePdf: File,
        maxPages: Int = 20
    ): Result<List<DecodedCodeItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val total = ArtefactPdfEngine.getPageCount(sourcePdf)
            require(total > 0) { "Could not open PDF" }
            val limit = minOf(total, maxPages)
            val out = mutableListOf<DecodedCodeItem>()
            for (i in 0 until limit) {
                val bmp = ArtefactPdfEngine.renderPage(sourcePdf, i, 1400) ?: continue
                try {
                    decodeBitmap(bmp)?.let { (fmt, text) ->
                        out += DecodedCodeItem(i + 1, fmt, text)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            out
        }
    }

    suspend fun decodeCodeInImage(imageFile: File): Result<DecodedCodeItem?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(imageFile.absolutePath)
                    ?: error("Could not read image")
                try {
                    decodeBitmap(bmp)?.let { (fmt, text) -> DecodedCodeItem(1, fmt, text) }
                } finally {
                    bmp.recycle()
                }
            }
        }
}
