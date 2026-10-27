package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Perfil de estudante do utilizador autenticado (mesmo ID, por @MapsId). */
@Component
public class EstudanteAtual {

    private final EstudanteRepository estudanteRepository;
    private final UsuarioAtual usuarioAtual;

    public EstudanteAtual(EstudanteRepository estudanteRepository, UsuarioAtual usuarioAtual) {
        this.estudanteRepository = estudanteRepository;
        this.usuarioAtual = usuarioAtual;
    }

    public Estudante obter(Authentication autenticacao) {
        return estudanteRepository.findById(usuarioAtual.id(autenticacao))
                .orElseThrow(() -> new AcessoNegadoException(
                        "O utilizador autenticado não é um estudante."));
    }
}
