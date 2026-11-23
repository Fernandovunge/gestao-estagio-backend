package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.estagios.dto.NovoPrazoRequest;
import com.insutec.gestao_estagios.estagios.dto.PedirCorrecoesRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.service.DecisaoAtividadeService;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Um prazo mudado à mão deixa de ser recalculado pelas horas (spec 2026-11-23, secção 3). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class PrazoManualIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_prazo_manual";
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2027-02-10T10:00:00Z");

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        RelogioAjustavel relogioDoTeste() {
            return RELOGIO;
        }
    }

    @Autowired private DecisaoAtividadeService decisoes;
    @Autowired private SubmissaoAtividadeService submissoes;
    @Autowired private PlanoEstagioService planos;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2027-02-10T10:00:00Z");
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    private long calculada(String prazo, String estado) {
        long id = dados.atividade(dados.estagio, "Ecrã de login", prazo, estado);
        jdbc.update("update atividade set prazo_calculado = true where id = ?", id);
        return id;
    }

    private long submetida() {
        long id = calculada("2027-02-13", "POR_SUBMETER");
        submissoes.submeter(id, "Fiz o formulário com validação e a ligação à API.", List.of(), dados.comoEstudante());
        return id;
    }

    private boolean calculado(long id) {
        em.flush();
        return Boolean.TRUE.equals(jdbc.queryForObject("select prazo_calculado from atividade where id = ?", Boolean.class, id));
    }

    @Test
    void novoPrazoTornaManual() {
        long a = calculada("2027-02-05", "NAO_ENTREGUE");
        decisoes.novoPrazo(a, new NovoPrazoRequest(LocalDate.parse("2027-02-17"), "Doença."), dados.comoSupervisor());
        assertThat(calculado(a)).isFalse();
    }

    @Test
    void correcaoComPrazoNovoTornaManual() {
        long a = submetida();
        decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest("Falta a validação do email.", LocalDate.parse("2027-02-20")),
                dados.comoSupervisor());
        assertThat(calculado(a)).isFalse();
    }

    @Test
    void correcaoSemMudarPrazoMantem() {
        long a = submetida();
        decisoes.pedirCorrecoes(a, new PedirCorrecoesRequest("Falta a validação do email.", LocalDate.parse("2027-02-13")),
                dados.comoSupervisor());
        assertThat(calculado(a)).isTrue();
    }

    @Test
    void edicaoDoPlanoComPrazoNovoTornaManual() {
        long a = calculada("2027-02-13", "POR_SUBMETER");
        planos.gravar(dados.estagio, new PlanoRequest(List.of(new PlanoRequest.Item(a, "Ecrã de login", null,
                LocalDate.parse("2027-02-20"))), "Ajuste do calendário."), dados.comoEmpresa());
        assertThat(calculado(a)).isFalse();
    }

    @Test
    void edicaoSemMudarPrazoMantem() {
        long a = calculada("2027-02-13", "POR_SUBMETER");
        planos.gravar(dados.estagio, new PlanoRequest(List.of(new PlanoRequest.Item(a, "Ecrã de login revisto", null,
                LocalDate.parse("2027-02-13"))), "Título mais claro."), dados.comoEmpresa());
        assertThat(calculado(a)).isTrue();
    }
}
