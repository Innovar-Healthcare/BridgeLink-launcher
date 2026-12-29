package com.innovarhealthcare.launcher;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;

/**
 * SECURITY: Trust-On-First-Use for self-signed server certificates.
 * Replaces the old "trust all" bypass: the default trust store and hostname
 * verifier are always checked first; if the server certificate is not trusted,
 * the user is asked once (showing the certificate fingerprint) and, on
 * approval, the certificate is pinned into a local known-certs store. Pinned
 * certificates also satisfy the hostname verifier, so self-signed certs
 * with a generic CN (e.g. CN=mirth-connect) work after the one-time approval.
 */
public class TrustOnFirstUse {

    private static final String STORE_DIR = System.getProperty("user.home") + File.separator
            + "AppData" + File.separator + "Roaming" + File.separator + "bridgelink-launcher";
    private static final String STORE_FILE = STORE_DIR + File.separator + "known-certs.jks";
    private static final char[] STORE_PASS = "changeit".toCharArray();

    private static KeyStore known;

    public static void install() {
        try {
            known = loadKnown();
            TrustManager[] tms = new TrustManager[]{ new TofuTrustManager() };
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, tms, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier(new TofuHostnameVerifier());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static KeyStore loadKnown() {
        try {
            KeyStore ks = KeyStore.getInstance("JKS");
            File f = new File(STORE_FILE);
            if (f.exists()) {
                try (InputStream in = new FileInputStream(f)) { ks.load(in, STORE_PASS); }
            } else {
                ks.load(null, null);
            }
            return ks;
        } catch (Exception e) {
            try { KeyStore ks = KeyStore.getInstance("JKS"); ks.load(null, null); return ks; }
            catch (Exception e2) { return null; }
        }
    }

    private static void saveKnown(String alias, X509Certificate cert) {
        try {
            if (known == null) { return; }
            known.setCertificateEntry(alias, cert);
            new File(STORE_DIR).mkdirs();
            try (OutputStream out = new FileOutputStream(STORE_FILE)) { known.store(out, STORE_PASS); }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static String sha256(X509Certificate c) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(c.getEncoded());
        StringBuilder sb = new StringBuilder();
        for (byte b : d) { sb.append(String.format("%02X", b)); }
        return sb.toString();
    }

    static boolean isPinned(X509Certificate c) {
        try {
            if (known == null) { return false; }
            String alias = "server-" + sha256(c).substring(0, 16);
            return known.getCertificate(alias) != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static class TofuHostnameVerifier implements HostnameVerifier {
        private final HostnameVerifier defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier();
        public boolean verify(String hostname, SSLSession session) {
            if (defaultVerifier.verify(hostname, session)) { return true; }
            try {
                java.security.cert.Certificate[] chain = session.getPeerCertificates();
                if (chain.length > 0 && chain[0] instanceof X509Certificate) {
                    return isPinned((X509Certificate) chain[0]);
                }
            } catch (Exception ignored) { }
            return false;
        }
    }

    private static class TofuTrustManager implements X509TrustManager {
        private final X509TrustManager defaultTm;

        TofuTrustManager() throws Exception {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            this.defaultTm = (X509TrustManager) tmf.getTrustManagers()[0];
        }

        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            defaultTm.checkClientTrusted(chain, authType);
        }

        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            try {
                defaultTm.checkServerTrusted(chain, authType);
                return;
            } catch (CertificateException notInDefaultStore) {
                // fall through to TOFU
            }
            X509Certificate server = chain[0];
            if (isPinned(server)) { return; }

            final boolean[] accepted = new boolean[1];
            final CountDownLatch latch = new CountDownLatch(1);
            final X509Certificate cert = server;
            final String fingerprint;
            try { fingerprint = sha256(cert); } catch (Exception e) { throw new CertificateException("fingerprint error"); }
            final String alias = "server-" + fingerprint.substring(0, 16);
            Platform.runLater(() -> {
                try {
                    Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                    alert.setTitle("Certificato server non fidato");
                    alert.setHeaderText("Il server ha presentato un certificato non presente nei trust store fidati.");
                    alert.setContentText("Subject: " + cert.getSubjectX500Principal().getName() + "\n"
                            + "Issuer: " + cert.getIssuerX500Principal().getName() + "\n"
                            + "SHA-256: " + fingerprint + "\n\n"
                            + "Vuoi fidarti di questo certificato? (verrà salvato localmente)");
                    Optional<ButtonType> r = alert.showAndWait();
                    accepted[0] = r.isPresent() && r.get() == ButtonType.OK;
                } finally {
                    latch.countDown();
                }
            });
            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CertificateException("Interrotto in attesa di conferma utente");
            }
            if (accepted[0]) {
                saveKnown(alias, cert);
                return;
            }
            throw new CertificateException("Certificato non fidato dall'utente");
        }

        public X509Certificate[] getAcceptedIssuers() {
            return defaultTm.getAcceptedIssuers();
        }
    }
}
