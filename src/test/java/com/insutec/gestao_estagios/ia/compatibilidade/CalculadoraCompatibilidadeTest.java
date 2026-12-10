package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.AbaixoDoNivel;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CriterioResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.Formula;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.Sugestao;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio.CC01;
import static com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio.CC02;
import static com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio.CC03;
import static com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio.CC04;
import static com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio.CC05;
import static org.assertj.core.api.Assertions.assertThat;

/** Monografia 2.5 (Tabelas 8 e 9) e spec 2026-12-10. */
class CalculadoraCompatibilidadeTest {

    private static final Offset<Double> UMA_CASA = Offset.offset(0.05);

    private final IaProperties propriedades = new IaProperties();
    private final CalculadoraCompatibilidade calculadora = new CalculadoraCompatibilidade(propriedades);

    private Map<CodigoCriterio, Integer> pesos() {
        return calculadora.pesos();
    }

    private static Map<CodigoCriterio, Integer> valores(int c1, int c2, int c3, int c4, int c5) {
        Map<CodigoCriterio, Integer> m = new EnumMap<>(CodigoCriterio.class);
        m.put(CC01, c1);
        m.put(CC02, c2);
        m.put(CC03, c3);
        m.put(CC04, c4);
        m.put(CC05, c5);
        return m;
    }

    private CompatibilidadeResponse estudante(DadosTeste d) {
        return calculadora.calcular(d.dados(), Leitor.ESTUDANTE);
    }

    private CriterioResponse criterio(DadosTeste d, CodigoCriterio codigo, Leitor leitor) {
        return calculadora.calcular(d.dados(), leitor).criterios().stream()
                .filter(c -> c.codigo() == codigo).findFirst().orElseThrow();
    }

    private CriterioResponse criterio(DadosTeste d, CodigoCriterio codigo) {
        return criterio(d, codigo, Leitor.ESTUDANTE);
    }

    // ---- Fórmulas da monografia ----

    @Test
    void pesosEAlfaDaMonografia() {
        assertThat(pesos()).containsExactlyEntriesOf(valores(25, 30, 20, 15, 10));
        assertThat(propriedades.getAlfa()).isEqualTo(0.6);
    }

    @Test
    void tabela9O1() {
        Formula f = CalculadoraCompatibilidade.combinar(valores(100, 80, 100, 90, 80), 86, pesos(), 0.6);
        assertThat(f.p()).isCloseTo(90.5, UMA_CASA);
        assertThat(f.s()).isCloseTo(86.0, UMA_CASA);
        assertThat(f.score()).isCloseTo(88.7, UMA_CASA);
    }

    @Test
    void tabela9O2() {
        Formula f = CalculadoraCompatibilidade.combinar(valores(100, 60, 100, 70, 100), 72, pesos(), 0.6);
        assertThat(f.p()).isCloseTo(83.5, UMA_CASA);
        assertThat(f.score()).isCloseTo(78.9, UMA_CASA);
    }

    @Test
    void semSContaZero() {
        Formula f = CalculadoraCompatibilidade.combinar(valores(100, 80, 100, 90, 80), null, pesos(), 0.6);
        assertThat(f.s()).isEqualTo(0.0);
        assertThat(f.score()).isCloseTo(54.3, UMA_CASA);
    }

    @Test
    void semCriteriosContamZero() {
        Formula f = CalculadoraCompatibilidade.combinar(Map.of(), 72, pesos(), 0.6);
        assertThat(f.p()).isEqualTo(0.0);
        assertThat(f.score()).isCloseTo(28.8, UMA_CASA);
    }

    @Test
    void semNadaDaZero() {
        assertThat(CalculadoraCompatibilidade.combinar(Map.of(), null, pesos(), 0.6).score()).isEqualTo(0.0);
    }

