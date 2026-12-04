package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioMapaServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_mapa";
    private static final String NO_ANO = "2026-10-20T10:00:00Z";
    private static DadosCoordenacao dados;

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private RelatorioMapaService mapa;
    @Autowired private JdbcTemplate jdbc;

    private long inst, ano, informatica, gestao, empresa;

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        informatica = dados.curso(inst, "Engenharia Informática");
        gestao = dados.curso(inst, "Gestão de Empresas");
        empresa = dados.empresa("Kianda Tech");
    }

    private List<LinhaMapa> recolher(Long curso) {
        return mapa.recolher(DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", null, curso, null));
    }

    private Map<String, String> estados() {
        return recolher(null).stream().collect(Collectors.toMap(LinhaMapa::estudante, LinhaMapa::estado));
    }

    private long estagio(long estudante, String estado) {
        return dados.estagio(estudante, empresa, null, estado, "2026-11-02", "2027-01-29", NO_ANO);
    }

    @Test
    void cadaEstado() {
        dados.estudante(inst, informatica, "Busca");
        dados.pedidoExterno(dados.estudante(inst, informatica, "Aguarda"), "PENDENTE", NO_ANO);
        estagio(dados.estudante(inst, informatica, "Prepara"), "EM_PREPARACAO");
        estagio(dados.estudante(inst, informatica, "Curso"), "EM_CURSO");
        dados.avaliacao(estagio(dados.estudante(inst, informatica, "Concluiu"), "CONCLUIDO"), "FECHADA", "15.0", "APROVADO", "300");
        dados.avaliacao(estagio(dados.estudante(inst, informatica, "Chumbou"), "CONCLUIDO"), "FECHADA", "8.0", "REPROVADO", "300");
        estagio(dados.estudante(inst, informatica, "Desistiu"), "INTERROMPIDO");

        assertThat(estados()).containsExactlyInAnyOrderEntriesOf(Map.of("Busca", "Em busca", "Aguarda", "A aguardar aprovação",
                "Prepara", "Em preparação", "Curso", "Em curso", "Concluiu", "Concluído", "Chumbou", "Reprovado",
                "Desistiu", "Desistente"));
        assertThat(RelatorioMapaService.ESTADOS).containsExactly("Em busca", "A aguardar aprovação", "Em preparação", "Em curso",
                "Concluído", "Reprovado", "Desistente");
    }

    @Test
    void quemEntra() {
        long antigo = dados.estudante(inst, informatica, "Aprovado antes");
        long s = dados.estagio(antigo, empresa, null, "CONCLUIDO", "2026-03-01", "2026-06-01", "2026-02-10T10:00:00Z");
        dados.avaliacao(s, "FECHADA", "15.0", "APROVADO", "300");
        long reprovadoAntes = dados.estudante(inst, informatica, "Reprovado antes");
        long r = dados.estagio(reprovadoAntes, empresa, null, "CONCLUIDO", "2026-03-01", "2026-06-01", "2026-02-10T10:00:00Z");
        dados.avaliacao(r, "FECHADA", "8.0", "REPROVADO", "300");
        dados.desativar(dados.estudante(inst, informatica, "Inativo"));
        long inativoComEstagio = dados.estudante(inst, informatica, "Inativo com estágio");
        estagio(inativoComEstagio, "EM_CURSO");
        dados.desativar(inativoComEstagio);

        assertThat(estados()).containsOnlyKeys("Reprovado antes", "Inativo com estágio");
        assertThat(estados().get("Reprovado antes")).isEqualTo("Em busca");
    }

    @Test
    void doisEstagios() {
        long e = dados.estudante(inst, informatica, "Rui");
        dados.estagio(e, empresa, null, "INTERROMPIDO", "2026-11-02", "2026-12-01", "2026-10-20T10:00:00Z");
        dados.estagio(e, empresa, null, "EM_CURSO", "2027-01-04", "2027-03-31", "2026-12-20T10:00:00Z");

        List<LinhaMapa> l = recolher(null);
        assertThat(l).hasSize(1);
        assertThat(l.get(0).estado()).isEqualTo("Em curso");
        assertThat(l.get(0).inicio()).isEqualTo(LocalDate.parse("2027-01-04"));
    }

    @Test
    void estagioDoAnoAnteriorAindaADecorrer() {
        long e = dados.estudante(inst, informatica, "Começou antes");
        dados.estagio(e, empresa, null, "EM_CURSO", "2026-08-17", "2026-11-13", "2026-08-10T10:00:00Z");
        long t = dados.estudante(inst, informatica, "Terminou antes");
        dados.estagio(t, empresa, null, "INTERROMPIDO", "2026-03-01", "2026-04-01", "2026-02-10T10:00:00Z");

        assertThat(estados()).containsEntry("Começou antes", "Em curso").containsEntry("Terminou antes", "Em busca");
    }

    @Test
    void orientadorEEntidade() {
        long o = dados.orientador(inst, "Prof. Luís");
        long e = dados.estudante(inst, informatica, "Ana");
        dados.estagio(e, empresa, o, "EM_CURSO", "2026-11-02", "2027-01-29", NO_ANO);
        dados.estudante(inst, informatica, "Bia");

        List<LinhaMapa> l = recolher(null);
        assertThat(l).extracting(LinhaMapa::estudante).containsExactly("Ana", "Bia");
        assertThat(l.get(0).entidade()).isEqualTo("Kianda Tech");
        assertThat(l.get(0).orientador()).isEqualTo("Prof. Luís");
        assertThat(l.get(0).fim()).isEqualTo(LocalDate.parse("2027-01-29"));
        assertThat(l.get(1).entidade()).isNull();
        assertThat(l.get(1).orientador()).isNull();
        assertThat(l.get(0).numero()).isEqualTo("N" + e);
    }

    @Test
    void filtroCursoEOrdem() {
        dados.estudante(inst, gestao, "Gil");
        dados.estudante(inst, informatica, "Zita");
        dados.estudante(inst, informatica, "Bruno");

        assertThat(recolher(null)).extracting(LinhaMapa::estudante).containsExactly("Bruno", "Zita", "Gil");
        assertThat(recolher(gestao)).extracting(LinhaMapa::estudante).containsExactly("Gil");
    }

    @Test
    void semCurso() {
        dados.estudante(inst, null, "Sem Curso");
        dados.estudante(inst, informatica, "Ana");

        List<LinhaMapa> l = recolher(null);
        assertThat(l).extracting(LinhaMapa::curso).containsExactly("Engenharia Informática", "Sem curso");
    }

    @Test
    void outraInstituicaoNaoEntra() {
        long outra = dados.instituicao();
        dados.estudante(outra, dados.curso(outra, "Direito"), "Alheio");

        assertThat(recolher(null)).isEmpty();
    }

    @Test
    void anoPassadoReconstituiOPedidoPendente() {
        long anterior = dados.ano(inst, "2025-10-01", "2026-07-31");
        long decididoDepois = dados.estudante(inst, informatica, "Decidido depois");
        dados.pedidoExterno(decididoDepois, "REJEITADO", "2026-06-10T10:00:00Z");
        jdbc.update("update pedido_estagio_externo set decidido_em = '2026-09-01T10:00:00Z' where estudante_id = ?", decididoDepois);
        long decididoAntes = dados.estudante(inst, informatica, "Decidido antes");
        dados.pedidoExterno(decididoAntes, "REJEITADO", "2026-06-10T10:00:00Z");
        jdbc.update("update pedido_estagio_externo set decidido_em = '2026-07-01T10:00:00Z' where estudante_id = ?", decididoAntes);
        dados.pedidoExterno(dados.estudante(inst, informatica, "Pedido depois"), "PENDENTE", "2026-10-10T10:00:00Z");

        Map<String, String> estados = mapa.recolher(DadosCoordenacao.ambito(inst, anterior, "2025-10-01", "2026-07-31", null, null, null))
                .stream().collect(Collectors.toMap(LinhaMapa::estudante, LinhaMapa::estado));

        assertThat(estados).containsEntry("Decidido depois", "A aguardar aprovação").containsEntry("Decidido antes", "Em busca")
                .containsEntry("Pedido depois", "Em busca");
    }
}
