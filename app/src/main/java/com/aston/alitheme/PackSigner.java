
package com.aston.alitheme;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import com.android.apksig.ApkSigner;

import java.io.File;
import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.Date;

import javax.security.auth.x500.X500Principal;

public class PackSigner
{
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "ali_icon_pack_signing";
    private static final int KEY_SIZE = 2048;
    private static final int MIN_SDK = 26;

    public static void sign(File input, File output) throws Exception
    {
        KeyStore store;
        PrivateKey privateKey;
        X509Certificate certificate;
        ApkSigner.SignerConfig config;
        ApkSigner signer;

        if (!input.isFile())
        {
            throw new IllegalArgumentException("Input APK does not exist");
        }

        store = KeyStore.getInstance(KEYSTORE);
        store.load(null);

        if (!store.containsAlias(ALIAS))
        {
            generateKey();
            store.load(null);
        }

        privateKey = (PrivateKey) store.getKey(ALIAS, null);
        certificate = (X509Certificate) store.getCertificate(ALIAS);

        if (privateKey == null || certificate == null)
        {
            throw new IllegalStateException("Signing key unavailable");
        }

        config = new ApkSigner.SignerConfig.Builder(
                "SamsungIconCreater",
                privateKey,
                Collections.singletonList(certificate))
                .build();

        signer = new ApkSigner.Builder(Collections.singletonList(config))
                .setInputApk(input)
                .setOutputApk(output)
                .setMinSdkVersion(MIN_SDK)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .setV4SigningEnabled(false)
                .build();

        signer.sign();
    }

    private static void generateKey() throws Exception
    {
        KeyPairGenerator generator;
        KeyGenParameterSpec spec;
        long now;

        now = System.currentTimeMillis();

        generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE);

        spec = new KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_SIGN |
                        KeyProperties.PURPOSE_VERIFY)
                .setKeySize(KEY_SIZE)
                .setDigests(
                        KeyProperties.DIGEST_SHA256,
                        KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(
                        KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(
                        new X500Principal("CN=SamsungIconCreater Icon Pack"))
                .setCertificateSerialNumber(BigInteger.valueOf(now))
                .setCertificateNotBefore(new Date(now - 86400000L))
                .setCertificateNotAfter(
                        new Date(now + 30L * 365 * 86400000L))
                .build();

        generator.initialize(spec);
        generator.generateKeyPair();
    }
}
