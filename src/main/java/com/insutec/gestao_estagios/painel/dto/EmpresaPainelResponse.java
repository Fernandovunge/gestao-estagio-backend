package com.insutec.gestao_estagios.painel.dto;

import java.util.List;

/**
 * Uma linha da tabela «Empresas» do painel da coordenação: os estágios criados no ano letivo ativo.
 * notaMedia e aprovados (%, 1 casa) vêm só das avaliações fechadas e são null sem nenhuma;
 * faixas conta as notas fechadas em 0–9, 10–13, 14–16 e 17–20.
 */
public record EmpresaPainelResponse(Long empresaId, String nome, boolean interna, boolean externa, long estagios,
                                    long aDecorrer, long concluidos, long interrompidos, Double notaMedia,
                                    Double aprovados, List<Long> faixas) {
}
