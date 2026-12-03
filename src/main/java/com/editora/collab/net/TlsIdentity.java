package com.editora.collab.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;

/**
 * The host's TLS identity for a session: a P-256 key and a self-signed certificate, made in memory when sharing
 * starts and never written anywhere. Guests trust it only because the invitation they were sent names its SHA-256
 * fingerprint ({@link #pinned}); no certificate authority, host name or date is consulted, and nothing else is
 * accepted.
 *
 * <p>The certificate is encoded here, in a few lines of DER, rather than with a certificate library: the JDK can
 * parse and sign one but has no public API to build one, and BouncyCastle's builder lives in a jar Editora does not
 * ship. Only TLS 1.3 is offered.
 */
public final class TlsIdentity {

    private static final String PROTOCOL = "TLSv1.3";
    private static final char[] NO_PASSWORD = new char[0];

    private final KeyPair keys;
    private final X509Certificate certificate;
    private final String fingerprint;

    private TlsIdentity(KeyPair keys, X509Certificate certificate) throws GeneralSecurityException {
        this.keys = keys;
        this.certificate = certificate;
        this.fingerprint = fingerprint(certificate);
    }

    /** A fresh key and certificate. */
    public static TlsIdentity generate() throws GeneralSecurityException {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair keys = gen.generateKeyPair();
        return new TlsIdentity(keys, selfSigned(keys));
    }

    /** Lowercase hex SHA-256 of the certificate: what an invitation pins. */
    public String fingerprint() {
        return fingerprint;
    }

    public X509Certificate certificate() {
        return certificate;
    }

    /** The host's side: presents this certificate, asks the guest for none. */
    public SSLContext serverContext() throws GeneralSecurityException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try {
            store.load(null, null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException(e);
        }
        store.setKeyEntry("collab", keys.getPrivate(), NO_PASSWORD, new X509Certificate[] {certificate});
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(store, NO_PASSWORD);
        SSLContext context = SSLContext.getInstance(PROTOCOL);
        context.init(kmf.getKeyManagers(), null, new SecureRandom());
        return context;
    }

    /** A guest's side: accepts exactly the certificate whose fingerprint is {@code pinnedFingerprint}. */
    public static SSLContext pinned(String pinnedFingerprint) throws GeneralSecurityException {
        SSLContext context = SSLContext.getInstance(PROTOCOL);
        context.init(null, new TrustManager[] {new Pinned(pinnedFingerprint)}, new SecureRandom());
        return context;
    }

    static String fingerprint(X509Certificate cert) throws GeneralSecurityException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
    }

    /** Trusts one certificate, by fingerprint, compared in constant time. */
    private static final class Pinned extends X509ExtendedTrustManager {
        private final byte[] pinned;

        Pinned(String fingerprint) {
            this.pinned = HexFormat.of().parseHex(fingerprint);
        }

        private void check(X509Certificate[] chain) throws CertificateException {
            if (chain == null || chain.length == 0) {
                throw new CertificateException("no certificate");
            }
            try {
                byte[] got = MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
                if (!MessageDigest.isEqual(got, pinned)) {
                    throw new CertificateException("the host's certificate is not the one the invitation names");
                }
            } catch (GeneralSecurityException e) {
                throw new CertificateException(e);
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            check(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
                throws CertificateException {
            check(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
                throws CertificateException {
            check(chain);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            throw new CertificateException("a guest has no certificate");
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket)
                throws CertificateException {
            throw new CertificateException("a guest has no certificate");
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
                throws CertificateException {
            throw new CertificateException("a guest has no certificate");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    // ---- a minimal X.509 v3 certificate, DER-encoded ---------------------------------------------------------

    /** ecdsa-with-SHA256, 1.2.840.10045.4.3.2. */
    private static final byte[] ECDSA_SHA256 = {0x2a, (byte) 0x86, 0x48, (byte) 0xce, 0x3d, 0x04, 0x03, 0x02};
    /** commonName, 2.5.4.3. */
    private static final byte[] CN = {0x55, 0x04, 0x03};

    static X509Certificate selfSigned(KeyPair keys) throws GeneralSecurityException {
        byte[] algorithm = seq(tlv(0x06, ECDSA_SHA256));
        byte[] name = seq(set(seq(
                tlv(0x06, CN),
                tlv(0x0c, "Editora live collaboration".getBytes(java.nio.charset.StandardCharsets.UTF_8)))));
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        DateTimeFormatter utc = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'");
        byte[] validity = seq(
                tlv(0x17, now.minusDays(1).format(utc).getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
                tlv(0x17, now.plusDays(30).format(utc).getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        byte[] serial = new byte[16];
        new SecureRandom().nextBytes(serial);
        serial[0] &= 0x7f; // positive
        byte[] tbs = seq(
                tlv(0xa0, tlv(0x02, new byte[] {2})), // [0] EXPLICIT version: v3
                tlv(0x02, new BigInteger(1, serial).toByteArray()),
                algorithm,
                name,
                validity,
                name,
                keys.getPublic().getEncoded()); // already a DER SubjectPublicKeyInfo
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(keys.getPrivate());
        signer.update(tbs);
        byte[] signature = signer.sign(); // DER Ecdsa-Sig-Value
        byte[] bits = new byte[signature.length + 1]; // BIT STRING: no unused bits
        System.arraycopy(signature, 0, bits, 1, signature.length);
        byte[] der = seq(tbs, algorithm, tlv(0x03, bits));
        X509Certificate cert = (X509Certificate)
                CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        cert.verify(keys.getPublic()); // the encoding is right, or this throws
        return cert;
    }

    private static byte[] seq(byte[]... parts) {
        return tlv(0x30, concat(parts));
    }

    private static byte[] set(byte[]... parts) {
        return tlv(0x31, concat(parts));
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }

    /** Tag, DER length, value. */
    private static byte[] tlv(int tag, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int n = value.length;
        if (n < 0x80) {
            out.write(n);
        } else if (n < 0x100) {
            out.write(0x81);
            out.write(n);
        } else if (n < 0x10000) {
            out.write(0x82);
            out.write(n >>> 8);
            out.write(n);
        } else {
            out.write(0x83);
            out.write(n >>> 16);
            out.write(n >>> 8);
            out.write(n);
        }
        out.writeBytes(value);
        return out.toByteArray();
    }
}
