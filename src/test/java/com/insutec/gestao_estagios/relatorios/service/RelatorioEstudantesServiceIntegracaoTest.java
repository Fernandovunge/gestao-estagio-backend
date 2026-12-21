package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.service.AcompanhamentoService;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.CursoEstudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Estudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Resultado;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Situacao;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha=",
        "spring.datasource.hikari.connection-init-sql=SET TIME ZONE 'UTC'"})
class RelatorioEstudantesServiceIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_relatorios_estudantes";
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

    @Autowired private RelatorioEstudantesService estudantes;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private AcompanhamentoService acompanhamento;

    private long inst, ano, curso, outroCurso, empresa;
    /** Assiduidade por estágio devolvida pelo acompanhamento (95 % nos outros). */
    private final Map<Long, Double> assiduidade = new HashMap<>();

    @BeforeEach
    void preparar() {
        if (dados == null) dados = new DadosCoordenacao(jdbc);
        inst = dados.instituicao();
        ano = dados.ano(inst, "2026-10-01", "2027-07-31");
        curso = dados.curso(inst, "Engenharia Informática");
        outroCurso = dados.curso(inst, "Gestão de Empresas");
        empresa = dados.empresa("Kianda Tech");
        assiduidade.clear();
        when(acompanhamento.dosEstagios(any())).thenAnswer(inv -> {
            List<Long> ids = inv.getArgument(0);
            return ids.stream().map(id -> resposta(id, assiduidade.getOrDefault(id, 95.0))).toList();
        });
    }

    private static AcompanhamentoResponse resposta(long id, Double assid) {
        return new AcompanhamentoResponse(id, null, null, null, null, false, EstadoEstagio.EM_CURSO, null, null, null, null, null, assid,
                0, 0, false, false, null, false, null, null, null, null, List.of(), null, false, null, false, false, null);
    }

    private Estudantes recolher(String fimCandidaturas, Long filtro) {
        Ambito a = DadosCoordenacao.ambito(inst, ano, "2026-10-01", "2027-07-31", fimCandidaturas, filtro, filtro == null ? null : "Curso");
        return estudantes.recolher(a.comMes(YearMonth.of(2026, 11)));
    }

    private long estudante(long c, String nome) {
        return dados.estudante(inst, c, nome);
    }

    private long estagio(long estudante, String estado) {
        return dados.estagio(estudante, empresa, null, estado, "2026-11-02", "2027-02-28", NO_ANO);
    }

    private static List<String> situacoes(Estudantes e, String nome) {
        return e.acompanhamento().stream().filter(s -> s.estudante().equals(nome)).map(Situacao::situacao).toList();
    }

    @Test
    void situacaoPorCurso() {
        estudante(curso, "Sem candidatura");
        long comCandidatura = estudante(curso, "Com candidatura");
        dados.candidatura(comCandidatura, dados.vaga(empresa), "2026-11-05T10:00:00Z", "SUBMETIDA");
        estagio(estudante(curso, "Em curso"), "EM_CURSO");
        estagio(estudante(curso, "Em preparação"), "EM_PREPARACAO");
        estagio(estudante(curso, "Concluído"), "CONCLUIDO");
        estagio(estudante(curso, "Desistente"), "INTERROMPIDO");

        Estudantes e = recolher(null, null);

        CursoEstudantes c = e.porCurso().getFirst();
        assertThat(c).isEqualTo(new CursoEstudantes("Engenharia Informática", 6, 1, 1, 2, 1, 1));
        assertThat(c.colocacao()).isEqualTo(50);
        assertThat(e.emPreparacao()).isEqualTo(1);
        assertThat(e.emCurso()).isEqualTo(1);
    }

    @Test
    void cadaSituacao() {
        long fraco = estudante(curso, "Assiduidade baixa");
        long sFraco = estagio(fraco, "EM_CURSO");
        dados.inicioEfetivo(sFraco, "2026-11-03");
        assiduidade.put(sFraco, 60.4);

        long atrasado = estudante(curso, "Atrasado");
        long sAtrasado = estagio(atrasado, "EM_CURSO");
        dados.atividade(sAtrasado, "2026-11-20", "POR_SUBMETER");
        dados.atividade(sAtrasado, "2026-11-25", "NAO_ENTREGUE");
        dados.atividade(sAtrasado, "2026-11-26", "VALIDADA");
        dados.atividade(sAtrasado, "2026-12-10", "POR_SUBMETER");

        long rejeitado = estudante(curso, "Rejeitado");
        long tipo = dados.tipoDocumento(inst);
        dados.documento(rejeitado, tipo, "REJEITADO", "2026-11-18T10:00:00Z");

        long desistiu = estudante(curso, "Desistiu");
        long sDesistiu = estagio(desistiu, "INTERROMPIDO");
        dados.interrompidoEm(sDesistiu, "2026-11-21");

        long recusou = estudante(curso, "Recusou");
        long c1 = dados.candidatura(recusou, dados.vaga(empresa), "2026-10-10T10:00:00Z", "RECUSADA");
        long c2 = dados.candidatura(recusou, dados.vaga(empresa), "2026-10-12T10:00:00Z", "RECUSADA");
        dados.atualizada(c1, "2026-11-02T10:00:00Z");
        dados.atualizada(c2, "2026-11-27T10:00:00Z");

        estudante(curso, "Parado");

        Estudantes e = recolher(null, null);

        assertThat(e.acompanhamento()).extracting(Situacao::estudante, Situacao::situacao, Situacao::desde).contains(
                org.assertj.core.groups.Tuple.tuple("Assiduidade baixa", "Assiduidade de 60 %", LocalDate.parse("2026-11-03")),
                org.assertj.core.groups.Tuple.tuple("Atrasado", "Atividades fora do prazo (2)", LocalDate.parse("2026-11-20")),
                org.assertj.core.groups.Tuple.tuple("Rejeitado", "Documentos rejeitados (1)", LocalDate.parse("2026-11-18")),
                org.assertj.core.groups.Tuple.tuple("Desistiu", "Estágio interrompido", LocalDate.parse("2026-11-21")),
                org.assertj.core.groups.Tuple.tuple("Recusou", "Oferta recusada (2.ª vez)", LocalDate.parse("2026-11-27")),
                org.assertj.core.groups.Tuple.tuple("Parado", "Sem candidatura há 60 dias", LocalDate.parse("2026-10-01")));
        assertThat(e.acompanhamento().stream().filter(s -> s.estudante().equals("Assiduidade baixa")).findFirst().orElseThrow().alerta()).isTrue();
        assertThat(e.acompanhamento().getFirst().desde()).isEqualTo(LocalDate.parse("2026-10-01"));
        assertThat(e.requeremAcompanhamento()).isEqualTo(6);
    }

    @Test
    void variasSituacoes() {
        long e1 = estudante(curso, "Vários");
        long s = estagio(e1, "EM_CURSO");
        assiduidade.put(s, 70.0);
        dados.atividade(s, "2026-11-20", "EM_EXECUCAO");
        dados.documento(e1, dados.tipoDocumento(inst), "REJEITADO", "2026-11-18T10:00:00Z");

        Estudantes e = recolher(null, null);

        assertThat(situacoes(e, "Vários")).containsExactlyInAnyOrder("Assiduidade de 70 %", "Atividades fora do prazo (1)",
                "Documentos rejeitados (1)");
        assertThat(e.requeremAcompanhamento()).isEqualTo(1);
    }

    @Test
    void semCandidatura60Dias() {
        estudante(curso, "Parado");
        assertThat(situacoes(recolher("2026-10-05", null), "Parado")).isEmpty();   // 59 dias
        assertThat(situacoes(recolher("2026-10-04", null), "Parado")).containsExactly("Sem candidatura há 60 dias");
    }

    @Test
    void ofertaRecusadaUmaVezNaoConta() {
        long r = estudante(curso, "Recusou");
        dados.candidatura(r, dados.vaga(empresa), "2026-10-10T10:00:00Z", "RECUSADA");
        dados.candidatura(r, dados.vaga(empresa), "2026-10-11T10:00:00Z", "SUBMETIDA");
        assertThat(situacoes(recolher(null, null), "Recusou")).isEmpty();
    }

    @Test
    void interrompidoForaDoPeriodo() {
        long s = estagio(estudante(curso, "Desistiu"), "INTERROMPIDO");
        dados.interrompidoEm(s, "2026-10-21");
        assertThat(situacoes(recolher(null, null), "Desistiu")).isEmpty();
    }

    @Test
    void documentalIgualAoD() {
        long tipo = dados.tipoDocumento(inst, "Bilhete de identidade", true, true);
        long e1 = estudante(curso, "A");
        estudante(curso, "B");
        dados.documento(e1, tipo, "VALIDADO", "2026-11-18T10:00:00Z");

        Estudantes e = recolher(null, null);

        assertThat(e.documentacao().tipos()).containsExactly("Bilhete de identidade");
        assertThat(e.documentacao().linhas()).hasSize(2);
    }

    @Test
    void resultados() {
        for (String nota : new String[]{"15", "9", "12"}) {
            long s = estagio(estudante(curso, "Avaliado " + nota), "CONCLUIDO");
            dados.avaliacao(s, "FECHADA", nota, Integer.parseInt(nota) >= 10 ? "APROVADO" : "REPROVADO", "80");
        }
        estagio(estudante(outroCurso, "Por avaliar"), "CONCLUIDO");

        Estudantes e = recolher(null, null);

        assertThat(e.resultados()).containsExactly(new Resultado("Engenharia Informática", 3, new BigDecimal("12.0000"), 1, 1));
    }

    @Test
    void filtroCurso() {
        estudante(curso, "Do curso");
        estudante(outroCurso, "De outro");
        Estudantes e = recolher(null, curso);
        assertThat(e.porCurso()).extracting(CursoEstudantes::curso).containsExactly("Engenharia Informática");
        assertThat(e.acompanhamento()).extracting(Situacao::estudante).containsExactly("Do curso");
    }
}
