package com.insutec.gestao_estagios.apoio;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;

/**
 * Cria e apaga uma base PostgreSQL só para um teste (credenciais do .env), para testes que precisam
 * de uma base vazia e não podem mexer na de desenvolvimento.
 */
public final class BaseTemporaria {

    private static final Properties ENV = lerEnv();

    private BaseTemporaria() {
    }

    private static Properties lerEnv() {
        Properties p = new Properties();
        try (var r = Files.newBufferedReader(Path.of(".env"))) {
            p.load(r);
        } catch (Exception e) {
            throw new IllegalStateException("Sem .env para criar a base de teste", e);
        }
        return p;
    }

    public static String url(String base) {
        return "jdbc:postgresql://" + ENV.getProperty("DB_HOST") + ":" + ENV.getProperty("DB_PORT") + "/" + base;
    }

    /** As credenciais do .env, para quem precise de ligar à base sem o Spring (por exemplo, testes de migrações). */
    public static String utilizador() {
        return ENV.getProperty("DB_USER");
    }

    public static String senha() {
        return ENV.getProperty("DB_PASSWORD");
    }

    private static void executar(String sql) {
        try (Connection c = DriverManager.getConnection(url("postgres"), ENV.getProperty("DB_USER"), ENV.getProperty("DB_PASSWORD"))) {
            c.createStatement().execute(sql);
        } catch (Exception e) {
            throw new IllegalStateException(sql, e);
        }
    }

    /** Cria a base vazia e devolve o URL JDBC. */
    public static String criar(String base) {
        executar("drop database if exists " + base);
        executar("create database " + base);
        return url(base);
    }

    public static void apagar(String base) {
        executar("select pg_terminate_backend(pid) from pg_stat_activity where datname = '" + base + "' and pid <> pg_backend_pid()");
        executar("drop database if exists " + base);
    }
}
