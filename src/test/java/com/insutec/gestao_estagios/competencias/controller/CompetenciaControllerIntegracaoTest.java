package com.insutec.gestao_estagios.competencias.controller;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.competencias.dto.CompetenciaResponse;
import com.insutec.gestao_estagios.competencias.dto.NovaCompetenciaRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class CompetenciaControllerIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_competencia_manual";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private CompetenciaController controlador;
    @Autowired private JdbcTemplate jdbc;

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private void como(String papel) {
        Authentication a = autenticacao(1L, papel);
        SecurityContextHolder.getContext().setAuthentication(a);
    }

    @Test
    void empresaAcrescentaCompetenciaNovaAoCatalogo() {
        como("EMPRESA");
        CompetenciaResponse nova = controlador.criar(new NovaCompetenciaRequest("  Gestão  de Redes "));

        assertThat(nova.nome()).isEqualTo("Gestão de Redes");
        assertThat(jdbc.queryForObject("select nome from competencia where id = ?", String.class, nova.id())).isEqualTo("Gestão de Redes");
    }

    @Test
    void nomeQueJaExisteDevolveADoCatalogo() {
        como("EMPRESA");
        CompetenciaResponse primeira = controlador.criar(new NovaCompetenciaRequest("Power BI"));
        CompetenciaResponse outra = controlador.criar(new NovaCompetenciaRequest("power  bi"));

        assertThat(outra.id()).isEqualTo(primeira.id());
        assertThat(jdbc.queryForObject("select count(*) from competencia where nome_normalizado = 'power bi'", Integer.class)).isEqualTo(1);
    }

    @Test
    void soAEmpresaAcrescenta() {
        for (String papel : new String[]{"ESTUDANTE", "SUPERVISOR", "INSTITUICAO"}) {
            como(papel);
            assertThatThrownBy(() -> controlador.criar(new NovaCompetenciaRequest("Excel")))
                    .isInstanceOf(AuthorizationDeniedException.class);
        }
    }
}
