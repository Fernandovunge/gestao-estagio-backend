package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.EmpresaConviteResponse;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.ConviteEmpresaRepository;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmpresaServiceTest {

    @Mock private EmpresaRepository empresaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PapelRepository papelRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ConviteEmpresaRepository conviteEmpresaRepository;

    private EmpresaService empresaService;
    private Empresa empresa;
    private Usuario responsavel;

    @BeforeEach
    void preparar() {
        empresaService = new EmpresaService(
                empresaRepository, usuarioRepository, papelRepository,
                passwordEncoder, conviteEmpresaRepository,
                "http://localhost:4200/");

        Papel papelEmpresa = criarPapel("EMPRESA");

        responsavel = new Usuario();
        responsavel.setId(7L);
        responsavel.setEmail("antigo@empresa.ao");
        responsavel.setContaAtiva(false);
        responsavel.setPapeis(new HashSet<>(List.of(papelEmpresa)));

        empresa = new Empresa();
        empresa.setId(3L);
        empresa.setNome("Empresa X");
        empresa.setEmailContacto("antigo@empresa.ao");
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        empresa.setContaAtiva(true);
        empresa.setUsuarioResponsavel(responsavel);

        lenient().when(empresaRepository.findById(3L))
                .thenReturn(Optional.of(empresa));
        lenient().when(empresaRepository.save(any(Empresa.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private static Papel criarPapel(String nome) {
        Papel papel = org.springframework.beans.BeanUtils
                .instantiateClass(Papel.class);
        ReflectionTestUtils.setField(papel, "nome", nome);
        return papel;
    }

    @Test
    void alterarEmailDeEmpresaAindaNaoAtivadaNaoCriaContaDuplicada() {
        when(usuarioRepository.findByEmail("novo@empresa.ao"))
                .thenReturn(Optional.empty());

        empresaService.atualizarEmpresa(3L, new AtualizarEmpresaRequest(
                "Empresa X", "novo@empresa.ao", null, null, null, null));

        assertThat(responsavel.getEmail()).isEqualTo("novo@empresa.ao");
        // A conta existente é reaproveitada: nenhum papel é procurado
        // para criar uma conta nova.
        verify(papelRepository, never()).findByNome(any());
        // O convite antigo (do email anterior) deixa de valer.
        verify(conviteEmpresaRepository).deleteByEmpresaId(3L);
        // Só a conta existente é guardada (com o email novo).
        verify(usuarioRepository, times(1)).save(any(Usuario.class));
        verify(usuarioRepository).save(responsavel);
    }

    @Test
    void reenviarConviteGeraNovoLinkParaEmpresaAprovada() {
        EmpresaConviteResponse resposta = empresaService.reenviarConvite(3L);

        assertThat(resposta.linkAtivacao())
                .startsWith("http://localhost:4200/ativar-conta?token=");
        verify(conviteEmpresaRepository).deleteByEmpresaId(3L);
    }

    @Test
    void reenviarConviteFalhaSeContaJaAtiva() {
        responsavel.setContaAtiva(true);

        assertThatThrownBy(() -> empresaService.reenviarConvite(3L))
                .isInstanceOf(RegraNegocioException.class);
    }
}
