package com.insutec.gestao_estagios.empresas.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.empresas.eventos.EmpresaRegistada;
import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.RegistrarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import com.insutec.gestao_estagios.identity.dto.AtivarContaRequest;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import java.time.ZonedDateTime;
import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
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

    @Mock private ApplicationEventPublisher eventos;
    @Mock private EmpresaRepository empresaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PapelRepository papelRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ConviteEmpresaRepository conviteEmpresaRepository;

    private EmpresaService empresaService;
    private RegistoEmpresaService registo;
    private AprovacaoEmpresaService aprovacao;
    private Empresa empresa;
    private Usuario responsavel;

    @BeforeEach
    void preparar() {
        var contas = new ContaResponsavelEmpresa(usuarioRepository, papelRepository, passwordEncoder);
        var convites = new ConvitesEmpresa(conviteEmpresaRepository, "http://localhost:4200/");
        var respostas = new RespostasEmpresa(conviteEmpresaRepository, id -> Optional.empty());
        empresaService = new EmpresaService(empresaRepository, null, contas, convites, respostas);
        registo = new RegistoEmpresaService(empresaRepository, usuarioRepository, conviteEmpresaRepository,
                passwordEncoder, contas, respostas, eventos);
        aprovacao = new AprovacaoEmpresaService(empresaRepository, usuarioRepository, contas, convites, respostas);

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
                "Empresa X", "novo@empresa.ao", null, null, null, null, null, null, null, null));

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
        EmpresaConviteResponse resposta = aprovacao.reenviarConvite(3L);

        assertThat(resposta.linkAtivacao())
                .startsWith("http://localhost:4200/ativar-conta?token=");
        verify(conviteEmpresaRepository).deleteByEmpresaId(3L);
    }

    @Test
    void reenviarConviteFalhaSeContaJaAtiva() {
        responsavel.setContaAtiva(true);

        assertThatThrownBy(() -> aprovacao.reenviarConvite(3L))
                .isInstanceOf(RegraNegocioException.class);
    }

    // ---------- inconsistências corrigidas ----------

    @Test
    void registarEmpresaComEmailRepetidoLancaDuplicadoComoONif() {
        when(empresaRepository.existsByEmailContacto("rh@empresa.ao")).thenReturn(true);

        assertThatThrownBy(() -> registo.registarEmpresa(new RegistrarEmpresaRequest(
                "Nova", "5417000009", " RH@empresa.ao ", null, null, null, null, SENHA)))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe uma empresa com este email.");
    }

    // ---------- senha escolhida no registo (2026-12-04) ----------

    private static final String SENHA = "Baobab#Sul2026";

    private void contaNova() {
        lenient().when(usuarioRepository.findByEmail(any())).thenReturn(Optional.empty());
        lenient().when(papelRepository.findByNome("EMPRESA")).thenReturn(Optional.of(criarPapel("EMPRESA")));
        lenient().when(passwordEncoder.encode(SENHA)).thenReturn("hash-da-senha");
        lenient().when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(empresaRepository.saveAndFlush(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void registarCriaAContaComASenhaEscolhidaInativaAteAAprovacao() {
        contaNova();

        var r = registo.registarEmpresa(new RegistrarEmpresaRequest(
                "Kianda Tech", "5417000010", "rh@kianda.ao", null, null, null, null, SENHA));

        org.mockito.ArgumentCaptor<Empresa> guardada = org.mockito.ArgumentCaptor.forClass(Empresa.class);
        verify(empresaRepository).saveAndFlush(guardada.capture());
        Usuario conta = guardada.getValue().getUsuarioResponsavel();
        assertThat(conta.getEmail()).isEqualTo("rh@kianda.ao");
        assertThat(conta.getHashSenha()).isEqualTo("hash-da-senha");
        assertThat(conta.getContaAtiva()).isFalse();
        // A senha é dela: ao entrar não é obrigada a trocá-la.
        assertThat(conta.getAlteracaoSenhaObrigatoria()).isFalse();
        assertThat(conta.getPapeis()).extracting(Papel::getNome).containsExactly("EMPRESA");
        assertThat(r.estadoAprovacao()).isEqualTo(EstadoAprovacaoEmpresa.PENDENTE);
    }

    @Test
    void registarComSenhaFracaRecusaENaoGravaNada() {
        contaNova();

        assertThatThrownBy(() -> registo.registarEmpresa(new RegistrarEmpresaRequest(
                "Kianda Tech", "5417000010", "rh@kianda.ao", null, null, null, null, "12345678")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha precisa de uma letra maiúscula e de uma minúscula.");
        verify(empresaRepository, never()).saveAndFlush(any());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void registarComEmailDeOutraContaRecusa() {
        contaNova();
        when(usuarioRepository.findByEmail("rh@kianda.ao")).thenReturn(Optional.of(usuario(40, "rh@kianda.ao", "ESTUDANTE")));

        assertThatThrownBy(() -> registo.registarEmpresa(new RegistrarEmpresaRequest(
                "Kianda Tech", "5417000010", "rh@kianda.ao", null, null, null, null, SENHA)))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("O email de contacto já está associado a outra conta.");
        verify(empresaRepository, never()).saveAndFlush(any());
    }

    @Test
    void aprovarEmpresaQueEscolheuASenhaAtivaAContaSemConvite() {
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.PENDENTE);
        empresa.setEmailContacto("rh@kianda.ao");
        responsavel.setEmail("rh@kianda.ao");
        responsavel.setAlteracaoSenhaObrigatoria(false);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario(1, "admin@x.ao", "ADMIN")));
        when(empresaRepository.saveAndFlush(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));

        EmpresaConviteResponse r = aprovacao.aprovarEmpresa(3L, autenticacao(1, "ADMIN"));

        assertThat(responsavel.getContaAtiva()).isTrue();
        assertThat(responsavel.getAlteracaoSenhaObrigatoria()).isFalse();
        assertThat(r.contaAtiva()).isTrue();
        assertThat(r.linkAtivacao()).isNull();
        assertThat(r.expiraEm()).isNull();
        verify(conviteEmpresaRepository, never()).saveAndFlush(any());
    }

    @Test
    void aprovarCriaContaQueAindaTemDeDefinirASenha() {
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.PENDENTE);
        empresa.setUsuarioResponsavel(null);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario(1, "admin@x.ao", "ADMIN")));
        when(usuarioRepository.findByEmail("antigo@empresa.ao")).thenReturn(Optional.empty());
        when(papelRepository.findByNome("EMPRESA")).thenReturn(Optional.of(criarPapel("EMPRESA")));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(empresaRepository.saveAndFlush(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));

        aprovacao.aprovarEmpresa(3L, autenticacao(1, "ADMIN"));

        // Empresa registada antes de 2026-12-04, sem senha: continua a receber o link do convite.
        Usuario criada = empresa.getUsuarioResponsavel();
        assertThat(criada.getContaAtiva()).isFalse();
        assertThat(criada.getAlteracaoSenhaObrigatoria()).isTrue();
    }

    @Test
    void ativarContaPeloConviteRegistaQueASenhaFoiDefinida() {
        responsavel.setAlteracaoSenhaObrigatoria(true);
        when(conviteEmpresaRepository.findByToken("tok"))
                .thenReturn(Optional.of(new ConviteEmpresa("tok", ZonedDateTime.now().plusHours(1), empresa)));
        when(passwordEncoder.encode("SenhaNova#123")).thenReturn("hash");

        registo.ativarContaPrimeiroAcesso(new AtivarContaRequest("tok", "SenhaNova#123"));

        assertThat(responsavel.getContaAtiva()).isTrue();
        assertThat(responsavel.getAlteracaoSenhaObrigatoria()).isFalse();
    }

    @Test
    void ativarContaComSenhaFracaRecusaENaoAtiva() {
        when(conviteEmpresaRepository.findByToken("tok"))
                .thenReturn(Optional.of(new ConviteEmpresa("tok", ZonedDateTime.now().plusHours(1), empresa)));

        assertThatThrownBy(() -> registo.ativarContaPrimeiroAcesso(new AtivarContaRequest("tok", "12345678")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A senha precisa de uma letra maiúscula e de uma minúscula.");
        assertThat(responsavel.getContaAtiva()).isFalse();
    }

    @Test
    void reativarEmpresaReativaAContaDeQuemJaTinhaDefinidoASenha() {
        empresa.setContaAtiva(false);
        responsavel.setContaAtiva(false);
        responsavel.setAlteracaoSenhaObrigatoria(false);

        aprovacao.ativarEmpresa(3L);

        assertThat(empresa.getContaAtiva()).isTrue();
        assertThat(responsavel.getContaAtiva()).isTrue();
        verify(usuarioRepository).save(responsavel);
    }

    @Test
    void reativarEmpresaNaoAtivaContaQueAindaEsperaOConvite() {
        empresa.setContaAtiva(false);
        responsavel.setContaAtiva(false);
        responsavel.setAlteracaoSenhaObrigatoria(true);

        aprovacao.ativarEmpresa(3L);

        assertThat(empresa.getContaAtiva()).isTrue();
        assertThat(responsavel.getContaAtiva()).isFalse();
    }

    @Test
    void listarEmpresasNaoMostraAsExternasNemAInterna() {
        org.springframework.data.domain.Pageable pagina = org.springframework.data.domain.PageRequest.of(0, 20);
        var fora = java.util.List.of(EstadoAprovacaoEmpresa.EXTERNA,
                EstadoAprovacaoEmpresa.INTERNA);
        when(empresaRepository.findByEstadoAprovacaoNotIn(fora, pagina)).thenReturn(org.springframework.data.domain.Page.empty());

        empresaService.listarEmpresas(pagina);

        verify(empresaRepository).findByEstadoAprovacaoNotIn(fora, pagina);
    }

    @Test
    void pesquisarEmpresasNaoMostraAsExternas() {
        org.springframework.data.domain.Pageable pagina = org.springframework.data.domain.PageRequest.of(0, 20);
        when(empresaRepository.pesquisarParceiras("tech", pagina)).thenReturn(org.springframework.data.domain.Page.empty());

        empresaService.pesquisarEmpresas(" tech ", pagina);

        verify(empresaRepository).pesquisarParceiras("tech", pagina);
    }

    @Test
    void registarComNifDeEmpresaExternaAproveitaEssaEmpresa() {
        Empresa externa = new Empresa();
        externa.setId(9L);
        externa.setNif("5417000009");
        externa.setEmailContacto("rh@nova.ao");
        externa.setEstadoAprovacao(EstadoAprovacaoEmpresa.EXTERNA);
        externa.setContaAtiva(false);
        contaNova();
        when(empresaRepository.findByNif("5417000009")).thenReturn(Optional.of(externa));
        when(empresaRepository.saveAndFlush(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));

        registo.registarEmpresa(new RegistrarEmpresaRequest(
                "Nova, Lda", "5417000009", "rh@nova.ao", null, null, null, null, SENHA));

        assertThat(externa.getEstadoAprovacao()).isEqualTo(EstadoAprovacaoEmpresa.PENDENTE);
        assertThat(externa.getNome()).isEqualTo("Nova, Lda");
        assertThat(externa.getUsuarioResponsavel().getEmail()).isEqualTo("rh@nova.ao");
        verify(empresaRepository, never()).existsByNif(any());
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(e -> e instanceof EmpresaRegistada));
    }

    private ConviteEmpresa convite(String expira) {
        ConviteEmpresa c = new ConviteEmpresa();
        c.setEmpresa(empresa);
        c.setDataExpiracao(java.time.ZonedDateTime.parse(expira));
        return c;
    }

    @Test
    void aprovadaSemSenhaDefinidaFicaPorAtivar() {
        responsavel.setAlteracaoSenhaObrigatoria(true);
        when(empresaRepository.findById(3L)).thenReturn(java.util.Optional.of(empresa));

        assertThat(empresaService.obterPorId(3L).contaPorAtivar()).isTrue();
    }

    @Test
    void aprovadaComSenhaDefinidaNaoFicaPorAtivar() {
        responsavel.setAlteracaoSenhaObrigatoria(false);
        when(empresaRepository.findById(3L)).thenReturn(java.util.Optional.of(empresa));

        assertThat(empresaService.obterPorId(3L).contaPorAtivar()).isFalse();
    }

    @Test
    void pendenteNaoFicaPorAtivar() {
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.PENDENTE);
        empresa.setUsuarioResponsavel(null);
        when(empresaRepository.findById(3L)).thenReturn(java.util.Optional.of(empresa));

        assertThat(empresaService.obterPorId(3L).contaPorAtivar()).isFalse();
    }

    @Test
    void conviteExpiraEmVemDoConvite() {
        responsavel.setAlteracaoSenhaObrigatoria(true);
        when(empresaRepository.findById(3L)).thenReturn(java.util.Optional.of(empresa));
        when(conviteEmpresaRepository.findByEmpresa_Id(3L)).thenReturn(java.util.Optional.of(convite("2026-11-06T10:00:00Z")));

        assertThat(empresaService.obterPorId(3L).conviteExpiraEm()).isEqualTo(java.time.Instant.parse("2026-11-06T10:00:00Z"));
    }

    @Test
    void listaUsaUmaConsultaDeConvites() {
        Empresa outra = new Empresa();
        outra.setId(4L);
        outra.setNome("Empresa Y");
        outra.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        when(empresaRepository.findByEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA, org.springframework.data.domain.PageRequest.of(0, 20)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(empresa, outra)));
        when(conviteEmpresaRepository.findByEmpresa_IdIn(List.of(3L, 4L))).thenReturn(List.of(convite("2026-11-06T10:00:00Z")));

        var pagina = empresaService.listarPorEstado(EstadoAprovacaoEmpresa.APROVADA, org.springframework.data.domain.PageRequest.of(0, 20));

        verify(conviteEmpresaRepository, times(1)).findByEmpresa_IdIn(List.of(3L, 4L));
        verify(conviteEmpresaRepository, never()).findByEmpresa_Id(org.mockito.ArgumentMatchers.anyLong());
        assertThat(pagina.getContent().get(0).conviteExpiraEm()).isEqualTo(java.time.Instant.parse("2026-11-06T10:00:00Z"));
        assertThat(pagina.getContent().get(1).conviteExpiraEm()).isNull();
    }
}
