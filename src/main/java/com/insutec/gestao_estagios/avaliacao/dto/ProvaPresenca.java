package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.estagios.entity.Aviso;

import java.math.BigDecimal;
import java.util.Map;

/** Dados da presença mostrados ao lado das sugestões da ficha. */
public record ProvaPresenca(
        int diasPrevistos,
        int diasPresentes,
        int faltas,
        int faltasJustificadas,
        int atrasos,
        Map<Aviso, Integer> avisos,
        BigDecimal horasValidadas) {
}
