package com.insutec.gestao_estagios.identity;

import com.insutec.gestao_estagios.identity.service.GestaoContasService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dois administradores a desativarem-se um ao outro ao mesmo tempo nunca deixam o sistema sem ADMIN.
 * Corre numa base própria e temporária (os únicos ADMIN são os do teste), apagada no fim.
 */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class AdminsSimultaneosTest {

    private static final String BASE = "gestao_estagios_it_admins";
    private static final Properties ENV = lerEnv();

    @Autowired private GestaoContasService servico;
    @Autowired private JdbcTemplate jdbc;

    private static Properties lerEnv() {
        Properties p = new Properties();
        try (var r = Files.newBufferedReader(Path.of(".env"))) {
            p.load(r);
        } catch (Exception e) {
            throw new IllegalStateException("Sem .env para criar a base de teste", e);
        }
        return p;
    }

    private static String url(String base) {
        return "jdbc:postgresql://" + ENV.getProperty("DB_HOST") + ":" + ENV.getProperty("DB_PORT") + "/" + base;
    }

    private static void executar(String sql) throws Exception {
        try (Connection c = DriverManager.getConnection(url("postgres"), ENV.getProperty("DB_USER"), ENV.getProperty("DB_PASSWORD"))) {
            c.createStatement().execute(sql);
        }
    }

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) throws Exception {
        executar("drop database if exists " + BASE);
        executar("create database " + BASE);
        registo.add("spring.datasource.url", () -> url(BASE));
    }

    @AfterAll
    static void apagarBase() throws Exception {
        // As ligações do pool fecham com o contexto; forçar o fim das que restarem.
        executar("select pg_terminate_backend(pid) from pg_stat_activity where datname = '" + BASE + "' and pid <> pg_backend_pid()");
        executar("drop database if exists " + BASE);
    }

    private long criarAdmin(String email) {
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values ('Admin', ?, 'hash', true, true, false, now(), now()) returning id
                """, Long.class, email);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = 'ADMIN'", id);
        return id;
    }

    @Test
    void doisAdminsNaoSeDesativamAoMesmoTempo() throws Exception {
        long a = criarAdmin("admin-a@it.ao");
        long b = criarAdmin("admin-b@it.ao");
        ExecutorService duas = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 20; ronda++) {
                jdbc.update("update usuario set conta_ativa = true where id in (?, ?)", a, b);
                CountDownLatch partida = new CountDownLatch(1);
                Future<Boolean> aDesativaB = duas.submit(() -> tentar(partida, b, a));
                Future<Boolean> bDesativaA = duas.submit(() -> tentar(partida, a, b));
                partida.countDown();
                boolean um = aDesativaB.get(20, TimeUnit.SECONDS), dois = bDesativaA.get(20, TimeUnit.SECONDS);

                Integer ativos = jdbc.queryForObject("""
                        select count(*) from usuario u join usuario_papel up on up.usuario_id = u.id
                        join papel p on p.id = up.papel_id where p.nome = 'ADMIN' and u.conta_ativa
                        """, Integer.class);
                assertThat(ativos).as("ronda %d", ronda).isEqualTo(1);
                assertThat(um ^ dois).as("ronda %d: só uma das desativações passa", ronda).isTrue();
            }
        } finally {
            duas.shutdownNow();
        }
    }

    /** O autor desativa o alvo; devolve true se conseguiu. */
    private boolean tentar(CountDownLatch partida, long alvo, long autor) throws InterruptedException {
        partida.await();
        try {
            servico.definirAtiva(alvo, false, autenticacao(autor, "ADMIN"));
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
