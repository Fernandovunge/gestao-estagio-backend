package com.insutec.gestao_estagios.relatorios.documento;

/** De onde vêm o logótipo, o nome e os contactos que os PDF mostram (a instituição do sistema). */
@FunctionalInterface
public interface FonteIdentidade {

    DadosIdentidade atual();

    /**
     * {@code logotipo}: PNG ou JPEG, ou null. {@code nomeCompleto}: "nome — sigla". {@code contactos}: os que houver,
     * separados por " · " (vazio se nenhum).
     */
    record DadosIdentidade(byte[] logotipo, String nomeCompleto, String contactos) {

        /** Sem instituição (testes e documentos fora do sistema). */
        public static final DadosIdentidade PADRAO = new DadosIdentidade(null, "Instituto Superior de Tecnologias e Gestão — INSUTEC", "");
    }
}
