package com.insutec.gestao_estagios.seguranca;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Regras da segurança do login (spec 2026-10-29-seguranca-login). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.seguranca")
public class SegurancaProperties {
    /** Falhas seguidas no mesmo identificador até bloquear. */
    private int maxFalhasLogin = 5;
    private int bloqueioMinutos = 15;
    /** Pedidos por minuto e por IP ao login e à troca de senha. */
    private int limiteIpPorMinuto = 20;
    /** Tamanho mínimo da senha para ADMIN e INSTITUICAO. */
    private int senhaMinimaGestao = 12;
    private int retencaoAcessosDias = 180;
}
