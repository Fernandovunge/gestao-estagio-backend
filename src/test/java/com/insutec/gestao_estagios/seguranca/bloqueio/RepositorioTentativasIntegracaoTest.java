package com.insutec.gestao_estagios.seguranca.bloqueio;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.seguranca.acessos.SituacaoAcessoContas;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Consultas da tabela tentativa_login e do registo de acessos contra a base do .env (apaga o que cria). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class RepositorioTentativasIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_repositorio_tentativas";

    /** Base própria: nunca a de desenvolvimento (ver TestesUsamBaseTemporariaTest). */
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

    private static final String EMAIL = "teste-tentativas-it@x.ao";
    private static final String NUMERO = "TESTEIT01";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private SituacaoAcessoContas situacao;
    @Autowired private ProtecaoLogin protecao;

    private Long conta;

    @BeforeEach
    void preparar() {
        limpar();
        conta = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values ('Estudante IT', ?, 'hash', true, true, false, now(), now()) returning id
                """, Long.class, EMAIL);
        jdbc.update("insert into estudante (usuario_id, numero_estudante) values (?, ?)", conta, NUMERO);
    }

    @AfterEach
    void limpar() {
        jdbc.update("delete from tentativa_login where identificador in (?, ?)", EMAIL, NUMERO.toLowerCase());
        jdbc.update("delete from registo_acesso where identificador in (?, ?)", EMAIL, NUMERO.toLowerCase());
        jdbc.update("delete from estudante where numero_estudante = ?", NUMERO);
        jdbc.update("delete from usuario where email = ?", EMAIL);
    }

    private void bloquear(String identificador, Instant ate) {
        jdbc.update("insert into tentativa_login (identificador, falhas, ultima_falha, bloqueado_ate) values (?, 0, now(), ?)",
                identificador, Timestamp.from(ate));
    }

    @Test
    void bloqueioPeloNumeroDeEstudante() {
        Instant ate = Instant.now().plus(10, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        bloquear(NUMERO.toLowerCase(), ate);

        assertThat(situacao.bloqueadasAte(List.of(conta))).containsEntry(conta, ate);
    }

    @Test
    void bloqueioExpiradoNaoConta() {
        bloquear(EMAIL, Instant.now().minus(1, ChronoUnit.MINUTES));

        assertThat(situacao.bloqueadasAte(List.of(conta))).doesNotContainKey(conta);
    }

    @Test
    void ultimoLoginCertoDaConta() {
        Instant antes = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        Instant depois = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        jdbc.update("insert into registo_acesso (usuario_id, identificador, evento, criado_em) values (?, ?, 'LOGIN_SUCESSO', ?)",
                conta, EMAIL, Timestamp.from(antes));
        jdbc.update("insert into registo_acesso (usuario_id, identificador, evento, criado_em) values (?, ?, 'LOGIN_SUCESSO', ?)",
                conta, EMAIL, Timestamp.from(depois));
        jdbc.update("insert into registo_acesso (usuario_id, identificador, evento, criado_em) values (?, ?, 'LOGIN_SENHA_ERRADA', now())",
                conta, EMAIL);

        assertThat(situacao.ultimosAcessos(List.of(conta))).containsEntry(conta, depois);
    }

    private BloqueioAtivo doTeste() {
        return protecao.bloqueiosEmCurso().stream()
                .filter(b -> b.identificador().equals(EMAIL) || b.identificador().equals(NUMERO.toLowerCase()))
                .findFirst().orElse(null);
    }

    @Test
    void emCursoSoOsAtivos() {
        bloquear(EMAIL, Instant.now().minus(1, ChronoUnit.MINUTES));
        assertThat(doTeste()).isNull();

        jdbc.update("delete from tentativa_login where identificador = ?", EMAIL);
        bloquear(EMAIL, Instant.now().plus(10, ChronoUnit.MINUTES));
        assertThat(doTeste()).isNotNull();
    }

    @Test
    void emCursoResolveContaPeloNumeroETrazOUltimoIp() {
        bloquear(NUMERO.toLowerCase(), Instant.now().plus(10, ChronoUnit.MINUTES));
        jdbc.update("insert into registo_acesso (usuario_id, identificador, evento, ip, navegador, criado_em) values (?, ?, 'LOGIN_SENHA_ERRADA', '10.0.0.1', 'antigo', now() - interval '5 minutes')",
                conta, NUMERO.toLowerCase());
        jdbc.update("insert into registo_acesso (usuario_id, identificador, evento, ip, navegador, criado_em) values (?, ?, 'BLOQUEIO_ATIVADO', '10.0.0.7', 'Firefox', now())",
                conta, NUMERO.toLowerCase());

        BloqueioAtivo b = doTeste();

        assertThat(b.usuarioId()).isEqualTo(conta);
        assertThat(b.nomeUsuario()).isEqualTo("Estudante IT");
        assertThat(b.ultimoIp()).isEqualTo("10.0.0.7");
        assertThat(b.navegador()).isEqualTo("Firefox");
        assertThat(b.falhas()).isEqualTo(5); // o bloqueio recomeça a contagem: mostra o limite configurado
    }

    @Test
    void emCursoResolveContaPeloEmail() {
        bloquear(EMAIL, Instant.now().plus(10, ChronoUnit.MINUTES));

        assertThat(doTeste().usuarioId()).isEqualTo(conta);
    }
}
