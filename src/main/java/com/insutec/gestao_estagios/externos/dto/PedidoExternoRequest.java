package com.insutec.gestao_estagios.externos.dto;

import com.insutec.gestao_estagios.shared.validacao.Regras;

import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Pedido de estágio externo: a empresa (fora do sistema) e o horário que ela definiu. Com {@code concluido: true}
 * (estágio que já terminou, spec 2026-11-21) não há horário: vêm as datas e as horas totais, e o relatório final
 * chega como parte do multipart. O serviço decide o que é obrigatório em cada caso.
 */
public record PedidoExternoRequest(
        @NotBlank(message = "Indique o nome da empresa.")
        @Size(max = 150, message = "O nome da empresa não pode exceder 150 caracteres.") String empresaNome,
        @NotBlank(message = "Indique o NIF da empresa.")
        @Size(max = 30, message = "O NIF não pode exceder 30 caracteres.") String empresaNif,
        @NotBlank(message = "Indique um contacto da empresa (email ou telefone).")
        @Size(max = 254, message = "O contacto não pode exceder 254 caracteres.") String empresaContacto,
        @Size(max = 120, message = "A localidade não pode exceder 120 caracteres.") String empresaLocalidade,
        @Size(max = 100, message = "O setor não pode exceder 100 caracteres.") @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_SETOR) String empresaSetor,
        @Pattern(regexp = "PUBLICA|PRIVADA", message = "O tipo da empresa é PUBLICA ou PRIVADA.") String empresaTipo,
        @Size(max = 150, message = "O nome do responsável não pode exceder 150 caracteres.") @Pattern(regexp = Regras.NOME_PESSOA_OPCIONAL, message = Regras.MSG_NOME_PESSOA) String responsavelNome,
        @Size(max = 120, message = "O cargo do responsável não pode exceder 120 caracteres.") @Pattern(regexp = Regras.TEXTO_LETRAS, message = Regras.MSG_CARGO) String responsavelCargo,
        @Valid HorarioEstagio horario,
        Boolean concluido,
        LocalDate dataInicio,
        LocalDate dataFim,
        @Digits(integer = 5, fraction = 1, message = "As horas totais têm no máximo uma casa decimal.") BigDecimal horasTotais) {

    public boolean ehConcluido() {
        return Boolean.TRUE.equals(concluido);
    }
}
