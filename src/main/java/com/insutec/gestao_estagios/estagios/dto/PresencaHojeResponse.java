package com.insutec.gestao_estagios.estagios.dto;

import java.time.LocalDate;

/** Estado do dia para os botões "Cheguei" / "Saí". registo = null se ainda não entrou. */
public record PresencaHojeResponse(LocalDate data, boolean diaDeTrabalho, boolean diaEspecial, RegistoResponse registo) {
}
