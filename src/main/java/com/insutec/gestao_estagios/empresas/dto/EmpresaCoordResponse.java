package com.insutec.gestao_estagios.empresas.dto;

/**
 * Uma linha da lista de empresas da coordenação: a empresa e os números do ano letivo ativo — os estágios da
 * instituição nela (criados no ano ou, mesmo criados antes, ainda em preparação ou em curso), os a decorrer, os
 * concluídos e a média das notas fechadas. Sem ano ativo, 0 e null.
 */
public record EmpresaCoordResponse(EmpresaResponse empresa, long estagiariosAno, long aDecorrer, long concluidos,
                                   Double notaMedia) {
}
