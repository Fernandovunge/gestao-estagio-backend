package com.insutec.gestao_estagios.seguranca.bloqueio;

import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Bloqueio por falhas seguidas no mesmo identificador (email ou nº de
 * estudante em minúsculas). As escritas têm transação própria: ficam
 * gravadas mesmo quando o login responde com erro.
 */
@Service
public class ProtecaoLogin {

    private final RepositorioTentativas repositorio;
    private final SegurancaProperties propriedades;
    private final Clock relogio;

    public ProtecaoLogin(RepositorioTentativas repositorio, SegurancaProperties propriedades, Clock relogio) {
        this.repositorio = repositorio;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** A suspensão em curso deste identificador, se houver. */
    @Transactional(readOnly = true)
    public Optional<Suspensao> suspensao(String identificador) {
        Instant agora = Instant.now(relogio);
        return repositorio.bloqueadoAte(identificador)
                .filter(fim -> fim.isAfter(agora))
                .map(fim -> suspensaoAte(fim, agora));
    }

    /** @return a suspensão, se esta falha a ativou. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Suspensao> registarFalha(String identificador) {
        Instant agora = Instant.now(relogio);
        Duration janela = Duration.ofMinutes(propriedades.getBloqueioMinutos());

        int falhas = repositorio.registarFalha(identificador, agora, agora.minus(janela));
        if (falhas < propriedades.getMaxFalhasLogin()) {
            return Optional.empty();
        }
        Instant fim = agora.plus(janela);
        repositorio.bloquear(identificador, fim);
        return Optional.of(suspensaoAte(fim, agora));
    }

    private static Suspensao suspensaoAte(Instant fim, Instant agora) {
        long milis = Duration.between(agora, fim).toMillis();
        return new Suspensao(fim, Math.max(1, (milis + 999) / 1000));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void limpar(String identificador) {
        repositorio.apagar(identificador);
    }

    /** Limpeza diária: sem isto, cada identificador errado ficava para sempre. */
    @Transactional
    public int apagarSemEfeito() {
        Instant agora = Instant.now(relogio);
        return repositorio.apagarSemEfeito(agora.minus(Duration.ofMinutes(propriedades.getBloqueioMinutos())), agora);
    }

    /** Corre na transação de quem chama (reposição de senha): só limpa se a reposição gravar. */
    @Transactional
    public void limparConta(Long usuarioId) {
        repositorio.apagarDaConta(usuarioId);
    }

    /**
     * Bloqueios em curso. A contagem guardada recomeça a 0 quando o bloqueio é ativado:
     * nesse caso mostra-se o limite que o causou.
     */
    public List<BloqueioAtivo> bloqueiosEmCurso() {
        return repositorio.emCurso(Instant.now(relogio)).stream()
                .map(b -> b.falhas() > 0 ? b : new BloqueioAtivo(b.identificador(), b.usuarioId(), b.nomeUsuario(),
                        propriedades.getMaxFalhasLogin(), b.bloqueadoAte(), b.ultimoIp(), b.navegador()))
                .toList();
    }
}
