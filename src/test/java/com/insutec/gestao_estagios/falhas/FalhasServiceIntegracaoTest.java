package com.insutec.gestao_estagios.falhas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.falhas.dto.FalhaResponse;
import com.insutec.gestao_estagios.notificacao.service.LimpezaNotificacoesJob;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Registo das falhas em segundo plano e aviso ao ADMIN (spec 2026-11-16). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "app.estagios.transicoes-cron=-"})
class FalhasServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_falhas";
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2026-11-16T10:00:00Z");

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

    @Autowired private FalhasService falhas;
    @Autowired private LimpezaNotificacoesJob limpeza;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transacoes;

    private long admin1;
    private long admin2;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2026-11-16T10:00:00Z");
        jdbc.update("delete from notificacao");
        jdbc.update("delete from falha_sistema");
        jdbc.update("delete from usuario_papel");
        jdbc.update("delete from usuario");
        admin1 = usuario("Admin Um", "ADMIN", true);
        admin2 = usuario("Admin Dois", "ADMIN", true);
        usuario("Admin Inativo", "ADMIN", false);
        usuario("Coordenação", "INSTITUICAO", true);
    }

    private long usuario(String nome, String papel, boolean ativa) {
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', ?, true, false, now(), now()) returning id""", Long.class,
                nome, nome.replace(' ', '.').toLowerCase() + "@x.ao", ativa);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private List<Map<String, Object>> linhas() {
        return jdbc.queryForList("select * from falha_sistema order by id");
    }

    private List<Map<String, Object>> avisos() {
        return jdbc.queryForList("select * from notificacao where tipo = 'FALHA_SISTEMA' order by id");
    }

    @Test
    void primeiraFalhaCriaLinhaEAvisaOsAdmins() {
        falhas.registar(TipoFalha.IA_VETOR, "estudante:5", "Vetor do estudante Ana", "boom");

        assertThat(linhas()).singleElement().satisfies(l -> {
            assertThat(l.get("tipo")).isEqualTo("IA_VETOR");
            assertThat(l.get("chave")).isEqualTo("estudante:5");
            assertThat(l.get("descricao")).isEqualTo("Vetor do estudante Ana");
            assertThat(l.get("ocorrencias")).isEqualTo(1);
            assertThat(l.get("resolvida_em")).isNull();
        });
        List<Map<String, Object>> avisos = avisos();
        assertThat(avisos).extracting(a -> ((Number) a.get("destinatario_id")).longValue())
                .containsExactlyInAnyOrder(admin1, admin2);
        assertThat(avisos).allSatisfy(a -> {
            assertThat(a.get("titulo")).isEqualTo("Falha no sistema");
            assertThat(a.get("link")).isEqualTo("/admin/servicos");
            assertThat(a.get("referencia")).isEqualTo("falha:IA_VETOR");
            assertThat(a.get("email_estado")).isEqualTo("PENDENTE");
            assertThat((String) a.get("mensagem")).contains("Vetor do estudante Ana").contains("boom");
        });
    }

    @Test
    void repeticaoEmAbertoSoSobeOContador() {
        falhas.registar(TipoFalha.IA_LOTE, "lote", "Cálculo de vetores da IA", "um");
        RELOGIO.acertar("2026-11-16T10:05:00Z");
        falhas.registar(TipoFalha.IA_LOTE, "lote", "Cálculo de vetores da IA", "dois");
        falhas.registar(TipoFalha.IA_LOTE, "lote", "Cálculo de vetores da IA", "três");

        assertThat(linhas()).singleElement().satisfies(l -> {
            assertThat(l.get("ocorrencias")).isEqualTo(3);
            assertThat(l.get("mensagem")).isEqualTo("três");
            assertThat(l.get("ultima_em").toString()).isNotEqualTo(l.get("primeira_em").toString());
        });
        assertThat(avisos()).hasSize(2);   // um por ADMIN ativo
    }

    @Test
    void depoisDeResolvidaUmaNovaOcorrenciaAbreLinhaNova() {
        falhas.registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:7", "Início automático do estágio #7", "x");
        long id = ((Number) linhas().get(0).get("id")).longValue();
        falhas.resolver(id, admin1);

        falhas.registar(TipoFalha.ESTAGIO_TRANSICAO, "estagio:7", "Início automático do estágio #7", "y");

        assertThat(linhas()).hasSize(2);
        assertThat(linhas().get(1).get("resolvida_em")).isNull();
        assertThat(linhas().get(1).get("ocorrencias")).isEqualTo(1);
    }

    @Test
    void noMaximoUmAvisoPorTipoPorHora() {
        falhas.registar(TipoFalha.IA_VETOR, "estudante:1", "Vetor 1", "x");
        RELOGIO.acertar("2026-11-16T10:10:00Z");
        falhas.registar(TipoFalha.IA_VETOR, "estudante:2", "Vetor 2", "x");
        assertThat(linhas()).hasSize(2);
        assertThat(avisos()).hasSize(2);   // só a primeira avisou (2 admins)

        falhas.registar(TipoFalha.IA_LOTE, "lote", "Lote", "x");
        assertThat(avisos()).hasSize(4);   // outro tipo avisa na mesma

        RELOGIO.acertar("2026-11-16T11:01:00Z");
        falhas.registar(TipoFalha.IA_VETOR, "estudante:3", "Vetor 3", "x");
        assertThat(avisos()).hasSize(6);
    }

    @Test
    void falhaDeEmailAvisaSoNoSino() {
        falhas.registar(TipoFalha.EMAIL, "notificacao:88", "Email para a@x.ao: Olá", "O email não foi entregue após 3 tentativas.");

        assertThat(avisos()).hasSize(2).allSatisfy(a -> assertThat(a.get("email_estado")).isEqualTo("NAO_APLICAVEL"));
    }

    @Test
    void mensagemLimpaECortada() {
        falhas.registar(TipoFalha.IA_LOTE, "lote", "d".repeat(300), "a\u0000b" + "x".repeat(600));

        Map<String, Object> l = linhas().get(0);
        String mensagem = (String) l.get("mensagem");
        assertThat(mensagem).doesNotContain("\u0000").startsWith("ab").hasSize(500);
        assertThat((String) l.get("descricao")).hasSize(200);
    }

    @Test
    void registoSobreviveAoRollbackDeQuemChama() {
        new TransactionTemplate(transacoes).executeWithoutResult(estado -> {
            falhas.registar(TipoFalha.ATIVIDADE_PRAZO, "atividade:3", "Prazo da atividade #3", "x");
            estado.setRollbackOnly();
        });

        assertThat(linhas()).hasSize(1);
    }

    @Test
    void registarNuncaLanca() {
        falhas.registar(TipoFalha.IA_LOTE, "c".repeat(81), "Lote", "x");

        assertThat(linhas()).isEmpty();
        assertThat(avisos()).isEmpty();
    }

    @Test
    void resolverJaResolvidaDa409EInexistente404() {
        falhas.registar(TipoFalha.IA_LOTE, "lote", "Lote", "x");
        long id = ((Number) linhas().get(0).get("id")).longValue();
        falhas.resolver(id, admin1);

        assertThatThrownBy(() -> falhas.resolver(id, admin1))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).isEqualTo("Esta falha já foi resolvida.");
                });
        assertThatThrownBy(() -> falhas.resolver(999_999L, admin1)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void listarEmAbertoEResolvidasDe30Dias() {
        falhas.registar(TipoFalha.IA_LOTE, "lote", "Aberta", "x");
        falhas.registar(TipoFalha.EMAIL, "notificacao:1", "Há 5 dias", "x");
        falhas.registar(TipoFalha.EMAIL, "notificacao:2", "Há 40 dias", "x");
        jdbc.update("update falha_sistema set resolvida_em = ?::timestamptz, resolvida_por_id = ? where chave = 'notificacao:1'",
                "2026-11-11T10:00:00Z", admin1);
        jdbc.update("update falha_sistema set resolvida_em = ?::timestamptz where chave = 'notificacao:2'",
                "2026-10-07T10:00:00Z");

        assertThat(falhas.listar(false)).extracting(FalhaResponse::descricao).containsExactly("Aberta");
        assertThat(falhas.listar(true)).singleElement().satisfies(f -> {
            assertThat(f.descricao()).isEqualTo("Há 5 dias");
            assertThat(f.resolvidaPor()).isEqualTo("Admin Um");
            assertThat(f.tipo()).isEqualTo("EMAIL");
            assertThat(f.resolvidaEm()).isNotNull();
        });
        assertThat(falhas.contarEmAberto()).isEqualTo(1);
    }

    @Test
    void resolverAutomaticamenteSemAutor() {
        falhas.registar(TipoFalha.IA_INDISPONIVEL, "servico", "Serviço de IA indisponível", "x");

        falhas.resolverAutomaticamente(TipoFalha.IA_INDISPONIVEL, "servico");
        falhas.resolverAutomaticamente(TipoFalha.IA_INDISPONIVEL, "servico");   // sem falha aberta: nada

        assertThat(falhas.listar(false)).isEmpty();
        assertThat(falhas.listar(true)).singleElement().satisfies(f -> assertThat(f.resolvidaPor()).isNull());
    }

    @Test
    void limpezaApagaResolvidasHaMaisDe90Dias() {
        falhas.registar(TipoFalha.EMAIL, "notificacao:1", "Velha", "x");
        falhas.registar(TipoFalha.EMAIL, "notificacao:2", "Recente", "x");
        falhas.registar(TipoFalha.EMAIL, "notificacao:3", "Aberta", "x");
        jdbc.update("update falha_sistema set resolvida_em = now() - interval '91 days' where chave = 'notificacao:1'");
        jdbc.update("update falha_sistema set resolvida_em = now() - interval '89 days' where chave = 'notificacao:2'");
        jdbc.update("update falha_sistema set primeira_em = now() - interval '200 days' where chave = 'notificacao:3'");
        RELOGIO.acertar(java.time.Instant.now().toString());

        limpeza.limpar();

        assertThat(linhas()).extracting(l -> l.get("descricao")).containsExactlyInAnyOrder("Recente", "Aberta");
    }
}
