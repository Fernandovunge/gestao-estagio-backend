package com.insutec.gestao_estagios.notificacao;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.empresas.eventos.EmpresaRegistada;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O aviso só nasce depois do commit da operação: uma operação desfeita não deixa avisos.
 * Usa a base do .env e apaga tudo o que cria.
 */
@SpringBootTest(properties = {
        "app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.mail.host="})
class AvisoDepoisDoCommitTest {

    private static final String BASE = "gestao_estagios_it_aviso_commit";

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

    private static final String EMAIL_ADMIN = "teste-aviso-commit-admin@x.ao";
    private static final String NIF = "TESTE-AVISO-COMMIT";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEventPublisher eventos;
    @Autowired private PlatformTransactionManager transacoes;

    private Long adminId;

    @BeforeEach
    void preparar() {
        limpar();
        adminId = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values ('Admin de teste', ?, 'hash', true, true, false, now(), now()) returning id
                """, Long.class, EMAIL_ADMIN);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ADMIN'",
                adminId);
    }

    @AfterEach
    void limpar() {
        jdbc.update("delete from notificacao where referencia in (select 'empresa:' || id from empresa where nif = ?)", NIF);
        jdbc.update("delete from empresa where nif = ?", NIF);
        jdbc.update("delete from usuario_papel where usuario_id in (select id from usuario where email = ?)", EMAIL_ADMIN);
        jdbc.update("delete from usuario where email = ?", EMAIL_ADMIN);
    }

    /** Regista a empresa e publica o evento na mesma transação; desfaz no fim se pedido. */
    private Long registarEmpresa(boolean desfazer) {
        return new TransactionTemplate(transacoes).execute(estado -> {
            Long id = jdbc.queryForObject("""
                    insert into empresa (nome, nif, email_contacto) values ('Empresa de teste', ?, 'teste@x.ao')
                    returning id
                    """, Long.class, NIF);
            eventos.publishEvent(new EmpresaRegistada(id));
            if (desfazer) {
                estado.setRollbackOnly();
            }
            return id;
        });
    }

    private int avisosDoAdmin() {
        return jdbc.queryForObject("""
                select count(*) from notificacao where destinatario_id = ? and tipo = 'EMPRESA_REGISTADA'
                """, Integer.class, adminId);
    }

    @Test
    void commitGeraAviso() {
        registarEmpresa(false);

        assertThat(avisosDoAdmin()).isEqualTo(1);
    }

    @Test
    void rollbackNaoGeraAviso() {
        registarEmpresa(true);

        assertThat(avisosDoAdmin()).isZero();
    }
}
