package com.insutec.gestao_estagios.perfil;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.orientadores.service.OrientadorService;
import com.insutec.gestao_estagios.perfil.dto.MeResponse;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.supervisores.dto.SupervisorResponse;
import com.insutec.gestao_estagios.supervisores.service.SupervisorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MeServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PerfilEstudanteService perfilService;
    @Mock private OrientadorService orientadorService;
    @Mock private SupervisorService supervisorService;
    @Mock private EmpresaRepository empresaRepository;
    @Mock private EstagioExternoAtivo externo;

    private MeService meService;

    @BeforeEach
    void preparar() {
        meService = new MeService(new UsuarioAtual(usuarioRepository), perfilService,
                orientadorService, supervisorService, empresaRepository, externo);
    }

    private Usuario conta(long id, String papel) {
        Usuario u = usuario(id, papel.toLowerCase() + "@x.ao", papel);
        when(usuarioRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private static Empresa empresa() {
        Empresa e = new Empresa();
        e.setId(10L);
        e.setNome("Tech Angola");
        e.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        return e;
    }

    @Test
    void estudanteRecebePerfilENaoEmpresa() {
        Usuario u = conta(5, "ESTUDANTE");
        u.setInstituicao(instituicao(1, "INSUTEC"));
        PerfilEstudanteResponse perfil = mock(PerfilEstudanteResponse.class);
        when(perfilService.obterDoEstudante(5L)).thenReturn(perfil);

        MeResponse me = meService.obter(autenticacao(5, "ESTUDANTE"));

        assertThat(me.papeis()).containsExactly("ESTUDANTE");
        assertThat(me.estudante()).isSameAs(perfil);
        assertThat(me.instituicao().sigla()).isEqualTo("INSUTEC");
        assertThat(me.empresa()).isNull();
        assertThat(me.supervisor()).isNull();
    }

    @Test
    void empresaRecebeEmpresa() {
        conta(4, "EMPRESA");
        when(empresaRepository.findByUsuarioResponsavel_Id(4L)).thenReturn(Optional.of(empresa()));

        MeResponse me = meService.obter(autenticacao(4, "EMPRESA"));

        assertThat(me.empresa().nome()).isEqualTo("Tech Angola");
        assertThat(me.empresa().estadoAprovacao()).isEqualTo(EstadoAprovacaoEmpresa.APROVADA);
        assertThat(me.estudante()).isNull();
    }

    @Test
    void supervisorRecebeSupervisorEEmpresa() {
        conta(30, "SUPERVISOR");
        SupervisorResponse sup = new SupervisorResponse(30L, "Sup", "s@x.ao", "Eng", null, true, 10L, "Tech Angola", null, null, null);
        when(supervisorService.obterResumo(30L)).thenReturn(sup);
        when(empresaRepository.findById(10L)).thenReturn(Optional.of(empresa()));

        MeResponse me = meService.obter(autenticacao(30, "SUPERVISOR"));

        assertThat(me.supervisor()).isSameAs(sup);
        assertThat(me.empresa().id()).isEqualTo(10L);
    }

    @Test
    void adminRecebeSoDadosBase() {
        conta(1, "ADMIN");

        MeResponse me = meService.obter(autenticacao(1, "ADMIN"));

        assertThat(me.email()).isEqualTo("admin@x.ao");
        assertThat(me.estudante()).isNull();
        assertThat(me.orientador()).isNull();
        assertThat(me.supervisor()).isNull();
        assertThat(me.empresa()).isNull();
        assertThat(me.instituicao()).isNull();
    }

    @Test
    void estudanteComPedidoPendenteTrazEstagioExterno() {
        conta(5, "ESTUDANTE");
        when(externo.estado(5L)).thenReturn(Optional.of(EstadoPedidoExterno.PENDENTE));

        MeResponse me = meService.obter(autenticacao(5, "ESTUDANTE"));

        assertThat(me.estagioExterno().estado()).isEqualTo("PENDENTE");
    }

    @Test
    void estudanteSemPedidoNaoTrazEstagioExterno() {
        conta(5, "ESTUDANTE");
        assertThat(meService.obter(autenticacao(5, "ESTUDANTE")).estagioExterno()).isNull();
    }
}
