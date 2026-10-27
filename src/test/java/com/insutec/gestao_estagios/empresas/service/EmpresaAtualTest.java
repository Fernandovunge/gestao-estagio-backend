package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmpresaAtualTest {

    @Mock private EmpresaRepository empresaRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private EmpresaAtual empresaAtual() {
        return new EmpresaAtual(empresaRepository, new UsuarioAtual(usuarioRepository));
    }

    @Test
    void encontraEmpresaPeloIdDoUtilizadorNoJwt() {
        Empresa empresa = new Empresa();
        when(empresaRepository.findByUsuarioResponsavel_Id(5L)).thenReturn(Optional.of(empresa));

        assertThat(empresaAtual().obter(autenticacao(5, "EMPRESA"))).isSameAs(empresa);
    }

    @Test
    void utilizadorSemEmpresaRecebeAcessoNegado() {
        when(empresaRepository.findByUsuarioResponsavel_Id(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> empresaAtual().obter(autenticacao(5, "EMPRESA")))
                .isInstanceOf(AcessoNegadoException.class);
    }
}
