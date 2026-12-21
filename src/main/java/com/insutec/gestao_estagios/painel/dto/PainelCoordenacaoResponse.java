package com.insutec.gestao_estagios.painel.dto;

import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;

import java.time.LocalDate;
import java.util.List;

/** Todos os números do painel da coordenação. anoLetivo é null se não houver um ativo. */
public record PainelCoordenacaoResponse(
        AnoLetivoResponse anoLetivo,
        Totais totais,
        Candidaturas candidaturas,
        Pendentes pendentes,
        List<PorCurso> porCurso,
        // ── Painel E4 ──
        Cabecalho cabecalho,
        /** null sem ano letivo ativo. */
        Resumo resumo,
        /** null sem etapa em curso nem etapa por começar. */
        Prazo prazo,
        List<CursoColocacao> colocacaoPorCurso,
        /** As 5 empresas com mais estágios no ano; as restantes somam-se em outrasEmpresas e outrosEstudantes. */
        List<EmpresaEstudantes> estudantesPorEmpresa,
        long outrasEmpresas,
        long outrosEstudantes,
        Orientadores orientadores,
        List<EmpresaNota> melhorDesempenho,
        /** Onde estão os estudantes ativos com curso (a barra do «Hoje»); null sem ano letivo ativo. */
        Percurso percurso
) {
    /** As 6 partes do percurso, pela ordem; somam {@code resumo.estudantes}. */
    public record Percurso(long semCandidatura, long aCandidatar, long emPreparacao, long aDecorrer,
                           long concluidosSemNota, long avaliados) {
    }

    /** estudantes = contas ativas; empresasParceiras = aprovadas. */
    public record Cabecalho(long estudantes, long empresasParceiras, long orientadores) {
    }

    /**
     * estudantes = com estágio + sem estágio (ativos com curso); taxa em %, 1 casa, null sem estudantes.
     * diferencaAnoAnterior e anoAnterior são null sem ano anterior.
     */
    public record Resumo(long comEstagio, long estudantes, Double taxa, Double notaMedia, long concluidos,
                         Integer meta, LocalDate metaData, Long diferencaAnoAnterior, String anoAnterior, String frase) {
    }

    /** emCurso: data é o fim da etapa; senão é o início da próxima. numero é null fora de uma etapa. */
    public record Prazo(String tipo, LocalDate data, boolean emCurso, int dias, Long numero) {
    }

    public record CursoColocacao(Long cursoId, String nome, long comEstagio, long estudantes, Double taxa) {
    }

    /** estudantes = estágios não interrompidos criados no ano nesta empresa. */
    public record EmpresaEstudantes(Long empresaId, String nome, boolean interna, boolean externa, long estudantes) {
    }

    /** limite é null quando a instituição não definiu um. */
    public record Orientadores(List<OrientadorCarga> top, long semOrientador, Integer limite) {
    }

    /** estagiarios = estágios em preparação ou em curso. */
    public record OrientadorCarga(Long orientadorId, String nome, String departamento, long estagiarios) {
    }

    /** Média (1 casa) das avaliações fechadas dos estágios concluídos criados no ano. */
    public record EmpresaNota(Long empresaId, String nome, long concluidos, double notaMedia) {
    }

    public record Totais(long cursosAtivos, long empresas, long empresasAprovadas) {
    }

    public record Candidaturas(long porAnalisar, long emEntrevista, long comOferta, long confirmadas) {
    }

    public record Pendentes(long cartasPorValidar, long estagiosSemOrientador, long pedidosInterrupcao) {
    }

    /** estagios = a soma dos três tipos de estagiosPorTipo. */
    public record PorCurso(Long cursoId, String nome, long estudantes, long aptos, long candidaturas, long estagios,
                           EstagiosPorTipo estagiosPorTipo) {
    }

    /** Estágios numa empresa parceira, internos (no próprio INSUTEC) e externos. */
    public record EstagiosPorTipo(long empresa, long interno, long externo) {
        public static final EstagiosPorTipo NENHUM = new EstagiosPorTipo(0, 0, 0);

        public long total() {
            return empresa + interno + externo;
        }
    }
}
