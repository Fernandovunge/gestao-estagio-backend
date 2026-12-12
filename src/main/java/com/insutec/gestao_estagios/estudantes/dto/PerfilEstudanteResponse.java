package com.insutec.gestao_estagios.estudantes.dto;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.util.List;

public record PerfilEstudanteResponse(
        Long id,
        String nomeCompleto,
        String email,
        String numeroEstudante,
        CursoResumo curso,
        Short anoCurricular,
        String resumo,
        String localizacao,
        Disponibilidade disponibilidade,
        boolean aceitaDeslocar,
        String linkedinUrl,
        String githubUrl,
        List<IdiomaResponse> idiomas,
        List<CompetenciaNivelResponse> competencias,
        FicheiroResponse cv,
        SituacaoDocumental documentacao,
        CompletudeResponse completude,
        /** Turma e turno (spec 2026-11-21): ajudam a empresa a pensar no horário. */
        String turma,
        String turno,
        /** Áreas de interesse profissional, por ordem alfabética (critério CC04). */
        List<AreaResumo> areasInteresse,
        /** Se o CV conta na compatibilidade; só o estudante vê. */
        EstadoCv cvEstado
) {
    /** Cópia sem a situação documental nem o estado do CV (para a empresa ver o candidato). */
    public PerfilEstudanteResponse semDocumentacao() {
        return new PerfilEstudanteResponse(id, nomeCompleto, email, numeroEstudante, curso, anoCurricular,
                resumo, localizacao, disponibilidade, aceitaDeslocar, linkedinUrl, githubUrl, idiomas, competencias, cv,
                null, completude, turma, turno, areasInteresse, null);
    }
}
