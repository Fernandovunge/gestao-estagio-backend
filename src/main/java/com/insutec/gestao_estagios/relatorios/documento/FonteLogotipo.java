package com.insutec.gestao_estagios.relatorios.documento;

/** De onde vem o logótipo do cabeçalho dos relatórios em PDF (a instituição do sistema). */
@FunctionalInterface
public interface FonteLogotipo {

    /** Os bytes do logótipo (PNG ou JPEG), ou null se não houver. */
    byte[] daInstituicaoPrincipal();
}
