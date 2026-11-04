package com.insutec.gestao_estagios.seguranca.bloqueio;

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
class RepositorioTentativasIT {

    private static final String EMAIL = "teste-tentativas-it@x.ao";
    private static final String NUMERO = "TESTEIT01";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private SituacaoAcessoContas situacao;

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
}
