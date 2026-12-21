package com.insutec.gestao_estagios.painel;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.Fabrica;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.service.ConsultaCandidaturaService;
import com.insutec.gestao_estagios.candidaturas.service.ConsultaCandidaturaService.FiltroCandidaturas;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada número do painel da coordenação abre uma lista com exatamente os registos que contou. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class ListasDoPainelIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_listas_painel";
    private static final PageRequest PAGINA = PageRequest.of(0, 50);

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ConsultasPainel consultas;
    @Autowired private EstudanteService estudantes;
    @Autowired private ConsultaCandidaturaService candidaturas;
    @Autowired private com.insutec.gestao_estagios.estagios.service.ConsultaEstagioService estagios;

    private long inst;
    private long curso;
    private long outroCurso;
    private long bi;
    private Authentication coordenacao;
    private int seq;

    @BeforeEach
    void preparar() {
        inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Informática') returning id", Long.class, inst);
        outroCurso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Gestão') returning id", Long.class, inst);
        bi = jdbc.queryForObject("""
                insert into tipo_documento (instituicao_id, nome, obrigatorio, ativo, aplica_a, criado_em, atualizado_em)
                values (?, 'BI', true, true, 'TODOS', now(), now()) returning id""", Long.class, inst);
        long coord = usuario(true);
        coordenacao = Fabrica.autenticacao(coord, "INSTITUICAO");
    }

    private long usuario(boolean ativo) {
        int n = ++seq;
        return jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', ?, true, false, ?, now(), now()) returning id""", Long.class, "E" + n, "lp" + n + "@x.ao", ativo, inst);
    }

    /** Estudante do curso; {@code comBi} = entregou o único documento obrigatório (fica apto). */
    private long estudante(long cursoId, boolean ativo, boolean comBi) {
        long id = usuario(ativo);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)", id, "LP" + id, inst, cursoId);
        if (comBi) {
            long f = jdbc.queryForObject("""
                    insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                    values ('a.pdf', 'application/pdf', 1, ?, ?, ?) returning id""", Long.class, "h" + id, "c/" + id, id);
            jdbc.update("insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id, estado) values (?, ?, ?, 'PENDENTE')", id, bi, f);
        }
        return id;
    }

    private long candidatura(long estudante, String estado, String submetida) {
        int n = ++seq;
        long empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values (?, ?, 'e@x.ao', 'APROVADA', true, now(), now()) returning id""", Long.class, "Emp" + n, "N" + n);
        long vaga = jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura)
                values (?, 'Vaga', 'd', 'Informática', 'REMOTO', date '2027-12-01') returning id""", Long.class, empresa);
        return jdbc.queryForObject("insert into candidatura (estudante_id, vaga_id, estado, submetida_em) values (?, ?, ?, ?::timestamptz) returning id",
                Long.class, estudante, vaga, estado, submetida);
    }

    private List<Long> ids(org.springframework.data.domain.Page<EstudanteResponse> p) {
        return p.getContent().stream().map(EstudanteResponse::id).toList();
    }

    @Test
    void aptosEEstudantesDoCurso_saoOsQueOPainelConta() {
        long apto = estudante(curso, true, true);
        long semBi = estudante(curso, true, false);
        long desativado = estudante(curso, false, true);
        long deOutroCurso = estudante(outroCurso, true, true);

        assertThat(consultas.aptos(inst, curso)).containsExactly(apto);
        assertThat(consultas.aptos(inst, null)).containsExactlyInAnyOrder(apto, deOutroCurso);
        assertThat(ids(estudantes.listarFiltrados(null, false, true, null, PAGINA, coordenacao))).containsExactlyInAnyOrder(apto, deOutroCurso);
        assertThat(ids(estudantes.listarFiltrados(curso, false, true, null, PAGINA, coordenacao))).containsExactly(apto);
        assertThat(ids(estudantes.listarFiltrados(curso, true, false, null, PAGINA, coordenacao))).containsExactlyInAnyOrder(apto, semBi);
        assertThat(ids(estudantes.listarFiltrados(curso, false, false, null, PAGINA, coordenacao))).containsExactlyInAnyOrder(apto, semBi, desativado);
        assertThat(consultas.aptosPorCurso(inst).get(curso)).isEqualTo(1L);
        assertThat(consultas.estudantesAtivosPorCurso(inst).get(curso)).isEqualTo(2L);
        assertThat(ids(estudantes.listarFiltrados(outroCurso, true, true, null, PAGINA, coordenacao))).containsExactly(deOutroCurso);
    }

    @Test
    void semAptos_listaVazia_eOTermoFiltraDentroDoCurso() {
        long semBi = estudante(curso, true, false);
        assertThat(estudantes.listarFiltrados(curso, false, true, null, PAGINA, coordenacao)).isEmpty();
        String numero = "LP" + semBi;
        assertThat(ids(estudantes.listarFiltrados(curso, false, false, numero.toLowerCase(), PAGINA, coordenacao))).containsExactly(semBi);
        assertThat(estudantes.listarFiltrados(outroCurso, false, false, numero, PAGINA, coordenacao)).isEmpty();
    }

    @Test
    void candidaturas_porEstadosCursoEPeriodo() {
        long ana = estudante(curso, true, true);
        long rui = estudante(outroCurso, true, true);
        long dentro = candidatura(ana, "EM_ENTREVISTA", "2026-10-01T10:00:00Z");
        long submetida = candidatura(ana, "SUBMETIDA", "2026-10-02T10:00:00Z");
        candidatura(ana, "EM_ENTREVISTA", "2025-10-01T10:00:00Z");
        long doOutro = candidatura(rui, "EM_ENTREVISTA", "2026-10-01T10:00:00Z");
        candidatura(ana, "RETIRADA", "2026-10-03T10:00:00Z");
        LocalDate de = LocalDate.of(2026, 9, 1);
        LocalDate ate = LocalDate.of(2027, 7, 31);

        assertThat(lista(new FiltroCandidaturas(List.of(EstadoCandidatura.EM_ENTREVISTA), null, null, null, de, ate)))
                .containsExactlyInAnyOrder(dentro, doOutro);
        assertThat(lista(new FiltroCandidaturas(List.of(EstadoCandidatura.EM_ENTREVISTA), null, null, curso, de, ate)))
                .containsExactly(dentro);
        assertThat(lista(new FiltroCandidaturas(List.of(EstadoCandidatura.SUBMETIDA, EstadoCandidatura.EM_ENTREVISTA,
                EstadoCandidatura.APROVADA, EstadoCandidatura.CONFIRMADA), null, null, curso, de, ate)))
                .containsExactlyInAnyOrder(dentro, submetida);
        assertThat(lista(new FiltroCandidaturas(null, null, null, curso, null, null))).hasSize(4);
        assertThat(consultas.candidaturasPorCurso(inst, de.atStartOfDay(java.time.ZoneId.of("Africa/Luanda")).toInstant(),
                ate.plusDays(1).atStartOfDay(java.time.ZoneId.of("Africa/Luanda")).toInstant()).get(curso)).isEqualTo(2L);
    }

    /** Numa empresa (nem externo nem interno) o estágio nasce de uma candidatura confirmada. */
    private long estagio(long estudante, String estado, boolean externo, boolean interno, String criado) {
        Long candidatura = externo || interno ? null : candidatura(estudante, "CONFIRMADA", criado);
        Long vaga = candidatura == null ? null : jdbc.queryForObject("select vaga_id from candidatura where id = ?", Long.class, candidatura);
        int n = ++seq;
        long empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values (?, ?, 'e@x.ao', 'APROVADA', true, now(), now()) returning id""", Long.class, "EmpE" + n, "NE" + n);
        return jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, candidatura_id, vaga_id, estado, externo, interno, data_inicio, data_fim,
                                     confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, ?, ?, date '2026-10-01', date '2027-03-01', now(), ?::timestamptz, now()) returning id""",
                Long.class, estudante, empresa, candidatura, vaga, estado, externo, interno, criado);
    }

    @Test
    void estagiosDoAno_porTipo_saoOsQueOPainelConta() {
        long ana = estudante(curso, true, true);
        long rui = estudante(curso, true, true);
        long empresa = estagio(ana, "EM_CURSO", false, false, "2026-10-01T10:00:00Z");
        long interno = estagio(rui, "CONCLUIDO", false, true, "2026-10-02T10:00:00Z");
        long externo = estagio(estudante(curso, true, true), "EM_PREPARACAO", true, false, "2026-10-03T10:00:00Z");
        estagio(estudante(curso, true, true), "INTERROMPIDO", false, false, "2026-10-04T10:00:00Z");
        estagio(estudante(curso, true, true), "CONCLUIDO", false, false, "2025-10-04T10:00:00Z");
        LocalDate de = LocalDate.of(2026, 9, 1);
        LocalDate ate = LocalDate.of(2027, 7, 31);
        java.time.ZoneId luanda = java.time.ZoneId.of("Africa/Luanda");

        var porTipo = consultas.estagiosPorCurso(inst, de.atStartOfDay(luanda).toInstant(), ate.plusDays(1).atStartOfDay(luanda).toInstant()).get(curso);
        assertThat(porTipo).isEqualTo(new com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EstagiosPorTipo(1, 1, 1));
        assertThat(estagiosDaLista(null, de, ate)).containsExactlyInAnyOrder(empresa, interno, externo);
        assertThat(estagiosDaLista(com.insutec.gestao_estagios.estagios.dto.FiltroEstagios.TipoEstagio.EMPRESA, de, ate)).containsExactly(empresa);
        assertThat(estagiosDaLista(com.insutec.gestao_estagios.estagios.dto.FiltroEstagios.TipoEstagio.INTERNO, de, ate)).containsExactly(interno);
        assertThat(estagiosDaLista(com.insutec.gestao_estagios.estagios.dto.FiltroEstagios.TipoEstagio.EXTERNO, de, ate)).containsExactly(externo);
        assertThat(estagiosDaLista(null, null, null)).hasSize(4);
    }

    /** O que o número "Estágios" do painel abre: curso, ano letivo e sem os interrompidos. */
    private List<Long> estagiosDaLista(com.insutec.gestao_estagios.estagios.dto.FiltroEstagios.TipoEstagio tipo, LocalDate de, LocalDate ate) {
        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, null, curso, null, tipo, true, de, ate);
        return estagios.listar(coordenacao, f, PAGINA).getContent().stream().map(e -> e.id()).toList();
    }

    private List<Long> lista(FiltroCandidaturas f) {
        return candidaturas.daInstituicao(f, PAGINA, coordenacao).getContent().stream().map(CandidaturaResponse::id).toList();
    }
    // ── Tarefa 2 (painel E4): com/sem estágio, por empresa e a decorrer ──

    private static final java.time.ZoneId LUANDA = java.time.ZoneId.of("Africa/Luanda");

    /** Ano letivo ativo 2026/2027 (o único ativo). */
    private void anoAtivo() {
        jdbc.update("update ano_letivo set ativo = false");
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', date '2026-09-01', date '2027-07-31', true)", inst);
    }

    private java.time.Instant inicioAno() {
        return LocalDate.of(2026, 9, 1).atStartOfDay(LUANDA).toInstant();
    }

    private java.time.Instant fimAno() {
        return LocalDate.of(2027, 8, 1).atStartOfDay(LUANDA).toInstant();
    }

    private long empresa(String nome) {
        int n = ++seq;
        return jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values (?, ?, 'e@x.ao', 'APROVADA', true, now(), now()) returning id""", Long.class, nome, "NX" + n);
    }

    /** Estágio externo numa empresa dada (não precisa de candidatura). */
    private long estagioEm(long empresa, long estudante, String estado, String criado) {
        return jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, estado, externo, interno, data_inicio, data_fim,
                                     confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, true, false, date '2026-10-01', date '2027-03-01', ?::timestamptz, ?::timestamptz, now()) returning id""",
                Long.class, estudante, empresa, estado, criado, criado);
    }

    @Test
    void comEstagio_contaUmaVezQuemTemDoisEstagios() {
        anoAtivo();
        long e = empresa("Kianda");
        long ana = estudante(curso, true, true);
        estagioEm(e, ana, "INTERROMPIDO", "2026-10-01T10:00:00Z");
        estagioEm(e, ana, "EM_CURSO", "2026-11-01T10:00:00Z");
        long rui = estudante(curso, true, true);
        estagioEm(e, rui, "INTERROMPIDO", "2026-10-01T10:00:00Z");
        long eva = estudante(outroCurso, true, true);
        estagioEm(e, eva, "CONCLUIDO", "2025-10-01T10:00:00Z");
        long inativo = estudante(curso, false, true);
        estagioEm(e, inativo, "EM_CURSO", "2026-10-01T10:00:00Z");

        assertThat(consultas.comEstagio(inst, null, inicioAno(), fimAno())).containsExactly(ana);
        assertThat(ids(estudantes.listarFiltrados(null, false, false, true, false, null, PAGINA, coordenacao))).containsExactly(ana);
        assertThat(ids(estudantes.listarFiltrados(outroCurso, false, false, true, false, null, PAGINA, coordenacao))).isEmpty();
    }

    @Test
    void semEstagio_saoOsAtivosQueNaoTemEstagio() {
        anoAtivo();
        long e = empresa("Kianda");
        long ana = estudante(curso, true, true);
        estagioEm(e, ana, "EM_CURSO", "2026-11-01T10:00:00Z");
        long rui = estudante(curso, true, false);
        long eva = estudante(outroCurso, true, true);
        estudante(curso, false, true);

        assertThat(consultas.semEstagio(inst, null, inicioAno(), fimAno())).containsExactlyInAnyOrder(rui, eva);
        assertThat(ids(estudantes.listarFiltrados(curso, false, false, false, true, null, PAGINA, coordenacao))).containsExactly(rui);
    }

    @Test
    void estagiosPorEmpresaEADecorrer() {
        long x = empresa("X");
        long y = empresa("Y");
        long prep = estagioEm(x, estudante(curso, true, true), "EM_PREPARACAO", "2026-10-01T10:00:00Z");
        long curso1 = estagioEm(x, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(x, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        estagioEm(y, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, null, null, null, null, false, null, null, x, true);
        assertThat(estagios.listar(coordenacao, f, PAGINA).getContent().stream().map(e -> e.id()).toList()).containsExactlyInAnyOrder(prep, curso1);
        var soEmpresa = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, null, null, null, null, false, null, null, x, false);
        assertThat(estagios.listar(coordenacao, soEmpresa, PAGINA).getTotalElements()).isEqualTo(3);
    }
}
