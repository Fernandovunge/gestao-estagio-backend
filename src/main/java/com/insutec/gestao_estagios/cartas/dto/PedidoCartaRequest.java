package com.insutec.gestao_estagios.cartas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O pedido do estudante: a entidade e a quem se dirige a carta (ex.: "Departamento de Tecnologias da Informação"). */
public record PedidoCartaRequest(
        @NotBlank(message = "Indique a entidade.")
        @Size(max = 150, message = "O nome da entidade não pode exceder 150 caracteres.")
        String entidade,

        @NotBlank(message = "Indique o departamento ou a quem se dirige a carta.")
        @Size(max = 200, message = "O destinatário não pode exceder 200 caracteres.")
        String destinatario,

        @Size(max = 500, message = "A nota não pode exceder 500 caracteres.")
        String nota) {
}
