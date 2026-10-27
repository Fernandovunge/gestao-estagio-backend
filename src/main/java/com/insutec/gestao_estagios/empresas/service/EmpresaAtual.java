package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Empresa de que o utilizador autenticado é responsável. */
@Component
public class EmpresaAtual {

    private final EmpresaRepository empresaRepository;
    private final UsuarioAtual usuarioAtual;

    public EmpresaAtual(EmpresaRepository empresaRepository, UsuarioAtual usuarioAtual) {
        this.empresaRepository = empresaRepository;
        this.usuarioAtual = usuarioAtual;
    }

    public Empresa obter(Authentication autenticacao) {
        return empresaRepository.findByUsuarioResponsavel_Id(usuarioAtual.id(autenticacao))
                .orElseThrow(() -> new AcessoNegadoException(
                        "O utilizador autenticado não está associado a uma empresa."));
    }
}
