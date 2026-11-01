package com.insutec.gestao_estagios.apoio.dto;

import com.insutec.gestao_estagios.apoio.entity.DocumentoApoio;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;

import java.time.Instant;

public record DocumentoApoioResponse(
        Long id,
        String titulo,
        String descricao,
        boolean paraEstudantes,
        boolean paraOrientadores,
        boolean paraSupervisores,
        boolean ativo,
        FicheiroResponse ficheiro,
        /** application/pdf ou o tipo do Word (.docx). */
        String tipoConteudo,
        String publicadoPor,
        Instant criadoEm,
        Instant atualizadoEm) {

    public static DocumentoApoioResponse de(DocumentoApoio d) {
        return new DocumentoApoioResponse(d.getId(), d.getTitulo(), d.getDescricao(), d.isParaEstudantes(),
                d.isParaOrientadores(), d.isParaSupervisores(), d.isAtivo(), FicheiroResponse.de(d.getFicheiro()),
                d.getFicheiro().getTipoConteudo(),
                d.getPublicadoPor() == null ? null : d.getPublicadoPor().getNomeCompleto(),
                d.getCriadoEm(), d.getAtualizadoEm());
    }
}
