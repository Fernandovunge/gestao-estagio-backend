package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.estagios.dto.RegistoRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.RegistoService;
import com.insutec.gestao_estagios.estagios.service.ResumoService;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import com.insutec.gestao_estagios.estagios.service.TarefaAtividadeService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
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

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Um estágio externo registado depois de terminar não tem diário, atividades nem tarefas (spec 2026-11-21). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class SemAcompanhamentoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_sem_acompanhamento";
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2027-05-10T10:00:00Z");
    static final String MENSAGEM = "Este estágio foi registado depois de terminar; não tem acompanhamento.";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) throws Exception {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        String pasta = Files.createTempDirectory("sem-acompanhamento").toString();
        registo.add("app.storage.dir", () -> pasta);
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

    @Autowired private RegistoService registos;
    @Autowired private SubmissaoAtividadeService submissoes;
    @Autowired private TarefaAtividadeService tarefas;
    @Autowired private ResumoService resumos;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private jakarta.persistence.EntityManager em;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        dados = new DadosPlano(jdbc).criar("CONCLUIDO", "2027-02-01", "2027-04-30");
        jdbc.update("update estagio set sem_acompanhamento = true, horas_declaradas = 120 where id = ?", dados.externo);
    }

    @Test
    void rotasDeAcompanhamentoRecusamEstagioSemAcompanhamento() {
        long atividade = dados.atividade(dados.externo, "Relatório", "2027-04-20", "POR_SUBMETER");

        assertThatThrownBy(() -> registos.criar(dados.externo,
                new RegistoRequest(LocalDate.of(2027, 4, 20), "Atividades do dia no escritório.", new BigDecimal("8")),
                dados.comoEstudanteExterno()))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM);
        assertThatThrownBy(() -> submissoes.submeter(atividade, "Descrição longa o suficiente para a entrega.", List.of(),
                dados.comoEstudanteExterno()))
                .isInstanceOf(RegraNegocioException.class).hasMessage(MENSAGEM);
        // As tarefas já respondem 404 sem plano formalizado (padrão da área): fica recusado na mesma.
        assertThatThrownBy(() -> tarefas.criar(atividade, new TarefaRequest("Rever o texto", null),
                dados.comoEstudanteExterno()))
                .isInstanceOfAny(RegraNegocioException.class,
                        RecursoNaoEncontradoException.class);
    }

    @Test
    void resumoDePresencaNaoRebenta() {
        em.flush();
        em.clear();
        Estagio e = em.find(Estagio.class, dados.externo);
        assertThat(e.isSemAcompanhamento()).isTrue();
        var r = resumos.calcular(e);
        assertThat(r.horasValidadas()).isEqualByComparingTo("0");
    }
}
