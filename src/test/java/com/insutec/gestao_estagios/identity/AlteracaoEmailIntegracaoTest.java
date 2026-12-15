package com.insutec.gestao_estagios.identity;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.DadosPlano;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailService;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.empresas.service.EmpresaService;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;
import com.insutec.gestao_estagios.orientadores.service.OrientadorService;
import com.insutec.gestao_estagios.supervisores.service.SupervisorService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** O email de entrada só muda por confirmação com link enviado ao email novo (spec 2026-11-21). */
@SpringBootTest
@Transactional
class AlteracaoEmailIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_alteracao_email";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private AlteracaoEmailService alteracoes;
    @Autowired private SupervisorService supervisores;
    @Autowired private OrientadorService orientadores;
    @Autowired private EstudanteService estudantes;
    @Autowired private EmpresaService empresasServico;
    @MockitoBean private EnvioEmail envio;

    private DadosPlano dados;
    private DadosPlano outros;

    @BeforeEach
    void preparar() {
        when(envio.ligado()).thenReturn(true);
        when(envio.enviar(any())).thenReturn(true);
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        outros = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    private String email(long usuario) {
        em.flush();
        return jdbc.queryForObject("select email from usuario where id = ?", String.class, usuario);
    }

    /** Pede a mudança para o supervisor e devolve o token que foi no link do email novo. */
    private String pedirParaOSupervisor(String novo) {
        alteracoes.pedir(dados.supervisor, novo, dados.comoEmpresa());
        ArgumentCaptor<Email> enviados = ArgumentCaptor.forClass(Email.class);
        verify(envio, atLeastOnce()).enviar(enviados.capture());
        Email link = enviados.getAllValues().stream().filter(e -> e.para().equals(novo)).reduce((a, b) -> b).orElseThrow();
        Matcher m = Pattern.compile("confirmar-email\\?token=([A-Za-z0-9_-]+)").matcher(link.texto());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void pedidoFicaPendenteEOEmailSoMudaAoConfirmar() {
        String antigo = email(dados.supervisor);
        String token = pedirParaOSupervisor("novo.sup@x.ao");

        assertThat(email(dados.supervisor)).isEqualTo(antigo);
        assertThat(alteracoes.pendente(dados.supervisor)).contains("novo.sup@x.ao");
        ArgumentCaptor<Email> enviados = ArgumentCaptor.forClass(Email.class);
        verify(envio, atLeastOnce()).enviar(enviados.capture());
        assertThat(enviados.getAllValues()).extracting(Email::para).contains("novo.sup@x.ao", antigo);

        alteracoes.confirmar(token);

        assertThat(email(dados.supervisor)).isEqualTo("novo.sup@x.ao");
        assertThat(alteracoes.pendente(dados.supervisor)).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from notificacao where destinatario_id = ? and tipo = 'EMAIL_ALTERADO'",
                Long.class, dados.supervisor)).isEqualTo(1L);
    }

    @Test
    void oMesmoLinkSoServeUmaVez() {
        String token = pedirParaOSupervisor("uma.vez@x.ao");
        alteracoes.confirmar(token);

        assertThatThrownBy(() -> alteracoes.confirmar(token))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Este link já não é válido.");
    }

    @Test
    void linkExpiradoOuAnuladoNaoServe() {
        String expirado = pedirParaOSupervisor("expira@x.ao");
        em.flush();
        jdbc.update("update alteracao_email set expira_em = now() - interval '1 hour' where usuario_id = ?", dados.supervisor);
        em.clear();
        assertThatThrownBy(() -> alteracoes.confirmar(expirado)).isInstanceOf(ResponseStatusException.class);

        String primeiro = pedirParaOSupervisor("primeiro@x.ao");
        String segundo = pedirParaOSupervisor("segundo@x.ao");
        assertThatThrownBy(() -> alteracoes.confirmar(primeiro)).isInstanceOf(ResponseStatusException.class);
        alteracoes.confirmar(segundo);
        assertThat(email(dados.supervisor)).isEqualTo("segundo@x.ao");

        String cancelado = pedirParaOSupervisor("cancelado@x.ao");
        alteracoes.cancelar(dados.supervisor, dados.comoEmpresa());
        assertThat(alteracoes.pendente(dados.supervisor)).isEmpty();
        assertThatThrownBy(() -> alteracoes.confirmar(cancelado)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void emailEmUsoOuIgualAoAtualRecusado() {
        assertThatThrownBy(() -> alteracoes.pedir(dados.supervisor, email(outros.supervisor), dados.comoEmpresa()))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("Este email já está em uso.");
        assertThatThrownBy(() -> alteracoes.pedir(dados.supervisor, email(dados.supervisor), dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("É o email atual da conta.");
    }

    @Test
    void emailOcupadoEntreOPedidoEAConfirmacao() {
        String token = pedirParaOSupervisor("disputado@x.ao");
        em.flush();
        jdbc.update("update usuario set email = 'disputado@x.ao' where id = ?", outros.supervisor);
        em.clear();

        assertThatThrownBy(() -> alteracoes.confirmar(token))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("Este email já está em uso.");
    }

    @Test
    void soQuemGereAContaPede() {
        assertThatThrownBy(() -> alteracoes.pedir(dados.supervisor, "x1@x.ao", outros.comoEmpresa()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> alteracoes.pedir(dados.estudante, "x2@x.ao", dados.comoEmpresa()))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        Authentication coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        alteracoes.pedir(dados.orientador, "orient@x.ao", coordenacao);
        alteracoes.pedir(dados.estudante, "estud@x.ao", coordenacao);
        assertThatThrownBy(() -> alteracoes.pedir(dados.supervisor, "x3@x.ao", coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        long admin = dados.usuario("Admin", null);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ADMIN'", admin);
        Authentication comoAdmin = autenticacao(admin, "ADMIN");
        assertThatThrownBy(() -> alteracoes.pedir(admin, "eu@x.ao", comoAdmin))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        alteracoes.pedir(dados.empresaUsuario, "rh.novo@x.ao", comoAdmin);
    }

    @Test
    void comOEmailDesligadoNaoSePede() {
        when(envio.ligado()).thenReturn(false);

        assertThatThrownBy(() -> alteracoes.pedir(dados.supervisor, "off@x.ao", dados.comoEmpresa()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O email não está ligado: não é possível confirmar o novo email.");
    }

    @Test
    void responsavelDaEmpresaConfirmaEOEmailDeContactoAcompanha() {
        jdbc.update("update empresa set email_contacto = (select email from usuario where id = ?) where id = ?",
                dados.empresaUsuario, dados.empresaId);
        long admin = dados.usuario("Admin", null);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ADMIN'", admin);

        alteracoes.pedir(dados.empresaUsuario, "rh.confirmado@x.ao", autenticacao(admin, "ADMIN"));
        ArgumentCaptor<Email> enviados = ArgumentCaptor.forClass(Email.class);
        verify(envio, atLeastOnce()).enviar(enviados.capture());
        List<Email> todos = enviados.getAllValues();
        Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)")
                .matcher(todos.stream().filter(e -> e.para().equals("rh.confirmado@x.ao")).findFirst().orElseThrow().texto());
        assertThat(m.find()).isTrue();

        alteracoes.confirmar(m.group(1));
        em.flush();

        assertThat(jdbc.queryForObject("select email_contacto from empresa where id = ?", String.class, dados.empresaId))
                .isEqualTo("rh.confirmado@x.ao");
    }

    @Test
    void quemGereVeOEmailPorConfirmar() {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        Authentication coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        long admin = dados.usuario("Admin", null);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ADMIN'", admin);

        alteracoes.pedir(dados.supervisor, "p.sup@x.ao", dados.comoEmpresa());
        alteracoes.pedir(dados.orientador, "p.ori@x.ao", coordenacao);
        alteracoes.pedir(dados.estudante, "p.est@x.ao", coordenacao);
        alteracoes.pedir(dados.empresaUsuario, "p.emp@x.ao", autenticacao(admin, "ADMIN"));

        assertThat(supervisores.listar(dados.comoEmpresa(), org.springframework.data.domain.PageRequest.of(0, 20)).getContent())
                .filteredOn(x -> x.id() == dados.supervisor).singleElement()
                .satisfies(x -> assertThat(x.emailPendente()).isEqualTo("p.sup@x.ao"));
        assertThat(orientadores.listar(null, org.springframework.data.domain.PageRequest.of(0, 50), coordenacao).getContent())
                .filteredOn(x -> x.id() == dados.orientador).singleElement()
                .satisfies(x -> assertThat(x.emailPendente()).isEqualTo("p.ori@x.ao"));
        assertThat(estudantes.atualizarEstudante(dados.estudante, new AtualizarEstudanteRequest(
                "Ana Silva", null, null, null, null, null, null, null, null, null)).emailPendente()).isEqualTo("p.est@x.ao");
        assertThat(empresasServico.obterPorId(dados.empresaId).emailPendente()).isEqualTo("p.emp@x.ao");
    }
}
