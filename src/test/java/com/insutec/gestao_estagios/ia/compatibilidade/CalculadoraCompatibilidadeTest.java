package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.AbaixoDoNivel;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ChaveComponente;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ComponenteResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CalculadoraCompatibilidadeTest {

    private final CalculadoraCompatibilidade calculadora = new CalculadoraCompatibilidade(new IaProperties());

    /** Dados variáveis; por omissão o estudante e a vaga coincidem em tudo menos competências. */
    private static final class D {
        Double semelhanca = 0.85;
        Double semelhancaCursoArea = 0.85;
        List<CompetenciaPedida> pedidas = new ArrayList<>();
        Map<Long, Short> niveis = new HashMap<>();
        Long cursoId = 1L;
        String cursoNome = "Engenharia Informática";
        Set<Long> cursosAlvo = new HashSet<>();
        String area = "Informática";
        Disponibilidade disponibilidade = Disponibilidade.PRESENCIAL;
        String modalidade = "PRESENCIAL";
        String locEstudante = "Luanda";
        String locVaga = "Luanda";
        boolean aceitaDeslocar = false;

        D pede(long id, String nome, boolean obrigatoria, int nivel) {
            pedidas.add(new CompetenciaPedida(id, nome, obrigatoria, nivel));
            return this;
        }

        D tem(long id, int nivel) {
            niveis.put(id, (short) nivel);
            return this;
        }

        DadosCompatibilidade dados() {
            return new DadosCompatibilidade(semelhanca, semelhancaCursoArea, pedidas, niveis, cursoId, cursoNome,
                    cursosAlvo, area, disponibilidade, modalidade, locEstudante, locVaga, aceitaDeslocar,
                    false, null, false, (short) 4, Set.of(), null, "");
        }
    }

    private ComponenteResponse componente(D d, ChaveComponente chave, Leitor leitor) {
        return calculadora.calcular(d.dados(), leitor).componentes().stream()
                .filter(c -> c.chave() == chave).findFirst().orElseThrow();
    }

    private ComponenteResponse componente(D d, ChaveComponente chave) {
        return componente(d, chave, Leitor.ESTUDANTE);
    }

    // ---- Semântica ----

    @Test
    void semanticaReescala() {
        assertThat(calculadora.reescalar(0.30)).isZero();
        assertThat(calculadora.reescalar(0.85)).isEqualTo(100);
        assertThat(calculadora.reescalar(0.575)).isEqualTo(50);
        assertThat(calculadora.reescalar(0.95)).isEqualTo(100);
        assertThat(calculadora.reescalar(0.10)).isZero();
    }

    @Test
    void semanticaExplicacaoParaEstudanteEEmpresa() {
        D d = new D();
        ComponenteResponse estudante = componente(d, ChaveComponente.SEMANTICA, Leitor.ESTUDANTE);
        assertThat(estudante.nome()).isEqualTo("Semelhança semântica");
        assertThat(estudante.peso()).isEqualTo(50);
        assertThat(estudante.percentagem()).isEqualTo(100);
        assertThat(estudante.explicacao()).isEqualTo("O teu perfil e a descrição da vaga são muito semelhantes.");
        assertThat(componente(d, ChaveComponente.SEMANTICA, Leitor.EMPRESA).explicacao())
                .isEqualTo("O perfil do estudante e a descrição da vaga são muito semelhantes.");
    }

    @Test
    void semanticaAdjetivosPorFaixa() {
        D d = new D();
        d.semelhanca = 0.60;  // 55 %
        assertThat(componente(d, ChaveComponente.SEMANTICA).explicacao()).endsWith("são semelhantes.");
        d.semelhanca = 0.45;  // 27 %
        assertThat(componente(d, ChaveComponente.SEMANTICA).explicacao()).endsWith("são pouco semelhantes.");
        d.semelhanca = 0.35;  // 9 %
        assertThat(componente(d, ChaveComponente.SEMANTICA).explicacao()).endsWith("são muito diferentes.");
    }

    @Test
    void semanticaSemTextoNaoAvaliada() {
        D d = new D();
        d.semelhanca = null;
        ComponenteResponse c = componente(d, ChaveComponente.SEMANTICA);
        assertThat(c.avaliado()).isFalse();
        assertThat(c.percentagem()).isNull();
        assertThat(c.explicacao()).isEqualTo("Perfil sem dados suficientes para comparar.");
    }

    // ---- Competências ----

    @Test
    void competenciasFaltaUmaObrigatoria() {
        D d = new D().pede(1, "Java", true, 3).pede(2, "SQL", true, 3).pede(3, "Git", true, 2)
                .pede(4, "Spring", true, 3).pede(5, "Docker", true, 2)
                .tem(1, 4).tem(2, 3).tem(3, 2).tem(4, 5);
        ComponenteResponse c = componente(d, ChaveComponente.COMPETENCIAS);
        assertThat(c.nome()).isEqualTo("Competências");
        assertThat(c.percentagem()).isEqualTo(80);
        assertThat(c.explicacao()).isEqualTo("Possui 4 de 5 competências obrigatórias. Falta: Docker.");
        assertThat(c.detalhe().obrigatorias().total()).isEqualTo(5);
        assertThat(c.detalhe().obrigatorias().possui()).containsExactly("Git", "Java", "SQL", "Spring");
        assertThat(c.detalhe().obrigatorias().faltam()).containsExactly("Docker");
        assertThat(c.detalhe().abaixoDoNivel()).isEmpty();
    }

    @Test
    void competenciaAbaixoDoNivelContaMetade() {
        D d = new D().pede(1, "SQL", true, 4).tem(1, 3);
        ComponenteResponse c = componente(d, ChaveComponente.COMPETENCIAS);
        assertThat(c.percentagem()).isEqualTo(50);
        assertThat(c.detalhe().abaixoDoNivel()).containsExactly(new AbaixoDoNivel("SQL", 4, 3));
        assertThat(c.detalhe().obrigatorias().possui()).containsExactly("SQL");
    }

    @Test
    void competenciasComDesejaveis() {
        D d = new D().pede(1, "Java", true, 3).pede(2, "Angular", false, 2).pede(3, "Kubernetes", false, 1)
                .tem(1, 3).tem(2, 2);
        ComponenteResponse c = componente(d, ChaveComponente.COMPETENCIAS);
        assertThat(c.percentagem()).isEqualTo(75);
        assertThat(c.explicacao()).isEqualTo("Possui 1 de 1 competências obrigatórias. Desejáveis: 1 de 2.");
        assertThat(c.detalhe().desejaveis().faltam()).containsExactly("Kubernetes");
    }

    @Test
    void vagaSemCompetenciasNaoAvaliada() {
        ComponenteResponse c = componente(new D(), ChaveComponente.COMPETENCIAS);
        assertThat(c.avaliado()).isFalse();
        assertThat(c.percentagem()).isNull();
        assertThat(c.detalhe()).isNull();
        assertThat(c.explicacao()).isEqualTo("A vaga não indica competências.");
    }

    // ---- Académico ----

    @Test
    void semCursoValeZero() {
        D d = new D();
        d.cursoId = null;
        d.cursoNome = null;
        ComponenteResponse c = componente(d, ChaveComponente.ACADEMICO);
        assertThat(c.nome()).isEqualTo("Alinhamento académico");
        assertThat(c.avaliado()).isTrue();
        assertThat(c.percentagem()).isZero();
        assertThat(c.explicacao()).isEqualTo("Curso não indicado no perfil.");
    }

    @Test
    void cursoNosAlvoValeCem() {
        D d = new D();
        d.cursosAlvo.add(1L);
        d.semelhancaCursoArea = null;
        ComponenteResponse c = componente(d, ChaveComponente.ACADEMICO);
        assertThat(c.percentagem()).isEqualTo(100);
        assertThat(c.explicacao())
                .isEqualTo("O curso Engenharia Informática está entre os cursos indicados pela empresa.");
    }

    @Test
    void cursoForaDosAlvoComparaComArea() {
        D d = new D();
        d.cursosAlvo.add(9L);
        ComponenteResponse c = componente(d, ChaveComponente.ACADEMICO);
        assertThat(c.percentagem()).isEqualTo(100);
        assertThat(c.explicacao()).isEqualTo("Curso Engenharia Informática comparado com a área Informática: 100%.");
    }

    @Test
    void cursoSemVetoresNaoAvaliado() {
        D d = new D();
        d.semelhancaCursoArea = null;
        ComponenteResponse c = componente(d, ChaveComponente.ACADEMICO);
        assertThat(c.avaliado()).isFalse();
        assertThat(c.explicacao()).isEqualTo("A comparar o curso com a área da vaga.");
    }

    // ---- Preferências ----

    @Test
    void preferenciasIguaisValeCem() {
        ComponenteResponse c = componente(new D(), ChaveComponente.PREFERENCIAS);
        assertThat(c.nome()).isEqualTo("Preferências de trabalho");
        assertThat(c.percentagem()).isEqualTo(100);
    }

    @Test
    void hibridoContraRemotoMetade() {
        D d = new D();
        d.modalidade = "HIBRIDO";
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).percentagem()).isEqualTo(75);
    }

    @Test
    void presencialContraRemoto() {
        D d = new D();
        d.disponibilidade = Disponibilidade.REMOTO;
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).percentagem()).isEqualTo(50);
        d.aceitaDeslocar = true;
        ComponenteResponse c = componente(d, ChaveComponente.PREFERENCIAS);
        assertThat(c.percentagem()).isEqualTo(75);
        assertThat(c.explicacao()).isEqualTo("Presencial em Luanda; preferes Remoto, mas aceitas deslocar-te.");
        assertThat(componente(d, ChaveComponente.PREFERENCIAS, Leitor.EMPRESA).explicacao())
                .isEqualTo("Presencial em Luanda; o estudante prefere Remoto, mas aceita deslocar-se.");
    }

    @Test
    void vagaRemotaLocalizacaoSempreCem() {
        D d = new D();
        d.modalidade = "REMOTO";
        d.disponibilidade = Disponibilidade.REMOTO;
        d.locEstudante = null;
        d.locVaga = null;
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).percentagem()).isEqualTo(100);
    }

    @Test
    void cidadesDiferentes() {
        D d = new D();
        d.locEstudante = "Benguela";
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).percentagem()).isEqualTo(50);
        d.aceitaDeslocar = true;
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).percentagem()).isEqualTo(75);
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).explicacao()).contains("aceitas deslocar-te");
    }

    @Test
    void semDadosDePreferenciaNaoAvaliada() {
        D d = new D();
        d.disponibilidade = null;
        d.locEstudante = null;
        ComponenteResponse c = componente(d, ChaveComponente.PREFERENCIAS);
        assertThat(c.avaliado()).isFalse();
        assertThat(c.explicacao()).isEqualTo("Preferências de trabalho não indicadas.");
    }

    @Test
    void aceitaDeslocarNaoApareceQuandoNaoConta() {
        D d = new D();
        d.aceitaDeslocar = true;
        assertThat(componente(d, ChaveComponente.PREFERENCIAS).explicacao())
                .isEqualTo("Presencial em Luanda; preferes Presencial.");
    }

    // ---- Total ----

    @Test
    void totalPonderado() {
        // 88 / 80 / 100 / 75 → (50·88 + 30·80 + 10·100 + 10·75) / 100 = 85,5
        D d = new D().pede(1, "Java", true, 3).pede(2, "SQL", true, 3).pede(3, "Git", true, 2)
                .pede(4, "Spring", true, 3).pede(5, "Docker", true, 2)
                .tem(1, 4).tem(2, 3).tem(3, 2).tem(4, 5);
        d.semelhanca = 0.30 + 0.88 * 0.55;
        d.modalidade = "HIBRIDO";
        d.disponibilidade = Disponibilidade.REMOTO;
        CompatibilidadeResponse r = calculadora.calcular(d.dados(), Leitor.ESTUDANTE);
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.CALCULADA);
        assertThat(r.valorExato()).isCloseTo(85.5, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(r.compatibilidade()).isEqualTo(86);
        assertThat(r.componentes()).extracting(ComponenteResponse::chave).containsExactly(
                ChaveComponente.SEMANTICA, ChaveComponente.COMPETENCIAS,
                ChaveComponente.ACADEMICO, ChaveComponente.PREFERENCIAS);
        assertThat(r.calculadoEm()).isNotNull();
    }

    @Test
    void pesoDaComponenteNaoAvaliadaRedistribuido() {
        // sem competências: (50·88 + 10·100 + 10·75) / 70 = 87,86
        D d = new D();
        d.semelhanca = 0.30 + 0.88 * 0.55;
        d.modalidade = "HIBRIDO";
        d.disponibilidade = Disponibilidade.REMOTO;
        CompatibilidadeResponse r = calculadora.calcular(d.dados(), Leitor.ESTUDANTE);
        assertThat(r.compatibilidade()).isEqualTo(88);
    }

    @Test
    void nenhumaAvaliadaDaNulo() {
        D d = new D();
        d.semelhanca = null;
        d.semelhancaCursoArea = null;
        d.disponibilidade = null;
        d.locEstudante = null;
        CompatibilidadeResponse r = calculadora.calcular(d.dados(), Leitor.ESTUDANTE);
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.CALCULADA);
        assertThat(r.compatibilidade()).isNull();
        assertThat(r.valorExato()).isNull();
    }

    @Test
    void aCalcularVazio() {
        CompatibilidadeResponse r = CompatibilidadeResponse.aCalcular();
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.A_CALCULAR);
        assertThat(r.compatibilidade()).isNull();
        assertThat(r.componentes()).isEmpty();
    }
}
