package com.insutec.gestao_estagios.seguranca.acessos;

import com.insutec.gestao_estagios.seguranca.bloqueio.RepositorioTentativas;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Bloqueio em curso e último login de várias contas, numa consulta para cada (lista do ADMIN). */
@Component
public class SituacaoAcessoContas {

    private final RepositorioTentativas tentativas;
    private final RegistoAcessoRepository registos;
    private final Clock relogio;

    public SituacaoAcessoContas(RepositorioTentativas tentativas, RegistoAcessoRepository registos, Clock relogio) {
        this.tentativas = tentativas;
        this.registos = registos;
        this.relogio = relogio;
    }

    public Map<Long, Instant> bloqueadasAte(Collection<Long> contas) {
        return contas.isEmpty() ? Map.of() : tentativas.bloqueiosDasContas(contas, Instant.now(relogio));
    }

    public Map<Long, Instant> ultimosAcessos(Collection<Long> contas) {
        if (contas.isEmpty()) {
            return Map.of();
        }
        Map<Long, Instant> resultado = new HashMap<>();
        for (Object[] linha : registos.ultimosLogins(contas)) {
            resultado.put((Long) linha[0], (Instant) linha[1]);
        }
        return resultado;
    }
}
