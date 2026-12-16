package com.bruno.controletv.devices;

import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.X509TrustManager;

/**
 * Pin TOFU (trust on first use) para TV/Chromecast (v3.3,
 * auditoria de segurança): os aparelhos usam certificado
 * autoassinado, então não há CA para validar — mas depois do
 * primeiro pareamento guardamos o SHA-256 da chave pública
 * (SPKI) e qualquer troca de certificado aborta o handshake
 * ANTES de o token sair no pedido HTTP. Sem pin guardado,
 * aceita e registra o pin visto para gravar ao parear.
 */
public final class CertPin {
    private CertPin() {}

    /** SHA-256 hex da chave pública (SPKI) do certificado. */
    public static String spkiSha256(X509Certificate cert)
            throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(cert.getPublicKey().getEncoded());
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** TrustManager que aceita autoassinado mas exige o pin. */
    public static final class PinningTrustManager
            implements X509TrustManager {
        private final String expectedPin;
        private volatile String seenPin;

        public PinningTrustManager(String expectedPin) {
            this.expectedPin = expectedPin == null
                    || expectedPin.isEmpty() ? null : expectedPin;
        }

        public String seenPin() { return seenPin; }

        @Override public void checkClientTrusted(
                X509Certificate[] chain, String auth) {}

        @Override public void checkServerTrusted(
                X509Certificate[] chain, String auth)
                throws CertificateException {
            if (chain == null || chain.length == 0) {
                throw new CertificateException(
                        "aparelho sem certificado");
            }
            try {
                seenPin = spkiSha256(chain[0]);
            } catch (Exception e) {
                throw new CertificateException(
                        "certificado ilegível", e);
            }
            if (expectedPin != null
                    && !expectedPin.equals(seenPin)) {
                throw new CertificateException(
                        "o aparelho mudou de identidade "
                                + "(certificado diferente do "
                                + "pareamento guardado)");
            }
        }

        @Override public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
