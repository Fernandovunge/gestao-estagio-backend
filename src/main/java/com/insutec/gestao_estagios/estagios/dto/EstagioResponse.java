package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;

import java.math.BigDecimal;
import java.time.LocalTime;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record EstagioResponse(
        Long id,
        EstadoEstagio estado,
        Ref estudante,
        String numeroEstudante,
        /** Curso do estudante (null se não tiver). */
        String cursoNome,
        Ref vaga,
        Ref empresa,
        Ref supervisor,
        Ref orientador,
        LocalDate dataInicio,
        LocalDate dataFim,
        LocalDate inicioEfetivo,
        BigDecimal horasSemanais,
        List<DayOfWeek> diasTrabalho,
        LocalTime horaEntrada,
        LocalTime horaSaida,
        Integer pausaMinutos,
        Modalidade modalidade,
        List<DayOfWeek> diasPresenciais,
        /** Só para supervisor, empresa, coordenação e ADMIN. */
        LocalEstagio local,
        boolean atrasado,
        List<String> pendencias,
        boolean pedidoInterrupcaoAberto,
        String motivoInterrupcao,
        /** Estágio numa empresa fora do sistema (sem vaga; o orientador faz o papel da empresa). */
        boolean externo,
        java.time.Instant horarioConfirmadoEm,
        String acompanhamento,
        /** Telefones dos envolvidos e, a quem pode, a emergência do estagiário (spec 2026-11-21). */
        Contactos contactos,
        /** Estágio externo registado depois de terminar: sem diário, plano, presença nem horário (spec 2026-11-21). */
        boolean semAcompanhamento,
        java.math.BigDecimal horasDeclaradas,
        /** No próprio INSUTEC, com o plano do curso; o professor-orientador acompanha (spec 2026-11-23). */
        boolean interno,
        /** Só no interno: o setor do INSUTEC. */
        String setor,
        /** Só no interno: o último prazo calculado pelas horas com o horário atual (aviso se passar da data de fim). */
        LocalDate fimDoPlano,
        /** A nota final da avaliação fechada (lista da coordenação); null sem ela. */
        Double notaFinal) {

    public EstagioResponse comNotaFinal(Double nota) {
        return new EstagioResponse(id, estado, estudante, numeroEstudante, cursoNome, vaga, empresa, supervisor, orientador,
                dataInicio, dataFim, inicioEfetivo, horasSemanais, diasTrabalho, horaEntrada, horaSaida, pausaMinutos,
                modalidade, diasPresenciais, local, atrasado, pendencias, pedidoInterrupcaoAberto, motivoInterrupcao, externo,
                horarioConfirmadoEm, acompanhamento, contactos, semAcompanhamento, horasDeclaradas, interno, setor, fimDoPlano,
                nota);
    }

    /** Os números dos cartões da lista de estágios da coordenação. */
    public record Contagens(long emPreparacao, long aDecorrer, long aEsperaDaNota, long avaliados, long interrompidos) {
    }
}