    @Test
    void criterioEmFaltaContaZeroSemRepartirOPeso() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).tem(1, 3);
        d.areasInteresse = new HashSet<>();
        CompatibilidadeResponse r = estudante(d);
        CriterioResponse cc04 = r.criterios().get(3);
        assertThat(cc04.avaliado()).isFalse();
        assertThat(cc04.valor()).isZero();
        assertThat(cc04.pontos()).isEqualTo(0.0);
        assertThat(cc04.pesoEfetivo()).isEqualTo(15.0);
        assertThat(cc04.explicacao()).isEqualTo("Conta 0 porque ainda não escolheu áreas.");
        assertThat(r.criterios().get(0).pesoEfetivo()).isEqualTo(25.0);
        assertThat(r.criterios().get(1).pesoEfetivo()).isEqualTo(30.0);
    }

    @Test
    void respostaCompletaComCriteriosPelaOrdem() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).tem(1, 3);
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.CALCULADA);
        assertThat(r.elegivel()).isTrue();
        assertThat(r.motivos()).isEmpty();
        assertThat(r.criterios()).extracting(CriterioResponse::codigo).containsExactly(CC01, CC02, CC03, CC04, CC05);
        assertThat(r.criterios()).extracting(CriterioResponse::nome).containsExactly("Área de formação",
                "Competências técnicas", "Nível académico", "Interesses profissionais", "Localização e modalidade");
        assertThat(r.formula().alfa()).isEqualTo(0.6);
        assertThat(r.compatibilidade()).isEqualTo(100);
        assertThat(r.valorExato()).isCloseTo(100.0, Offset.offset(1e-9));
        assertThat(r.calculadoEm()).isNotNull();
        CriterioResponse cc02 = r.criterios().get(1);
        assertThat(cc02.pontos()).isCloseTo(30.0, Offset.offset(1e-9));
    }

    // ---- CC01 Área de formação ----

    @Test
    void cc01SemCursoValeZero() {
        DadosTeste d = new DadosTeste();
        d.cursoId = null;
        d.cursoNome = null;
        CriterioResponse c = criterio(d, CC01);
        assertThat(c.avaliado()).isTrue();
        assertThat(c.valor()).isZero();
        assertThat(c.explicacao()).isEqualTo("Não indicou o seu curso no perfil.");
    }

    @Test
    void cc01CursoNosAlvoValeCem() {
        DadosTeste d = new DadosTeste();
        d.cursosAlvo.add(1L);
        d.semelhancaCursoArea = null;
        CriterioResponse c = criterio(d, CC01);
        assertThat(c.valor()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("O curso Engenharia Informática está entre os cursos indicados pela empresa.");
    }

    @Test
    void cc01ComparaCursoComArea() {
        DadosTeste d = new DadosTeste();
        d.semelhancaCursoArea = 0.64;
        CriterioResponse c = criterio(d, CC01);
        assertThat(c.valor()).isEqualTo(62);
        assertThat(c.explicacao()).isEqualTo("O curso Engenharia Informática comparado com a área Informática: 62 %.");
    }

    @Test
    void cc01SemVetoresNaoAvaliado() {
        DadosTeste d = new DadosTeste();
        d.semelhancaCursoArea = null;
        assertThat(criterio(d, CC01).avaliado()).isFalse();
    }

    // ---- CC02 Competências técnicas ----

    @Test
    void cc02CompetenciaObrigatoriaEmFalta() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "SQL", true, 2).tem(1, 4);
        CriterioResponse c = criterio(d, CC02);
        assertThat(c.valor()).isEqualTo(50);
        assertThat(c.explicacao()).isEqualTo("Possui 1 de 2 competências obrigatórias. Falta: SQL (obrigatória).");
        assertThat(c.detalhe().obrigatorias().faltam()).containsExactly("SQL");
    }

    @Test
    void cc02AbaixoDoNivelContaMetade() {
        DadosTeste d = new DadosTeste().pede(1, "SQL", true, 4).tem(1, 3);
        CriterioResponse c = criterio(d, CC02);
        assertThat(c.valor()).isEqualTo(50);
        assertThat(c.detalhe().abaixoDoNivel()).containsExactly(new AbaixoDoNivel("SQL", 4, 3));
    }

    @Test
    void cc02ComDesejaveis() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "Angular", false, 2)
                .pede(3, "Kubernetes", false, 1).tem(1, 3).tem(2, 2);
        CriterioResponse c = criterio(d, CC02);
        assertThat(c.valor()).isEqualTo(75);
        assertThat(c.explicacao()).isEqualTo("Possui 1 de 1 competências obrigatórias. Desejáveis: 1 de 2.");
    }

    @Test
    void cc02VagaSemCompetenciasNaoAvaliado() {
        CriterioResponse c = criterio(new DadosTeste(), CC02);
        assertThat(c.avaliado()).isFalse();
        assertThat(c.explicacao()).isEqualTo("Conta 0 porque a vaga não indica competências (é igual para todos os candidatos).");
    }

    // ---- CC03 Nível académico ----

    @Test
    void cc03SemMinimoContaCem() {
        CriterioResponse c = criterio(new DadosTeste(), CC03);
        assertThat(c.valor()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("A vaga não pede um ano mínimo.");
    }

    @Test
    void cc03AnoAcimaDoMinimoContaCem() {
        DadosTeste d = new DadosTeste();
        d.anoMinimo = 3;
        CriterioResponse c = criterio(d, CC03);
        assertThat(c.valor()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("A vaga pede o 3.º ano ou superior; está no 4.º.");
        assertThat(criterio(d, CC03, Leitor.EMPRESA).explicacao())
                .isEqualTo("A vaga pede o 3.º ano ou superior; o estudante está no 4.º.");
    }

    @Test
    void cc03SemAnoNemMinimoNaoAvaliado() {
        DadosTeste d = new DadosTeste();
        d.anoEstudante = null;
        assertThat(criterio(d, CC03).avaliado()).isFalse();
    }

    // ---- CC04 Interesses profissionais ----

    @Test
    void cc04AreaIgualSemAcentosContaCem() {
        DadosTeste d = new DadosTeste();
        d.area = "informatica e sistemas de informação";
        d.areasInteresse = Set.of("Informática e Sistemas de Informação");
        d.semelhancaInteresses = null;
        CriterioResponse c = criterio(d, CC04);
        assertThat(c.valor()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("A área da vaga (informatica e sistemas de informação) está entre as que escolheu.");
    }

    @Test
    void cc04UsaSemelhancaQuandoDiferente() {
        DadosTeste d = new DadosTeste();
        d.areasInteresse = Set.of("Economia", "Direito");
        d.semelhancaInteresses = 0.64;
        CriterioResponse c = criterio(d, CC04);
        assertThat(c.valor()).isEqualTo(62);
        assertThat(c.explicacao()).isEqualTo("As áreas que escolheu (Direito, Economia) comparadas com a área da vaga (Informática): 62 %.");
    }

    @Test
    void cc04SemVetorNaoAvaliado() {
        DadosTeste d = new DadosTeste();
        d.areasInteresse = Set.of("Direito");
        d.semelhancaInteresses = null;
        assertThat(criterio(d, CC04).avaliado()).isFalse();
    }

    // ---- CC05 Localização e modalidade ----

    @Test
    void cc05IguaisValeCem() {
        CriterioResponse c = criterio(new DadosTeste(), CC05);
        assertThat(c.valor()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("Presencial em Luanda; prefere Presencial.");
    }

    @Test
    void cc05PresencialContraRemoto() {
        DadosTeste d = new DadosTeste();
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(criterio(d, CC05).valor()).isEqualTo(50);
        d.aceitaDeslocar = true;
        CriterioResponse c = criterio(d, CC05);
        assertThat(c.valor()).isEqualTo(75);
        assertThat(c.explicacao()).isEqualTo("Presencial em Luanda; prefere Remoto, mas aceita deslocar-se.");
        assertThat(criterio(d, CC05, Leitor.EMPRESA).explicacao())
                .isEqualTo("Presencial em Luanda; o estudante prefere Remoto, mas aceita deslocar-se.");
    }

    @Test
    void cc05HibridoContraRemotoEVagaRemota() {
        DadosTeste d = new DadosTeste();
        d.modalidade = "HIBRIDO";
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(criterio(d, CC05).valor()).isEqualTo(75);
        d.modalidade = "REMOTO";
        d.locEstudante = null;
        d.locVaga = null;
        assertThat(criterio(d, CC05).valor()).isEqualTo(100);
    }

    @Test
    void cc05SemDadosNaoAvaliado() {
        DadosTeste d = new DadosTeste();
        d.disponibilidade = null;
        d.locEstudante = null;
        assertThat(criterio(d, CC05).avaliado()).isFalse();
    }

    // ---- Semelhança semântica ----

    @Test
    void semanticaReescala() {
        assertThat(calculadora.reescalar(0.30)).isZero();
        assertThat(calculadora.reescalar(0.85)).isEqualTo(100);
        assertThat(calculadora.reescalar(0.575)).isEqualTo(50);
        assertThat(calculadora.reescalar(0.64)).isEqualTo(62);
        assertThat(calculadora.reescalar(0.10)).isZero();
    }

    @Test
    void semanticaComCossenoEExplicacao() {
        DadosTeste d = new DadosTeste();
        d.semelhanca = 0.64;
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.semantica().avaliada()).isTrue();
        assertThat(r.semantica().cosseno()).isEqualTo(0.64);
        assertThat(r.semantica().valor()).isEqualTo(62);
        assertThat(r.semantica().explicacao()).isEqualTo("O seu perfil e a descrição da vaga são semelhantes.");
        assertThat(calculadora.calcular(d.dados(), Leitor.EMPRESA).semantica().explicacao())
                .isEqualTo("O perfil do estudante e a descrição da vaga são semelhantes.");
    }

    @Test
    void semanticaSemTextoNaoAvaliada() {
        DadosTeste d = new DadosTeste();
        d.semelhanca = null;
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.semantica().avaliada()).isFalse();
        assertThat(r.semantica().explicacao()).isEqualTo("O seu perfil ainda não tem texto para comparar (resumo ou CV).");
        assertThat(r.formula().s()).isEqualTo(0.0);
    }

    @Test
    void semanticaSoContaComTextoDoProprioEstudante() {
        DadosTeste d = new DadosTeste();
        d.textoPerfil = "";
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.semantica().avaliada()).isFalse();
        assertThat(r.semantica().explicacao())
                .isEqualTo("O seu perfil ainda não tem texto seu para comparar (resumo, CV ou competências).");
        assertThat(r.formula().s()).isEqualTo(0.0);
        assertThat(r.sugestoes()).extracting(Sugestao::texto).contains(
                "Escreva o resumo ou envie o CV para comparar o seu perfil com a vaga. Só se for verdade.");
    }

    @Test
    void perfilVazioNumaVagaSemRequisitosFicaBaixo() {
        // O caso real de 2026-12-10: só o curso conta (CC01 = 100); o resto está por preencher.
        DadosTeste d = new DadosTeste();
        d.cursosAlvo = new HashSet<>(java.util.Set.of(1L));
        d.anoEstudante = null;
        d.areasInteresse = new HashSet<>();
        d.disponibilidade = null;
        d.locEstudante = null;
        d.textoPerfil = "";
        d.semelhanca = 0.773;
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.formula().p()).isCloseTo(25.0, UMA_CASA);
        assertThat(r.formula().s()).isEqualTo(0.0);
        assertThat(r.compatibilidade()).isEqualTo(15);
    }

    @Test
    void pistasSemAcentosEMaiusculas() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "Docker", false, 1).pede(3, "Gestão", false, 1);
        d.textoPerfil = "Programo em JAVA e gosto de gestao de equipas.";
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.semantica().pistasTem()).containsExactly("Gestão", "Java");
        assertThat(r.semantica().pistasFalta()).containsExactly("Docker");
    }

    // ---- Sugestões ----

    @Test
    void sugestaoCompetenciaComGanhoExato() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "SQL", true, 2).tem(1, 3);
        CompatibilidadeResponse r = estudante(d);
        DadosTeste com = new DadosTeste().pede(1, "Java", true, 3).pede(2, "SQL", true, 2).tem(1, 3).tem(2, 2);
        long esperado = Math.round(estudante(com).valorExato() - r.valorExato());
        Sugestao s = r.sugestoes().get(0);
        assertThat(s.texto()).isEqualTo("Se tem SQL, acrescente-a às suas competências (nível 2 ou mais). Só se for verdade.");
        assertThat(s.ganho()).isEqualTo((int) esperado).isPositive();
    }

    @Test
    void sugestaoNivelAbaixo() {
        DadosTeste d = new DadosTeste().pede(1, "Spring", true, 3).tem(1, 2);
        assertThat(estudante(d).sugestoes().get(0).texto())
                .isEqualTo("Se já domina Spring ao nível 3, atualize o nível nas suas competências. Só se for verdade.");
    }

    @Test
    void sugestoesOrdenadasNoMaximoTres() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "SQL", true, 2).pede(3, "Git", false, 1)
                .pede(4, "Docker", false, 1);
        d.areasInteresse = new HashSet<>();
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.sugestoes()).hasSize(3);
        assertThat(r.sugestoes()).extracting(Sugestao::ganho)
                .isSortedAccordingTo((a, b) -> Integer.compare(b == null ? -1 : b, a == null ? -1 : a));
    }

    @Test
    void sugestaoTerminaComSoSeForVerdade() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).pede(2, "Docker", false, 1);
        d.areasInteresse = new HashSet<>();
        d.anoEstudante = null;
        d.textoPerfil = "nada";
        assertThat(estudante(d).sugestoes()).isNotEmpty()
                .allSatisfy(s -> assertThat(s.texto()).endsWith("Só se for verdade."));
    }

    @Test
    void sugestaoDeAreasComGanho() {
        DadosTeste d = new DadosTeste();
        d.areasInteresse = new HashSet<>();
        Sugestao s = estudante(d).sugestoes().get(0);
        assertThat(s.texto()).isEqualTo("Escolha no perfil as áreas que lhe interessam. Só se for verdade.");
        assertThat(s.ganho()).isEqualTo(9); // 0,6 × 15
    }

    @Test
    void sugestaoDePistasSemGanho() {
        DadosTeste d = new DadosTeste().pede(1, "Docker", false, 1).tem(1, 1);
        d.textoPerfil = "Trabalho com Java.";
        Sugestao s = estudante(d).sugestoes().get(0);
        assertThat(s.ganho()).isNull();
        assertThat(s.texto()).isEqualTo("A vaga fala de Docker e o seu perfil não. Se tem experiência, conte-a no resumo ou no CV. Só se for verdade.");
    }

    @Test
    void empresaNaoRecebeSugestoes() {
        DadosTeste d = new DadosTeste().pede(1, "SQL", true, 2);
        assertThat(calculadora.calcular(d.dados(), Leitor.EMPRESA).sugestoes()).isEmpty();
    }

    // ---- Elegibilidade e casos limite ----

    @Test
    void excluidoSemScoreComMotivos() {
        DadosTeste d = new DadosTeste().pede(1, "SQL", true, 2);
        d.anoMinimo = 5;
        CompatibilidadeResponse r = estudante(d);
        assertThat(r.elegivel()).isFalse();
        assertThat(r.motivos()).containsExactly("A vaga exige o 5.º ano; indicou o 4.º.");
        assertThat(r.compatibilidade()).isNull();
        assertThat(r.valorExato()).isNull();
        assertThat(r.formula()).isNull();
        assertThat(r.sugestoes()).isEmpty();
        assertThat(r.criterios()).hasSize(5);
    }

    @Test
    void estudanteSemDadosNumaVagaSemRequisitos() {
        DadosTeste d = new DadosTeste().pede(1, "Java", true, 3).tem(1, 3);
        d.cursoId = null;
        d.cursoNome = null;
        d.anoEstudante = null;
        d.areasInteresse = new HashSet<>();
        d.semelhanca = 0.30;
        CompatibilidadeResponse r = estudante(d);
        // CC01 = 0 (25), CC02 = 100 (30), CC03 e CC04 contam 0, CC05 = 100 (10) → P = 40; S = 0
        assertThat(r.criterios().get(2).avaliado()).isFalse();
        assertThat(r.criterios().get(3).avaliado()).isFalse();
        assertThat(r.formula().p()).isCloseTo(40.0, Offset.offset(1e-9));
        assertThat(r.formula().s()).isEqualTo(0.0);
        assertThat(r.valorExato()).isCloseTo(24.0, Offset.offset(1e-9));
    }

    @Test
    void aCalcularVazio() {
        CompatibilidadeResponse r = CompatibilidadeResponse.aCalcular();
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.A_CALCULAR);
        assertThat(r.compatibilidade()).isNull();
        assertThat(r.criterios()).isEmpty();
        assertThat(r.sugestoes()).isEmpty();
    }
}
