package com.insutec.gestao_estagios.empresas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaInterna;
import com.insutec.gestao_estagios.empresas.service.EmpresaService;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** A empresa da própria instituição, para os estágios internos (spec 2026-11-23, secção 2). */
@SpringBootTest
@Transactional
class EmpresaInternaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_empresa_interna";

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
    @Autowired private EmpresaInterna interna;
    @Autowired private EmpresaService empresas;
    @Autowired private ConsultasPainel painel;
    @Autowired private InstituicaoRepository instituicoes;

    private Instituicao insutec() {
        return instituicoes.findById(jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class)).orElseThrow();
    }

    @Test
    void criaUmaVez() {
        var a = interna.daInstituicao(insutec());
        var b = interna.daInstituicao(insutec());
        assertThat(a.getId()).isEqualTo(b.getId());
        assertThat(a.getEstadoAprovacao()).isEqualTo(EstadoAprovacaoEmpresa.INTERNA);
        // A sigla (curta) é o que se mostra: «INSUTEC · <setor>».
        assertThat(a.getNome()).isEqualTo("INSUTEC");
        assertThat(a.getLocalidade()).isEqualTo("Luanda");
        assertThat(a.getSetorAtividade()).isEqualTo("Ensino");
        assertThat(a.getContaAtiva()).isFalse();
    }

    @Test
    void internaForaDasListas() {
        long antes = painel.empresas();
        var e = interna.daInstituicao(insutec());
        assertThat(empresas.listarEmpresas(PageRequest.of(0, 500)).getContent()).noneMatch(x -> x.id().equals(e.getId()));
        assertThat(empresas.pesquisarEmpresas(e.getNome(), PageRequest.of(0, 50)).getContent()).noneMatch(x -> x.id().equals(e.getId()));
        assertThat(painel.empresas()).isEqualTo(antes);
    }
}
