package com.insutec.gestao_estagios.relatorios.dto;

/** Estado do envio semanal e o email para onde vai (o do responsável da empresa). */
public record EnvioSemanalResponse(boolean ligado, String email) {
}
