package com.insutec.gestao_estagios.cursos;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cursos.controller.PlanoCursoController;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.AtividadeItem;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest.Modulo;
import com.insutec.gestao_estagios.cursos.service.PlanoCursoService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Plano do curso: a coordenação grava e lê o plano de cada curso (spec 2026-11-23, secção 1). */
@SpringBootTest
@Transactional
class PlanoCursoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_curso_api";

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
    @Autowired private PlanoCursoService servico;
    @Autowired private PlanoCursoController controlador;

    private long curso;
    private Authentication coordenacao;

    private long usuario(String nome, Long inst) {
        return jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class,
                nome, "pc" + System.nanoTime() + "@x.ao", inst);
    }

    @BeforeEach
    void preparar() {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class,
                inst, "EISI " + System.nanoTime());
        coordenacao = autenticacao(usuario("Coordenação", inst), "INSTITUICAO");
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private static Modulo modulo(String nome, double horas, String... atividades) {
        return new Modulo(nome, "Objetivo de " + nome, BigDecimal.valueOf(horas),
                java.util.Arrays.stream(atividades).map(t -> new AtividadeItem(t, null)).toList());
    }

    @Test
    void gravarELer() {
        servico.gravar(curso, new PlanoCursoRequest(List.of(
                modulo("Introdução e ambientação", 4, "Conhecer a equipa", "Regras", "Ferramentas"),
                modulo("Suporte técnico", 16))), coordenacao);

        var r = servico.obter(curso, coordenacao);
        assertThat(r.totalHoras()).isEqualByComparingTo("20.0");
        assertThat(r.modulos()).extracting(m -> m.nome()).containsExactly("Introdução e ambientação", "Suporte técnico");
        assertThat(r.modulos().getFirst().atividades()).extracting(a -> a.titulo())
                .containsExactly("Conhecer a equipa", "Regras", "Ferramentas");
        assertThat(r.modulos().get(1).atividades()).isEmpty();
    }

    @Test
    void substituiTudo() {
        servico.gravar(curso, new PlanoCursoRequest(List.of(modulo("A", 4), modulo("B", 16))), coordenacao);
        servico.gravar(curso, new PlanoCursoRequest(List.of(modulo("C", 80, "X"))), coordenacao);
        var r = servico.obter(curso, coordenacao);
        assertThat(r.modulos()).extracting(m -> m.nome()).containsExactly("C");
        assertThat(r.totalHoras()).isEqualByComparingTo("80");
    }

    @Test
    void semPlano404() {
        assertThatThrownBy(() -> servico.obter(curso, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("O curso ainda não tem plano.");
    }

    @Test
    void outraInstituicao404() {
        long outra = jdbc.queryForObject("""
                insert into instituicao (nome, sigla, criado_em, atualizado_em)
                values ('Outra', ?, now(), now()) returning id""", Long.class, "O" + System.nanoTime() % 100000);
        Authentication alheia = autenticacao(usuario("Coord. alheia", outra), "INSTITUICAO");
        assertThatThrownBy(() -> servico.gravar(curso, new PlanoCursoRequest(List.of(modulo("A", 4))), alheia))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void soCoordenacao403() {
        Authentication estudante = autenticacao(usuario("Estudante", null), "ESTUDANTE");
        SecurityContextHolder.getContext().setAuthentication(estudante);
        assertThatThrownBy(() -> controlador.gravar(curso, new PlanoCursoRequest(List.of(modulo("A", 4))), estudante))
                .isInstanceOf(AuthorizationDeniedException.class);
    }

    @Test
    void semModulos400() {
        assertThatThrownBy(() -> servico.gravar(curso, new PlanoCursoRequest(List.of()), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O plano tem de ter pelo menos um módulo.");
    }
}
