package com.insutec.gestao_estagios.seguranca.limite;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conta pedidos por chave (IP + rota) em janelas fixas de 60 segundos.
 * Fica só em memória: perde-se ao reiniciar.
 */
public class LimitadorPorIp {

    private static final Duration JANELA = Duration.ofSeconds(60);

    public record Resultado(boolean permitido, long segundosEspera, boolean primeiraRecusa) {
    }

    private record Janela(Instant inicio, int pedidos) {
    }

    private final Clock relogio;
    private final int limitePorMinuto;
    private final Map<String, Janela> janelas = new ConcurrentHashMap<>();
    private volatile Instant ultimaLimpeza;

    public LimitadorPorIp(Clock relogio, int limitePorMinuto) {
        this.relogio = relogio;
        this.limitePorMinuto = limitePorMinuto;
        this.ultimaLimpeza = Instant.now(relogio);
    }

    public Resultado tentar(String chave) {
        Instant agora = Instant.now(relogio);
        limparExpiradas(agora);

        Janela janela = janelas.compute(chave, (k, atual) -> {
            if (atual == null || !agora.isBefore(atual.inicio().plus(JANELA))) {
                return new Janela(agora, 1);
            }
            return new Janela(atual.inicio(), atual.pedidos() + 1);
        });

        if (janela.pedidos() <= limitePorMinuto) {
            return new Resultado(true, 0, false);
        }
        long espera = Duration.between(agora, janela.inicio().plus(JANELA)).toSeconds();
        return new Resultado(false, Math.max(espera, 1), janela.pedidos() == limitePorMinuto + 1);
    }

    int tamanho() {
        return janelas.size();
    }

    private void limparExpiradas(Instant agora) {
        if (agora.isBefore(ultimaLimpeza.plus(JANELA))) {
            return;
        }
        ultimaLimpeza = agora;
        janelas.entrySet().removeIf(e -> !agora.isBefore(e.getValue().inicio().plus(JANELA)));
    }
}
