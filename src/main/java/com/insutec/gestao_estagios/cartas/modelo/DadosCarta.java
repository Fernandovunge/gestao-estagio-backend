package com.insutec.gestao_estagios.cartas.modelo;

import java.time.LocalDate;
import java.util.List;

/**
 * Tudo o que a carta mostra, já preenchido. {@code paragrafos}: o texto da configuração com os campos substituídos;
 * imagens em PNG (nulas quando não há: sem assinatura só fica a linha, sem logótipo fica o nome da instituição).
 */
public record DadosCarta(String entidade, String destinatario, LocalDate data, List<String> paragrafos, String signatarioTitulo,
                         String signatarioNome, String signatarioCargo, byte[] assinatura, byte[] carimbo, byte[] logotipo,
                         String instituicao, String numero, String codigo, String url) {
}
