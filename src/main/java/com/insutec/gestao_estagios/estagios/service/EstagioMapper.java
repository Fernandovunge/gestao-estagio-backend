package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.HistoricoEstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoEstagio;

import java.util.List;

/** Entidades → respostas da API. */
public final class EstagioMapper {

    private EstagioMapper() {
    }

    public static EstagioResponse paraResponse(Estagio e, List<String> pendencias, boolean atrasado,
                                               boolean pedidoAberto, boolean verLocal) {
        return paraResponse(e, pendencias, atrasado, pedidoAberto, verLocal, false, null);
    }

    /** fimDoPlano: só no interno, o último prazo calculado (ver {@link RecalculoPrazos#fimDoPlano}). */
    public static EstagioResponse paraResponse(Estagio e, List<String> pendencias, boolean atrasado,
                                               boolean pedidoAberto, boolean verLocal, boolean verEmergencia,
                                               java.time.LocalDate fimDoPlano) {
        return new EstagioResponse(
                e.getId(),
                e.getEstado(),
                Ref.de(e.getEstudante().getUsuario()),
                e.getEstudante().getNumeroEstudante(),
                e.getEstudante().getCurso() == null ? null : e.getEstudante().getCurso().getNome(),
                e.getVaga() == null ? null : new Ref(e.getVaga().getId(), e.getVaga().getTitulo()),
                new Ref(e.getEmpresa().getId(), e.getEmpresa().getNome()),
                e.getSupervisor() == null ? null : Ref.de(e.getSupervisor().getUsuario()),
                e.getOrientador() == null ? null : Ref.de(e.getOrientador().getUsuario()),
                e.getDataInicio(),
                e.getDataFim(),
                e.getInicioEfetivo(),
                e.getHorasSemanais(),
                e.getDiasTrabalho() == null ? List.of() : List.copyOf(e.getDiasTrabalho()),
                e.getHoraEntrada(),
                e.getHoraSaida(),
                e.getPausaMinutos(),
                e.getModalidade(),
                e.getDiasPresenciais() == null ? List.of() : List.copyOf(e.getDiasPresenciais()),
                verLocal ? e.getLocal() : null,
                atrasado,
                pendencias,
                pedidoAberto,
                e.getMotivoInterrupcao(),
                e.isExterno(),
                e.getHorarioConfirmadoEm(),
                e.getAcompanhamento(),
                contactos(e, verEmergencia),
                e.isSemAcompanhamento(),
                e.getHorasDeclaradas(),
                e.isInterno(),
                e.getSetor(),
                fimDoPlano);
    }

    private static com.insutec.gestao_estagios.estagios.dto.Contactos contactos(Estagio e, boolean verEmergencia) {
        var est = e.getEstudante();
        boolean temEmergencia = est.getEmergenciaNome() != null || est.getEmergenciaTelefone() != null;
        return new com.insutec.gestao_estagios.estagios.dto.Contactos(
                est.getUsuario().getTelefone(),
                e.getSupervisor() == null ? null : e.getSupervisor().getUsuario().getTelefone(),
                e.getOrientador() == null ? null : e.getOrientador().getUsuario().getTelefone(),
                verEmergencia && temEmergencia
                        ? new com.insutec.gestao_estagios.estagios.dto.Contactos.Emergencia(est.getEmergenciaNome(),
                        est.getEmergenciaParentesco(), est.getEmergenciaTelefone())
                        : null);
    }

    public static HistoricoEstagioResponse paraResponse(HistoricoEstagio h) {
        return new HistoricoEstagioResponse(h.getEvento(), h.getOrigem(), Ref.de(h.getAutor()),
                h.getDetalhe(), h.getCriadoEm());
    }
}
