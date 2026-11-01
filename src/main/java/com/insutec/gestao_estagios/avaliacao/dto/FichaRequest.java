package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioFicha;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** Rascunho da ficha: aceita valores parciais. */
public record FichaRequest(
        Map<CriterioFicha, Integer> criterios,
        @Size(max = 2000, message = "O comentário não pode exceder 2000 caracteres.") String comentario,
        @Valid DadosEmpresaRequest dadosEmpresa) {
}
