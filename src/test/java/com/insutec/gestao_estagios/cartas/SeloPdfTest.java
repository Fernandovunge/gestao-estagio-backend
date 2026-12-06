package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.cartas.service.CartasProperties;
import com.insutec.gestao_estagios.cartas.service.SeloPdf;
import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class SeloPdfTest {

    private static byte[] pdf() {
        return new ConversorPdf().converter("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/></head><body><p>Carta</p></body></html>");
    }

    private static Path certificado(Path pasta, String senha) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair par = g.generateKeyPair();
        X500Name nome = new X500Name("CN=INSUTEC Teste, O=INSUTEC, C=AO");
        X509CertificateHolder h = new JcaX509v3CertificateBuilder(nome, BigInteger.ONE, new Date(System.currentTimeMillis() - 86_400_000L),
                new Date(System.currentTimeMillis() + 86_400_000L * 365), nome, par.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(par.getPrivate()));
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(h);
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("insutec", par.getPrivate(), senha.toCharArray(), new Certificate[]{cert});
        Path ficheiro = pasta.resolve("insutec.p12");
        try (OutputStream o = Files.newOutputStream(ficheiro)) {
            ks.store(o, senha.toCharArray());
        }
        return ficheiro;
    }

    @Test
    void seloSemCertificado() {
        CartasProperties p = new CartasProperties();
        p.getCertificado().setCaminho("");
        byte[] original = pdf();
        assertThat(new SeloPdf(p).selar(original)).isSameAs(original);
        assertThat(new SeloPdf(p).ligado()).isFalse();
    }

    @Test
    void seloComCertificado(@TempDir Path pasta) throws Exception {
        CartasProperties p = new CartasProperties();
        p.getCertificado().setCaminho(certificado(pasta, "segredo").toString());
        p.getCertificado().setSenha("segredo");

        byte[] selado = new SeloPdf(p).selar(pdf());

        try (PDDocument doc = Loader.loadPDF(selado)) {
            assertThat(doc.getSignatureDictionaries()).hasSize(1);
            PDSignature s = doc.getSignatureDictionaries().getFirst();
            assertThat(s.getSubFilter()).isEqualTo(PDSignature.SUBFILTER_ETSI_CADES_DETACHED.getName());
            CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(s.getSignedContent(selado)), s.getContents(selado));
            SignerInformation assinante = cms.getSignerInfos().getSigners().iterator().next();
            X509CertificateHolder cert = (X509CertificateHolder) cms.getCertificates().getMatches(assinante.getSID()).iterator().next();
            assertThat(assinante.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert))).isTrue();
            assertThat(cert.getSubject().toString()).contains("CN=INSUTEC Teste");
        }
    }
}
