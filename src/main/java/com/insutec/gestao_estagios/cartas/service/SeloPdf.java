package com.insutec.gestao_estagios.cartas.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;

/**
 * Assina o PDF da carta com o certificado da instituição (PAdES, CAdES destacado), se houver um configurado
 * ({@link CartasProperties}); sem ele devolve os mesmos bytes.
 */
@Component
public class SeloPdf {

    private final CartasProperties propriedades;

    public SeloPdf(CartasProperties propriedades) {
        this.propriedades = propriedades;
    }

    public boolean ligado() {
        String c = propriedades.getCertificado().getCaminho();
        return c != null && !c.isBlank();
    }

    public byte[] selar(byte[] pdf) {
        if (!ligado()) {
            return pdf;
        }
        try {
            char[] senha = propriedades.getCertificado().getSenha() == null ? new char[0] : propriedades.getCertificado().getSenha().toCharArray();
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(Path.of(propriedades.getCertificado().getCaminho()))) {
                ks.load(in, senha);
            }
            String alias = Collections.list(ks.aliases()).stream().filter(a -> {
                try {
                    return ks.isKeyEntry(a);
                } catch (Exception e) {
                    return false;
                }
            }).findFirst().orElseThrow(() -> new IllegalStateException("O certificado não tem chave privada."));
            PrivateKey chave = (PrivateKey) ks.getKey(alias, senha);
            Certificate[] cadeia = ks.getCertificateChain(alias);

            try (PDDocument doc = Loader.loadPDF(pdf); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
                PDSignature assinatura = new PDSignature();
                assinatura.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
                assinatura.setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED);
                assinatura.setName(((X509Certificate) cadeia[0]).getSubjectX500Principal().getName());
                assinatura.setReason("Carta de estágio emitida pela instituição");
                assinatura.setLocation("Luanda");
                assinatura.setSignDate(Calendar.getInstance());
                doc.addSignature(assinatura, conteudo -> {
                    try {
                        CMSSignedDataGenerator gerador = new CMSSignedDataGenerator();
                        gerador.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                                .build(new JcaContentSignerBuilder("SHA256withRSA").build(chave), (X509Certificate) cadeia[0]));
                        gerador.addCertificates(new JcaCertStore(Arrays.asList(cadeia)));
                        return gerador.generate(new CMSProcessableByteArray(conteudo.readAllBytes()), false).getEncoded();
                    } catch (Exception e) {
                        throw new java.io.IOException("Não foi possível assinar a carta.", e);
                    }
                });
                doc.saveIncremental(saida);
                return saida.toByteArray();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Não foi possível aplicar o selo digital à carta.", e);
        }
    }
}
