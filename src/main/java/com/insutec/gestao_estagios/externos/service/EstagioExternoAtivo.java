package com.insutec.gestao_estagios.externos.service;

import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * O estudante tem um estágio externo por aprovar ou aprovado (e não interrompido):
 * não passa pelas candidaturas nem vê as vagas (spec 2026-11-01).
 */
@Component
public class EstagioExternoAtivo {

    static final String MENSAGEM = "Tem um estágio externo em curso ou por aprovar.";

    private final PedidoEstagioExternoRepository repositorio;
    private final UsuarioAtual usuarioAtual;

    public EstagioExternoAtivo(PedidoEstagioExternoRepository repositorio, UsuarioAtual usuarioAtual) {
        this.repositorio = repositorio;
        this.usuarioAtual = usuarioAtual;
    }

    /** Nas rotas de vagas: só bloqueia quem pede como estudante (o id do estudante é o da conta). */
    @Transactional(readOnly = true)
    public void exigirSemExternoSeEstudante(Authentication autor) {
        if (UsuarioAtual.temPapel(autor, "ESTUDANTE")) {
            exigirSemExterno(usuarioAtual.id(autor));
        }
    }

    @Transactional(readOnly = true)
    public Optional<EstadoPedidoExterno> estado(Long estudanteId) {
        return repositorio.ativosDoEstudante(estudanteId).stream().findFirst();
    }

    @Transactional(readOnly = true)
    public void exigirSemExterno(Long estudanteId) {
        if (repositorio.ativoDoEstudante(estudanteId)) {
            throw new RegraNegocioException(MENSAGEM);
        }
    }
}
