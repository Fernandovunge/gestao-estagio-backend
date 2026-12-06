package com.insutec.gestao_estagios.cartas.service;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Selo digital (PAdES) das cartas: um certificado PKCS#12 e a sua senha. Sem caminho, o selo fica desligado e a carta
 * conta só com o código e o QR (spec 2026-12-06, secção 3). Por omissão vêm de CARTAS_CERTIFICADO_CAMINHO e
 * CARTAS_CERTIFICADO_SENHA.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.cartas")
public class CartasProperties {

    private Certificado certificado = new Certificado();

    @Getter
    @Setter
    public static class Certificado {
        private String caminho = System.getenv().getOrDefault("CARTAS_CERTIFICADO_CAMINHO", "");
        private String senha = System.getenv().getOrDefault("CARTAS_CERTIFICADO_SENHA", "");
    }
}
