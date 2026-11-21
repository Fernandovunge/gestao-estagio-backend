package com.insutec.gestao_estagios.externos.dto;

import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record PedidoExternoResponse(
        Long id,
        EstadoPedidoExterno estado,
        String empresaNome,
        String empresaNif,
        String empresaContacto,
        String empresaLocalidade,
        String empresaSetor,
        String empresaTipo,
        String responsavelNome,
        String responsavelCargo,
        LocalDate dataInicio,
        LocalDate dataFim,
        Modalidade modalidade,
        List<DayOfWeek> diasTrabalho,
        List<DayOfWeek> diasPresenciais,
        LocalTime horaEntrada,
        LocalTime horaSaida,
        Integer pausaMinutos,
        LocalEstagio local,
        FicheiroResponse comprovativo,
        String motivoRejeicao,
        Instant decididoEm,
        /** O estágio criado na aprovação. */
        Long estagioId,
        Instant criadoEm,
        /** Estágio já concluído (spec 2026-11-21): sem horário, com horas totais e relatório. */
        boolean concluido,
        java.math.BigDecimal horasTotais,
        FicheiroResponse relatorio) {

    public static PedidoExternoResponse de(PedidoEstagioExterno p) {
        return new PedidoExternoResponse(p.getId(), p.getEstado(), p.getEmpresaNome(), p.getEmpresaNif(),
                p.getEmpresaContacto(), p.getEmpresaLocalidade(), p.getEmpresaSetor(), p.getEmpresaTipo(),
                p.getResponsavelNome(), p.getResponsavelCargo(), p.getDataInicio(), p.getDataFim(), p.getModalidade(),
                p.getDiasTrabalho() == null ? List.of() : List.copyOf(p.getDiasTrabalho()),
                p.getDiasPresenciais() == null ? List.of() : List.copyOf(p.getDiasPresenciais()),
                p.getHoraEntrada(), p.getHoraSaida(), p.getPausaMinutos(), p.getLocal(),
                FicheiroResponse.de(p.getComprovativo()), p.getMotivoRejeicao(), p.getDecididoEm(),
                p.getEstagio() == null ? null : p.getEstagio().getId(), p.getCriadoEm(), p.isConcluido(), p.getHorasTotais(),
                p.getRelatorio() == null ? null : FicheiroResponse.de(p.getRelatorio()));
    }
}
