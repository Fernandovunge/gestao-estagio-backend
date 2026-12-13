package com.insutec.gestao_estagios.shared.validacao;

/**
 * Regras de formato dos campos (spec 2026-12-13), para usar com {@code @Pattern(regexp = ..., message = ...)}.
 * As regras "opcionais" aceitam texto vazio; {@code null} passa sempre no {@code @Pattern}. O frontend repete-as em
 * {@code shared/validacao/contacto.ts}: mudar aqui é mudar lá.
 */
public final class Regras {

    private static final String PALAVRA = "\\p{L}+(?:['’-]\\p{L}+)*";

    /** Nome e apelido: pelo menos 2 palavras, só letras, hífen e apóstrofo dentro da palavra. */
    public static final String NOME_PESSOA = "\\s*" + PALAVRA + "(?:\\s+" + PALAVRA + ")+\\s*";
    public static final String NOME_PESSOA_OPCIONAL = "\\s*|" + NOME_PESSOA;
    public static final String MSG_NOME_PESSOA = "Escreva o nome e o apelido, só com letras (pode usar hífen e apóstrofo).";

    /** Junta-se ao {@code @Email}: o primeiro carácter é uma letra. */
    public static final String EMAIL_INICIO = "\\s*[A-Za-z].*";
    public static final String MSG_EMAIL_INICIO = "O email tem de começar por uma letra.";

    public static final String TURMA = "\\s*|\\s*[\\p{L}\\d]+(?:[- ][\\p{L}\\d]+)*\\s*";
    public static final String MSG_TURMA = "A turma só pode ter letras, algarismos e hífen (ex.: EISI-4A).";

    /** Letras, espaços, vírgula e hífen, com pelo menos 4 letras. */
    public static final String LOCALIZACAO = "\\s*|(?=(?:[^\\p{L}]*\\p{L}){4})\\s*\\p{L}[\\p{L} ,\\-]*\\s*";
    public static final String MSG_LOCALIZACAO = "Indique a localidade só com letras (ex.: Luanda, Talatona).";

    public static final String RESUMO = "(?s)\\s*|\\s*\\S.{28,}\\S\\s*";
    public static final String MSG_RESUMO = "O resumo deve ter pelo menos 30 caracteres.";

    public static final String NUMERO_ESTUDANTE = "\\s*[A-Za-z][A-Za-z0-9]*[0-9][A-Za-z0-9]*\\s*";
    public static final String MSG_NUMERO_ESTUDANTE = "O n.º de estudante começa por letras e tem algarismos (ex.: EISI26001).";

    public static final String COMPETENCIA = "\\s*\\p{L}[\\p{L}\\d +#./\\-]*\\s*";
    public static final String MSG_COMPETENCIA = "O nome da competência começa por uma letra (ex.: Excel, C++, Node.js).";

    /**
     * Cargo, setor, parentesco, departamento, formação, área (2026-12-13): começa por letra; só letras, espaços e
     * {@code - , . / & '}; sem algarismos; pelo menos 2 letras ("TI", "RH"). A mensagem é a de cada campo.
     */
    public static final String TEXTO_LETRAS = "\\s*|(?=(?:[^\\p{L}]*\\p{L}){2})\\s*\\p{L}[\\p{L} ,./&'’\\-]*\\s*";
    public static final String MSG_CARGO = "O cargo só pode ter letras, sem algarismos (ex.: Técnico de Redes).";
    public static final String MSG_SETOR = "O setor de atividade só pode ter letras, sem algarismos (ex.: Banca e Seguros).";
    public static final String MSG_PARENTESCO = "O parentesco só pode ter letras (ex.: Mãe).";
    public static final String MSG_DEPARTAMENTO = "O departamento só pode ter letras, sem algarismos (ex.: Informática).";
    public static final String MSG_FORMACAO = "A formação só pode ter letras, sem algarismos (ex.: Engenharia Informática).";
    public static final String MSG_AREA = "A área de especialidade só pode ter letras, sem algarismos (ex.: Redes).";

    private Regras() {
    }
}
