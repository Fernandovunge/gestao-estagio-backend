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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    @Autowired private com.insutec.gestao_estagios.painel.service.PainelCoordenacaoService painel;
    @Autowired private com.insutec.gestao_estagios.estatisticas.service.EstatisticasService estatisticas;
    @Autowired private com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService empresasCoord;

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
    // ── Tarefa 4 (painel E4): os números novos são iguais às listas que abrem ──

    private static final LocalDate DE = LocalDate.of(2026, 9, 1);
    private static final LocalDate ATE = LocalDate.of(2027, 7, 31);

    private com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse painelAgora() {
        return painel.resumo(coordenacao);
    }

    private long totalEstagios(Long empresaId, Long orientadorId, String estado, boolean semInterrompidos, boolean aDecorrer, boolean comDatas) {
        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(
                estado == null ? null : com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.valueOf(estado),
                false, false, false, null, null, orientadorId, null, semInterrompidos,
                comDatas ? DE : null, comDatas ? ATE : null, empresaId, aDecorrer);
        return estagios.listar(coordenacao, f, PAGINA).getTotalElements();
    }

    private long orientador(String nome, String departamento) {
        long u = usuario(true);
        jdbc.update("update usuario set nome_completo = ? where id = ?", nome, u);
        jdbc.update("insert into orientador (usuario_id, departamento) values (?, ?)", u, departamento);
        return u;
    }

    private void comOrientador(long estagio, long orientador) {
        jdbc.update("update estagio set orientador_id = ? where id = ?", orientador, estagio);
    }

    private void avaliacao(long estagio, String estado, double nota, String resultado) {
        jdbc.update("insert into avaliacao (estagio_id, estado, nota_final, resultado, criada_em) values (?, ?, ?, ?, now())",
                estagio, estado, nota, resultado);
    }

    @Test
    void resumo_comEstagioEConcluidos_igualAsListas() {
        anoAtivo();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-02T10:00:00Z");
        estagioEm(e, estudante(outroCurso, true, true), "CONCLUIDO", "2025-10-02T10:00:00Z");
        estudante(curso, true, false);

        var r = painelAgora().resumo();

        assertThat(r.comEstagio()).isEqualTo(estudantes.listarFiltrados(null, false, false, true, false, null, PAGINA, coordenacao).getTotalElements());
        assertThat(r.estudantes()).isEqualTo(r.comEstagio()
                + estudantes.listarFiltrados(null, false, false, false, true, null, PAGINA, coordenacao).getTotalElements());
        assertThat(r.concluidos()).isEqualTo(totalEstagios(null, null, "CONCLUIDO", false, false, true)).isEqualTo(1);
        assertThat(r.frase()).isNotBlank();
    }

    @Test
    void colocacaoPorCurso_igualAListaDoCurso() {
        anoAtivo();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estudante(curso, true, true);
        estudante(outroCurso, true, true);

        var cursos = painelAgora().colocacaoPorCurso();

        assertThat(cursos).extracting(c -> c.cursoId()).contains(curso, outroCurso);
        for (var c : cursos) {
            assertThat(c.comEstagio()).isEqualTo(estudantes.listarFiltrados(c.cursoId(), false, false, true, false, null, PAGINA, coordenacao).getTotalElements());
            assertThat(c.estudantes()).isEqualTo(estudantes.listarFiltrados(c.cursoId(), true, false, null, PAGINA, coordenacao).getTotalElements());
        }
        var informatica = cursos.stream().filter(c -> c.cursoId().equals(curso)).findFirst().orElseThrow();
        assertThat(informatica.taxa()).isEqualTo(50.0);
    }

    @Test
    void estudantesPorEmpresa_top5EOutras() {
        anoAtivo();
        String[] nomes = {"Alfa", "Beta", "Gama", "Delta", "Épsilon", "Zeta", "Eta"};
        int[] quantos = {4, 3, 3, 2, 2, 1, 1};
        for (int k = 0; k < nomes.length; k++) {
            long emp = empresa(nomes[k]);
            for (int j = 0; j < quantos[k]; j++) {
                estagioEm(emp, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
            }
        }
        long alfa = jdbc.queryForObject("select id from empresa where nome = 'Alfa'", Long.class);
        estagioEm(alfa, estudante(curso, true, true), "INTERROMPIDO", "2026-10-01T10:00:00Z");

        var p = painelAgora();

        assertThat(p.estudantesPorEmpresa()).extracting(x -> x.nome()).containsExactly("Alfa", "Beta", "Gama", "Delta", "Épsilon");
        assertThat(p.estudantesPorEmpresa()).extracting(x -> x.estudantes()).containsExactly(4L, 3L, 3L, 2L, 2L);
        assertThat(p.outrasEmpresas()).isEqualTo(2);
        assertThat(p.outrosEstudantes()).isEqualTo(2);
        for (var x : p.estudantesPorEmpresa()) {
            assertThat(x.estudantes()).isEqualTo(totalEstagios(x.empresaId(), null, null, true, false, true));
            assertThat(x.externa()).isFalse();
        }
    }

    @Test
    void orientadores_top5ComDepartamentoELimite() {
        anoAtivo();
        jdbc.update("update instituicao set limite_estagiarios_orientador = 8 where id = ?", inst);
        long e = empresa("Kianda");
        long ori = orientador("Prof. Ana", null);
        long outro = orientador("Prof. Rui", "Informática");
        comOrientador(estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z"), ori);
        comOrientador(estagioEm(e, estudante(curso, true, true), "EM_PREPARACAO", "2026-10-01T10:00:00Z"), ori);
        comOrientador(estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z"), ori);
        comOrientador(estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z"), outro);
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var p = painelAgora();
        var o = p.orientadores();

        assertThat(o.limite()).isEqualTo(8);
        assertThat(o.semOrientador()).isEqualTo(p.pendentes().estagiosSemOrientador());
        var ana = o.top().stream().filter(x -> x.orientadorId() == ori).findFirst().orElseThrow();
        assertThat(ana.estagiarios()).isEqualTo(2).isEqualTo(totalEstagios(null, ori, null, false, true, false));
        assertThat(ana.departamento()).isNull();
        var rui = o.top().stream().filter(x -> x.orientadorId() == outro).findFirst().orElseThrow();
        assertThat(rui.departamento()).isEqualTo("Informática");
        assertThat(o.top().indexOf(ana)).isLessThan(o.top().indexOf(rui));
        assertThat(o.top()).hasSizeLessThanOrEqualTo(5);
        assertThat(p.cabecalho().orientadores()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void melhorDesempenho_soComAvaliacaoFechada() {
        anoAtivo();
        long boa = empresa("Boa");
        long semNota = empresa("Sem nota");
        long est = estagioEm(boa, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(est, "FECHADA", 16, "APROVADO");
        long aberta = estagioEm(semNota, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(aberta, "EM_CURSO", 12, null);

        var melhor = painelAgora().melhorDesempenho();

        assertThat(melhor).extracting(x -> x.nome()).containsExactly("Boa");
        assertThat(melhor.get(0).notaMedia()).isEqualTo(16.0);
        assertThat(melhor.get(0).concluidos()).isEqualTo(totalEstagios(boa, null, "CONCLUIDO", false, false, true));
    }

    @Test
    void comparacao_anoAnterior() {
        anoAtivo();
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2025/2026', date '2025-09-01', date '2026-07-31', false)", inst);
        LocalDate hoje = LocalDate.now(LUANDA);
        String antes = hoje.minusYears(1).minusDays(3).atStartOfDay(LUANDA).toInstant().toString();
        String depois = hoje.minusYears(1).plusDays(3).atStartOfDay(LUANDA).toInstant().toString();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", antes);
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", antes);
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", depois);
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var r = painelAgora().resumo();

        assertThat(r.anoAnterior()).isEqualTo("2025/2026");
        assertThat(r.diferencaAnoAnterior()).isEqualTo(r.comEstagio() - 2);
    }

    @Test
    void comparacao_contaTambemQuemJaTemAContaDesativada() {
        anoAtivo();
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2025/2026', date '2025-09-01', date '2026-07-31', false)", inst);
        String antes = LocalDate.now(LUANDA).minusYears(1).minusDays(3).atStartOfDay(LUANDA).toInstant().toString();
        long e = empresa("Kianda");
        // O ano passado: 3 com estágio na mesma data, 2 deles já sem conta ativa (terminaram o curso).
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", antes);
        estagioEm(e, estudante(curso, false, true), "CONCLUIDO", antes);
        estagioEm(e, estudante(curso, false, true), "CONCLUIDO", antes);
        // Este ano: 1 ativo e 1 já desativado, contados da mesma maneira dos dois lados.
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, false, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var r = painelAgora().resumo();

        assertThat(r.diferencaAnoAnterior()).isEqualTo((r.comEstagio() + 1) - 3);
    }

    @Test
    void semAnoAtivo_naoFalha() {
        jdbc.update("update ano_letivo set ativo = false");

        var p = painelAgora();

        assertThat(p.resumo()).isNull();
        assertThat(p.prazo()).isNull();
        assertThat(p.colocacaoPorCurso()).isEmpty();
        assertThat(p.estudantesPorEmpresa()).isEmpty();
        assertThat(p.melhorDesempenho()).isEmpty();
        assertThat(p.orientadores()).isNotNull();
    }

    // ── Tarefa 5 (painel E4): tabela de estágios por empresa ──

    private List<com.insutec.gestao_estagios.painel.dto.EmpresaPainelResponse> tabela(String termo, int size) {
        return painel.empresas(termo, null, PageRequest.of(0, size), coordenacao).getContent();
    }

    @Test
    void empresasDoPainel_numerosIguaisAsListas() {
        anoAtivo();
        long x = empresa("Xis");
        long y = empresa("Ypsilon");
        estagioEm(x, estudante(curso, true, true), "EM_PREPARACAO", "2026-10-01T10:00:00Z");
        estagioEm(x, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(x, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        estagioEm(x, estudante(curso, true, true), "INTERROMPIDO", "2026-10-01T10:00:00Z");
        estagioEm(x, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");
        estagioEm(y, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var linhas = tabela("", 50);

        assertThat(linhas).extracting(l -> l.nome()).containsExactly("Xis", "Ypsilon");
        for (var l : linhas) {
            assertThat(l.estagios()).isEqualTo(totalEstagios(l.empresaId(), null, null, false, false, true));
            assertThat(l.aDecorrer()).isEqualTo(totalEstagios(l.empresaId(), null, null, false, true, true));
            assertThat(l.concluidos()).isEqualTo(totalEstagios(l.empresaId(), null, "CONCLUIDO", false, false, true));
            assertThat(l.interrompidos()).isEqualTo(totalEstagios(l.empresaId(), null, "INTERROMPIDO", false, false, true));
        }
        assertThat(linhas.get(0).estagios()).isEqualTo(4);
        assertThat(linhas.get(0).aDecorrer()).isEqualTo(2);
    }

    @Test
    void empresasDoPainel_faixasEAprovados() {
        anoAtivo();
        long x = empresa("Xis");
        double[] notas = {8.5, 12, 15, 18};
        for (double n : notas) {
            long est = estagioEm(x, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
            avaliacao(est, "FECHADA", n, n >= 10 ? "APROVADO" : "REPROVADO");
        }

        var l = tabela("", 50).get(0);

        assertThat(l.faixas()).containsExactly(1L, 1L, 1L, 1L);
        assertThat(l.aprovados()).isEqualTo(75.0);
        assertThat(l.notaMedia()).isEqualTo(13.4);
    }

    @Test
    void empresasDoPainel_semAvaliacao_nulos() {
        anoAtivo();
        long x = empresa("Xis");
        long est = estagioEm(x, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(est, "EM_CURSO", 14, null);

        var l = tabela("", 50).get(0);

        assertThat(l.notaMedia()).isNull();
        assertThat(l.aprovados()).isNull();
        assertThat(l.faixas()).containsExactly(0L, 0L, 0L, 0L);
    }

    @Test
    void empresasDoPainel_termoEPaginas() {
        anoAtivo();
        estagioEm(empresa("Kianda"), estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(empresa("Unitel"), estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        assertThat(tabela("KIA", 50)).extracting(l -> l.nome()).containsExactly("Kianda");
        var pagina = painel.empresas(null, null, PageRequest.of(0, 1), coordenacao);
        assertThat(pagina.getContent()).hasSize(1);
        assertThat(pagina.getTotalElements()).isEqualTo(2);
    }

    // ── Percurso dos estudantes: cada parte da barra é igual à lista que abre ──

    private long estudantesDaSituacao(boolean semCandidatura, boolean aCandidatar) {
        return estudantes.listarFiltrados(null, false, false, false, false, semCandidatura, aCandidatar, null, PAGINA, coordenacao)
                .getTotalElements();
    }

    private List<Long> estagiosDoPasso(String estado, String avaliacao) {
        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(
                com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.valueOf(estado), false, false, false, null, null, null,
                null, false, DE, ATE, null, false, avaliacao, true);
        return estagios.listar(coordenacao, f, PAGINA).getContent().stream().map(x -> x.id()).toList();
    }

    @Test
    void percurso_cadaParteIgualASuaLista() {
        anoAtivo();
        long e = empresa("Kianda");
        estudante(curso, true, true);                                                   // sem candidatura
        candidatura(estudante(curso, true, true), "SUBMETIDA", "2026-10-01T10:00:00Z");   // a candidatar-se
        candidatura(estudante(curso, true, true), "REPROVADA", "2026-10-01T10:00:00Z");   // fechada: sem candidatura
        estagioEm(e, estudante(curso, true, true), "EM_PREPARACAO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(outroCurso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        long avaliado = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(avaliado, "FECHADA", 15, "APROVADO");
        long aberta = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(aberta, "EM_CURSO", 12, null);                                          // ainda sem nota fechada

        var r = painelAgora();
        var p = r.percurso();

        assertThat(p.semCandidatura()).isEqualTo(2).isEqualTo(estudantesDaSituacao(true, false));
        assertThat(p.aCandidatar()).isEqualTo(1).isEqualTo(estudantesDaSituacao(false, true));
        assertThat(p.emPreparacao()).isEqualTo(1).isEqualTo(estagiosDoPasso("EM_PREPARACAO", null).size());
        assertThat(p.aDecorrer()).isEqualTo(1).isEqualTo(estagiosDoPasso("EM_CURSO", null).size());
        assertThat(p.concluidosSemNota()).isEqualTo(2).isEqualTo(estagiosDoPasso("CONCLUIDO", "pendente").size());
        assertThat(p.avaliados()).isEqualTo(1).isEqualTo(estagiosDoPasso("CONCLUIDO", "fechada").size());
        assertThat(p.semCandidatura() + p.aCandidatar() + p.emPreparacao() + p.aDecorrer() + p.concluidosSemNota() + p.avaliados())
                .isEqualTo(r.resumo().estudantes());
    }

    @Test
    void percurso_contaDesativadaOuSemCurso_naoContaNemNaLista() {
        // Um estudante só tem um estágio não interrompido (uk_estagio_ativo_estudante); o que o filtro "ultimo"
        // acrescenta à lista é o mesmo universo da barra: contas ativas com curso.
        anoAtivo();
        long e = empresa("Kianda");
        long ativo = estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, false, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        long semCurso = estudante(curso, true, true);
        jdbc.update("update estudante set curso_id = null where usuario_id = ?", semCurso);
        estagioEm(e, semCurso, "EM_CURSO", "2026-10-01T10:00:00Z");

        assertThat(painelAgora().percurso().aDecorrer()).isEqualTo(1);
        assertThat(estagiosDoPasso("EM_CURSO", null)).containsExactly(ativo);
    }

    @Test
    void percurso_soInterrompido_contaComoSemEstagio() {
        anoAtivo();
        long e = empresa("Kianda");
        long ana = estudante(curso, true, true);
        estagioEm(e, ana, "INTERROMPIDO", "2026-10-01T10:00:00Z");
        long bia = estudante(curso, true, true);
        estagioEm(e, bia, "INTERROMPIDO", "2026-10-01T10:00:00Z");
        candidatura(bia, "EM_ENTREVISTA", "2026-11-01T10:00:00Z");

        var p = painelAgora().percurso();

        assertThat(p.semCandidatura()).isEqualTo(1);
        assertThat(p.aCandidatar()).isEqualTo(1);
        assertThat(p.emPreparacao() + p.aDecorrer() + p.concluidosSemNota() + p.avaliados()).isZero();
        assertThat(ids(estudantes.listarFiltrados(null, false, false, false, false, true, false, null, PAGINA, coordenacao))).containsExactly(ana);
        assertThat(ids(estudantes.listarFiltrados(null, false, false, false, false, false, true, null, PAGINA, coordenacao))).containsExactly(bia);
    }

    @Test
    void percurso_semAnoAtivo_nulo() {
        jdbc.update("update ano_letivo set ativo = false");
        assertThat(painelAgora().percurso()).isNull();
        assertThat(estudantesDaSituacao(true, false)).isZero();
    }

    @Test
    void depoisDasCandidaturas_oPrazoSaoAsNotasComOsQueEsperamNota() {
        anoAtivo();
        jdbc.update("delete from etapa_ano_letivo");
        jdbc.update("update ano_letivo set notas_fechadas_ate = fim where ativo");
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");

        var r = painelAgora();

        assertThat(r.prazo().tipo()).isEqualTo("NOTAS_FECHADAS");
        assertThat(r.prazo().numero()).isEqualTo(r.percurso().concluidosSemNota()).isEqualTo(1L);
    }

    @Test
    void percurso_estagioCriadoAntesDoAnoAindaACorrer_contaNoAno() {
        anoAtivo();
        long e = empresa("Kianda");
        long ana = estudante(curso, true, true);
        long est = estagioEm(e, ana, "EM_CURSO", "2026-08-20T10:00:00Z");   // confirmado antes de 1 set.

        var r = painelAgora();

        assertThat(r.percurso().aDecorrer()).isEqualTo(1);
        assertThat(r.percurso().semCandidatura()).isZero();
        assertThat(r.resumo().comEstagio()).isEqualTo(1);
        assertThat(estagiosDoPasso("EM_CURSO", null)).containsExactly(est);
        assertThat(ids(estudantes.listarFiltrados(null, false, false, true, false, null, PAGINA, coordenacao))).containsExactly(ana);
        assertThat(estudantesDaSituacao(true, false)).isZero();
    }

    @Test
    void percurso_concluidoEmAnoAnterior_saiDoPainelDoAno() {
        anoAtivo();
        long e = empresa("Kianda");
        long antigo = estudante(curso, true, true);
        estagioEm(e, antigo, "CONCLUIDO", "2025-10-01T10:00:00Z");
        long novo = estudante(curso, true, true);

        var r = painelAgora();

        assertThat(r.percurso().semCandidatura()).isEqualTo(1);
        assertThat(r.percurso().concluidosSemNota() + r.percurso().avaliados()).isZero();
        assertThat(r.resumo().estudantes()).isEqualTo(1);
        assertThat(ids(estudantes.listarFiltrados(null, false, false, false, true, null, PAGINA, coordenacao))).containsExactly(novo);
        assertThat(ids(estudantes.listarFiltrados(null, false, false, false, false, true, false, null, PAGINA, coordenacao))).containsExactly(novo);
        assertThat(estagiosDoPasso("CONCLUIDO", "pendente")).isEmpty();
    }

    @Test
    void colocacaoPorCurso_osEstudantesDoCursoSaoAListaDoAno() {
        anoAtivo();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");   // de um ano anterior: sai
        long com = estudante(curso, true, true);
        estagioEm(e, com, "EM_CURSO", "2026-10-01T10:00:00Z");
        long sem = estudante(curso, true, true);
        estudante(curso, false, true);                                                    // conta desativada

        var c = painelAgora().colocacaoPorCurso().stream().filter(x -> x.cursoId() == curso).findFirst().orElseThrow();
        var lista = estudantes.listarFiltrados(curso, false, false, false, false, false, false, true, null, PAGINA, coordenacao);

        assertThat(c.estudantes()).isEqualTo(2).isEqualTo(lista.getTotalElements());
        assertThat(ids(lista)).containsExactlyInAnyOrder(com, sem);
    }

    // ── Listas com cartões: a lista de estágios com o ano letivo e as contagens dos cartões ──

    private long anoAtivoId() {
        return jdbc.queryForObject("select id from ano_letivo where instituicao_id = ? and ativo", Long.class, inst);
    }

    private com.insutec.gestao_estagios.estagios.dto.FiltroEstagios doAno(Long anoId, String estado, String avaliacao) {
        return new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(
                estado == null ? null : com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.valueOf(estado),
                false, false, false, null, null, null, null, false, null, null, null, false, avaliacao, false, anoId);
    }

    private List<Long> idsEstagios(com.insutec.gestao_estagios.estagios.dto.FiltroEstagios f) {
        return estagios.listar(coordenacao, f, PAGINA).getContent().stream().map(x -> x.id()).toList();
    }

    @Test
    void cartoesEstagios_cadaContagemIgualALista() {
        anoAtivo();
        long ano = anoAtivoId();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "EM_PREPARACAO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-02T10:00:00Z");
        long pend = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        long aval = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(aval, "FECHADA", 15, "APROVADO");
        estagioEm(e, estudante(curso, true, true), "INTERROMPIDO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");   // de um ano anterior

        var c = estagios.contagens(coordenacao, doAno(ano, null, null));

        assertThat(c.emPreparacao()).isEqualTo(1).isEqualTo(idsEstagios(doAno(ano, "EM_PREPARACAO", null)).size());
        assertThat(c.aDecorrer()).isEqualTo(2).isEqualTo(idsEstagios(doAno(ano, "EM_CURSO", null)).size());
        assertThat(c.aEsperaDaNota()).isEqualTo(1);
        assertThat(idsEstagios(doAno(ano, "CONCLUIDO", "pendente"))).containsExactly(pend);
        assertThat(c.avaliados()).isEqualTo(1);
        assertThat(idsEstagios(doAno(ano, "CONCLUIDO", "fechada"))).containsExactly(aval);
        assertThat(c.interrompidos()).isEqualTo(1).isEqualTo(idsEstagios(doAno(ano, "INTERROMPIDO", null)).size());
    }

    @Test
    void anoLetivo_ativoIncluiOEmCursoCriadoAntes_passadoSoPelaCriacao() {
        anoAtivo();
        long ativo = anoAtivoId();
        long passado = jdbc.queryForObject("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2025/2026', date '2025-09-01', date '2026-07-31', false) returning id", Long.class, inst);
        long e = empresa("Kianda");
        long antigoACorrer = estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2024-10-01T10:00:00Z");
        long doPassado = estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2025-10-01T10:00:00Z");
        long concluidoAntes = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");
        long novo = estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        assertThat(idsEstagios(doAno(ativo, null, null))).containsExactlyInAnyOrder(antigoACorrer, doPassado, novo);
        assertThat(idsEstagios(doAno(passado, null, null))).containsExactlyInAnyOrder(doPassado, concluidoAntes);
        assertThat(idsEstagios(doAno(null, null, null))).hasSize(4);
        assertThat(estagios.contagens(coordenacao, doAno(passado, null, null)).aDecorrer()).isEqualTo(1);
    }

    @Test
    void cartoesEstagios_comAsLigacoesDoPainel_ultimoEDatas() {
        anoAtivo();
        long e = empresa("Kianda");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-08-20T10:00:00Z");
        estagioEm(e, estudante(curso, false, true), "EM_CURSO", "2026-10-01T10:00:00Z");   // conta desativada
        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, null, null, null,
                null, false, DE, ATE, null, false, null, true, null);

        assertThat(estagios.contagens(coordenacao, f).aDecorrer()).isEqualTo(painelAgora().percurso().aDecorrer()).isEqualTo(1);
    }

    @Test
    void notaFinal_naLista_soComAvaliacaoFechada() {
        anoAtivo();
        long e = empresa("Kianda");
        long aval = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(aval, "FECHADA", 15.5, "APROVADO");
        long aberta = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(aberta, "EM_CURSO", 12, null);

        var porId = estagios.listar(coordenacao, doAno(null, null, null), PAGINA).getContent().stream()
                .collect(java.util.stream.Collectors.toMap(x -> x.id(), x -> java.util.Optional.ofNullable(x.notaFinal())));
        assertThat(porId.get(aval)).contains(15.5);
        assertThat(porId.get(aberta)).isEmpty();
    }

    // ── Listas com cartões: candidaturas com pesquisa, empresa, ano letivo e contagens ──

    private FiltroCandidaturas candidaturasDoAno(List<EstadoCandidatura> estados, String termo, Long empresaId, Long anoId) {
        return new FiltroCandidaturas(estados, null, null, null, null, null, termo, empresaId, anoId);
    }

    @Test
    void cartoesCandidaturas_cadaContagemIgualALista() {
        anoAtivo();
        long ano = anoAtivoId();
        candidatura(estudante(curso, true, true), "SUBMETIDA", "2026-10-01T10:00:00Z");
        candidatura(estudante(curso, true, true), "EM_ENTREVISTA", "2026-10-02T10:00:00Z");
        candidatura(estudante(curso, true, true), "CONFIRMADA", "2026-10-03T10:00:00Z");
        candidatura(estudante(curso, true, true), "REPROVADA", "2026-10-04T10:00:00Z");
        candidatura(estudante(curso, true, true), "EXPIRADA", "2026-10-05T10:00:00Z");
        candidatura(estudante(curso, true, true), "SUBMETIDA", "2025-10-01T10:00:00Z");   // de outro ano

        var c = candidaturas.contagens(candidaturasDoAno(null, null, null, ano), coordenacao);

        assertThat(c.emAberto()).isEqualTo(2).isEqualTo(lista(candidaturasDoAno(
                List.of(EstadoCandidatura.SUBMETIDA, EstadoCandidatura.EM_ENTREVISTA, EstadoCandidatura.APROVADA), null, null, ano)).size());
        assertThat(c.confirmadas()).isEqualTo(1).isEqualTo(lista(candidaturasDoAno(List.of(EstadoCandidatura.CONFIRMADA), null, null, ano)).size());
        assertThat(c.terminadas()).isEqualTo(2).isEqualTo(lista(candidaturasDoAno(
                ConsultaCandidaturaService.TERMINADAS, null, null, ano)).size());
        assertThat(lista(candidaturasDoAno(null, null, null, null))).hasSize(6);
        assertThat(candidaturas.contagens(candidaturasDoAno(null, null, null, null), coordenacao).emAberto()).isEqualTo(3);
    }

    @Test
    void candidaturas_termoProcuraEstudanteEVaga_eEmpresaFiltra() {
        anoAtivo();
        long ana = estudante(curso, true, true);
        jdbc.update("update usuario set nome_completo = 'Ana Kiala' where id = ?", ana);
        long c1 = candidatura(ana, "SUBMETIDA", "2026-10-01T10:00:00Z");
        long c2 = candidatura(estudante(curso, true, true), "SUBMETIDA", "2026-10-01T10:00:00Z");
        jdbc.update("update vaga set titulo = 'Estágio de Redes' where id = (select vaga_id from candidatura where id = ?)", c2);
        long empresaDaC2 = jdbc.queryForObject("select v.empresa_id from candidatura c join vaga v on v.id = c.vaga_id where c.id = ?", Long.class, c2);

        assertThat(lista(candidaturasDoAno(null, "kiala", null, null))).containsExactly(c1);
        assertThat(lista(candidaturasDoAno(null, "REDES", null, null))).containsExactly(c2);
        assertThat(lista(candidaturasDoAno(null, null, empresaDaC2, null))).containsExactly(c2);
    }

    // ── Listas com cartões: empresas da coordenação com os números do ano e as contagens ──

    private com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService.Filtro filtroEmpresas(
            String termo, String estado, boolean comEstagiarios) {
        return new com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService.Filtro(termo,
                estado == null ? null : com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.valueOf(estado), comEstagiarios);
    }

    private List<Long> idsEmpresas(com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService.Filtro f) {
        return empresasCoord.listar(f, PAGINA, coordenacao).getContent().stream().map(x -> x.empresa().id()).toList();
    }

    @Test
    void cartoesEmpresas_cadaContagemIgualALista_eCombinados() {
        anoAtivo();
        long comEst = empresa("Alfa Lda");
        long semEst = empresa("Beta Lda");
        long pendente = empresa("Gama Lda");
        jdbc.update("update empresa set estado_aprovacao = 'PENDENTE' where id = ?", pendente);
        estagioEm(comEst, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");
        estagioEm(pendente, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var todas = empresasCoord.contagens(filtroEmpresas("lda", null, false), coordenacao);
        assertThat(todas.aprovadas()).isEqualTo(2).isEqualTo(idsEmpresas(filtroEmpresas("lda", "APROVADA", false)).size());
        assertThat(todas.porAprovar()).isEqualTo(1).isEqualTo(idsEmpresas(filtroEmpresas("lda", "PENDENTE", false)).size());
        assertThat(todas.comEstagiarios()).isEqualTo(2).isEqualTo(idsEmpresas(filtroEmpresas("lda", null, true)).size());

        // Combinados: «Aprovadas» com «Com estagiários» marcados — cada cartão conta sem o seu próprio filtro.
        var combinados = empresasCoord.contagens(filtroEmpresas("lda", "APROVADA", true), coordenacao);
        assertThat(combinados.aprovadas()).isEqualTo(1).isEqualTo(idsEmpresas(filtroEmpresas("lda", "APROVADA", true)).size());
        assertThat(combinados.comEstagiarios()).isEqualTo(1);
        assertThat(idsEmpresas(filtroEmpresas("lda", "APROVADA", true))).containsExactly(comEst);
        assertThat(idsEmpresas(filtroEmpresas("lda", "APROVADA", false))).containsExactly(comEst, semEst);
    }

    @Test
    void empresasCoord_numerosDoAnoIguaisAListaDeEstagios() {
        anoAtivo();
        long ano = anoAtivoId();
        long e = empresa("Kianda Tech");
        estagioEm(e, estudante(curso, true, true), "EM_CURSO", "2026-08-20T10:00:00Z");      // criado antes, a decorrer
        long concl = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
        avaliacao(concl, "FECHADA", 16, "APROVADO");
        estagioEm(e, estudante(curso, true, true), "INTERROMPIDO", "2026-10-01T10:00:00Z");
        estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");     // ano anterior

        var linha = empresasCoord.listar(filtroEmpresas("kianda", null, false), PAGINA, coordenacao).getContent().get(0);
        var doAno = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, null, null, null,
                null, false, null, null, e, false, null, false, ano);

        assertThat(linha.estagiariosAno()).isEqualTo(3).isEqualTo(estagios.listar(coordenacao, doAno, PAGINA).getTotalElements());
        assertThat(linha.aDecorrer()).isEqualTo(1);
        assertThat(linha.concluidos()).isEqualTo(1).isEqualTo(estagios.listar(coordenacao,
                doAno.comCartao(com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO, null), PAGINA).getTotalElements());
        assertThat(linha.notaMedia()).isEqualTo(16.0);
    }

    @Test
    void empresasCoord_termoNomeOuNif_semAnoAtivo() {
        long e = empresa("Delta Serviços");
        String nif = jdbc.queryForObject("select nif from empresa where id = ?", String.class, e);
        jdbc.update("update ano_letivo set ativo = false");

        assertThat(idsEmpresas(filtroEmpresas("delta", null, false))).containsExactly(e);
        assertThat(idsEmpresas(filtroEmpresas(nif, null, false))).containsExactly(e);
        // Sem ano ativo não há «este ano»: o cartão conta 0 e a lista com ele vem vazia.
        assertThat(empresasCoord.listar(filtroEmpresas("delta", null, true), PAGINA, coordenacao).getContent()).isEmpty();
        assertThat(empresasCoord.contagens(filtroEmpresas("delta", null, false), coordenacao).comEstagiarios()).isZero();
        assertThat(empresasCoord.listar(filtroEmpresas("delta", null, false), PAGINA, coordenacao).getContent().get(0).estagiariosAno()).isZero();
    }

    @Test
    void empresasCoord_nomesParaOFiltro_todasPorNome_semLimiteDe50() {
        for (int k = 0; k < 55; k++) {
            empresa(String.format("Empresa %02d", k));
        }
        long externa = empresa("Zeta Externa");
        jdbc.update("update empresa set estado_aprovacao = 'EXTERNA' where id = ?", externa);

        var nomes = empresasCoord.nomes();

        assertThat(nomes.size()).isGreaterThanOrEqualTo(56);
        assertThat(nomes).extracting(com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService.Nome::id).contains(externa);
        assertThat(nomes.get(0).nome().compareToIgnoreCase(nomes.get(1).nome())).isLessThanOrEqualTo(0);
    }

    // ── Pontos pequenos das listas ──

    @org.springframework.beans.factory.annotation.Autowired
    private com.insutec.gestao_estagios.estagios.controller.EstagioController estagioController;
    @org.springframework.beans.factory.annotation.Autowired
    private com.insutec.gestao_estagios.candidaturas.controller.CandidaturaController candidaturaController;
    @org.springframework.beans.factory.annotation.Autowired
    private com.insutec.gestao_estagios.empresas.controller.EmpresasCoordenacaoController empresasCoordController;

    @Test
    void comEstagiarios_naoContaEmpresaSoComEstagioInterrompido() {
        anoAtivo();
        long so = empresa("Ómega Lda");
        estagioEm(so, estudante(curso, true, true), "INTERROMPIDO", "2026-10-01T10:00:00Z");
        long com = empresa("Ómega Dois Lda");
        estagioEm(com, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        assertThat(idsEmpresas(filtroEmpresas("ómega", null, true))).containsExactly(com);
        assertThat(empresasCoord.contagens(filtroEmpresas("ómega", null, false), coordenacao).comEstagiarios()).isEqualTo(1);
    }

    @Test
    void pesquisa_percentagemESublinhadoSaoLetras() {
        anoAtivo();
        long a = empresa("Alfa_1");
        empresa("AlfaX1");
        assertThat(idsEmpresas(filtroEmpresas("a_1", null, false))).containsExactly(a);
        assertThat(idsEmpresas(filtroEmpresas("%", null, false))).isEmpty();
        long ana = estudante(curso, true, true);
        jdbc.update("update usuario set nome_completo = 'Ana 100% Kiala' where id = ?", ana);
        long c = candidatura(ana, "SUBMETIDA", "2026-10-01T10:00:00Z");
        candidatura(estudante(curso, true, true), "SUBMETIDA", "2026-10-01T10:00:00Z");
        assertThat(lista(candidaturasDoAno(null, "100%", null, null))).containsExactly(c);
        assertThat(lista(candidaturasDoAno(null, "_", null, null))).isEmpty();
        long e = empresa("Kianda");
        long s = estagioEm(e, ana, "EM_CURSO", "2026-10-01T10:00:00Z");
        var f = new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, "100%", null, null);
        assertThat(idsEstagios(f)).containsExactly(s);
        assertThat(idsEstagios(new com.insutec.gestao_estagios.estagios.dto.FiltroEstagios(null, false, false, false, "_", null, null))).isEmpty();
    }

    @Test
    void anoLetivoDeOutraInstituicao_404() {
        long outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra', 'OUT') returning id", Long.class);
        long anoDeOutra = jdbc.queryForObject("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', date '2026-09-01', date '2027-07-31', true) returning id", Long.class, outra);

        assertThatThrownBy(() -> estagios.listar(coordenacao, doAno(anoDeOutra, null, null), PAGINA))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> candidaturas.daInstituicao(candidaturasDoAno(null, null, null, anoDeOutra), PAGINA, coordenacao))
                .isInstanceOf(com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException.class);
    }

    @Test
    void contagens_soParaACoordenacaoEOAdmin() {
        for (String papel : new String[] {"ORIENTADOR", "EMPRESA", "ESTUDANTE", "SUPERVISOR"}) {
            var auth = Fabrica.autenticacao(999, papel);
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
            try {
                assertThatThrownBy(() -> estagioController.contagens(false, false, false, null, null, null, null, false, null, null, null, false, false, null, auth))
                        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
                assertThatThrownBy(() -> candidaturaController.contagens(null, null, null, null, null, null, auth))
                        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
                assertThatThrownBy(() -> empresasCoordController.contagens(null, null, false, auth))
                        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
                assertThatThrownBy(() -> empresasCoordController.nomes())
                        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
            } finally {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
            }
        }
    }

    // ── Estatísticas do ano: as empresas e o melhor desempenho do ano escolhido ──

    @Test
    void estatisticas_empresasEMelhorDesempenhoDoAnoEscolhido() {
        anoAtivo();
        long passado = jdbc.queryForObject("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2025/2026', date '2025-09-01', date '2026-07-31', false) returning id", Long.class, inst);
        long kianda = empresa("Kianda");
        long inami = empresa("Inami");
        long antigo = estagioEm(kianda, estudante(curso, true, true), "CONCLUIDO", "2025-10-01T10:00:00Z");
        avaliacao(antigo, "FECHADA", 17, "APROVADO");
        estagioEm(inami, estudante(curso, true, true), "EM_CURSO", "2026-10-01T10:00:00Z");

        var doPassado = estatisticas.doAno(passado, coordenacao);
        assertThat(doPassado.estudantesPorEmpresa()).extracting(x -> x.empresaId()).containsExactly(kianda);
        assertThat(doPassado.melhorDesempenho()).extracting(x -> x.empresaId()).containsExactly(kianda);
        assertThat(doPassado.outrasEmpresas()).isZero();
        assertThat(painel.empresas(null, passado, PageRequest.of(0, 10), coordenacao).getContent())
                .extracting(x -> x.empresaId()).containsExactly(kianda);

        var doAtivo = estatisticas.doAno(null, coordenacao);
        assertThat(doAtivo.estudantesPorEmpresa()).extracting(x -> x.empresaId()).containsExactly(inami);
        assertThat(painel.empresas(null, null, PageRequest.of(0, 10), coordenacao).getContent())
                .extracting(x -> x.empresaId()).containsExactly(inami);
    }

    @Test
    void estatisticas_notasNasQuatroFaixasDaTabelaDasEmpresas() {
        anoAtivo();
        long e = empresa("Kianda");
        for (double nota : new double[] {9.9, 10, 13.9, 14, 16.9, 17, 20}) {
            long s = estagioEm(e, estudante(curso, true, true), "CONCLUIDO", "2026-10-01T10:00:00Z");
            avaliacao(s, "FECHADA", nota, nota >= 10 ? "APROVADO" : "REPROVADO");
        }
        assertThat(estatisticas.doAno(null, coordenacao).notas().faixas()).containsExactly(1L, 2L, 2L, 2L);
    }
}
