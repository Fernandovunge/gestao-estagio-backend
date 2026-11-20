package com.insutec.gestao_estagios.shared.seguranca;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Regra única da senha forte (spec 2026-11-20), aplicada sempre que alguém escolhe uma senha. As regras verificam-se
 * por ordem e a mensagem é a da primeira que falha; o frontend aplica a mesma tabela (regras-senha.ts).
 */
@Component
public class PoliticaSenha {

    public static final int MINIMO = 8;
    /** ADMIN e coordenação (INSTITUICAO). */
    public static final int MINIMO_GESTAO = 12;
    public static final int MAXIMO = 72;
    /** 4 ou mais caracteres seguidos repetidos ou em sequência. */
    private static final int PADRAO = 4;

    /** 12 para quem gere o sistema (ADMIN e coordenação), 8 para os restantes. */
    public static int minimoPara(Usuario u) {
        boolean gestao = u.getPapeis().stream().anyMatch(p -> "ADMIN".equals(p.getNome()) || "INSTITUICAO".equals(p.getNome()));
        return gestao ? MINIMO_GESTAO : MINIMO;
    }

    public void exigir(String senha, int minimo, String nome, String email) {
        erro(senha, minimo, nome, email).ifPresent(m -> {
            throw new RegraNegocioException(m);
        });
    }

    public Optional<String> erro(String senha, int minimo, String nome, String email) {
        String s = senha == null ? "" : senha;
        int tamanho = s.codePointCount(0, s.length());
        // O BCrypt não aceita mais de 72 bytes: um texto com acentos ou emoji pode passar de 72 bytes antes dos 72 caracteres.
        if (tamanho < minimo || tamanho > MAXIMO || s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAXIMO) {
            return Optional.of("A senha deve ter entre " + minimo + " e " + MAXIMO + " caracteres.");
        }
        if (s.codePoints().noneMatch(Character::isUpperCase) || s.codePoints().noneMatch(Character::isLowerCase)) {
            return Optional.of("A senha precisa de uma letra maiúscula e de uma minúscula.");
        }
        if (s.codePoints().noneMatch(Character::isDigit)) {
            return Optional.of("A senha precisa de um algarismo.");
        }
        if (s.codePoints().noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c))) {
            return Optional.of("A senha precisa de um símbolo (por exemplo # ! @ ?).");
        }
        if (temPadrao(s.toLowerCase(Locale.ROOT))) {
            return Optional.of("A senha não pode ter sequências nem repetições (por exemplo 1234, abcd, aaaa).");
        }
        String semAcentos = simples(s);
        for (String parte : partesPessoais(nome, email)) {
            if (semAcentos.contains(parte)) {
                return Optional.of("A senha não pode conter o seu nome nem o seu email.");
            }
        }
        return Optional.empty();
    }

    /** aaaa, 0000, 1234, abcd, 4321, dcba (letras ou algarismos, por código). */
    private static boolean temPadrao(String s) {
        int[] c = s.codePoints().toArray();
        int iguais = 1;
        int sobe = 1;
        int desce = 1;
        for (int i = 1; i < c.length; i++) {
            boolean alfanum = Character.isLetterOrDigit(c[i]) && Character.isLetterOrDigit(c[i - 1]);
            iguais = c[i] == c[i - 1] ? iguais + 1 : 1;
            sobe = alfanum && c[i] == c[i - 1] + 1 ? sobe + 1 : 1;
            desce = alfanum && c[i] == c[i - 1] - 1 ? desce + 1 : 1;
            if (iguais >= PADRAO || sobe >= PADRAO || desce >= PADRAO) {
                return true;
            }
        }
        return false;
    }

    /** As palavras do nome e do email (antes do @, partido em . _ -) com 4 ou mais letras, sem acentos nem maiúsculas. */
    private static List<String> partesPessoais(String nome, String email) {
        List<String> partes = new ArrayList<>();
        if (nome != null) {
            for (String p : simples(nome).split("[^\\p{L}]+")) {
                if (p.length() >= 4) partes.add(p);
            }
        }
        if (email != null) {
            String local = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            for (String p : simples(local).split("[._\\-]+")) {
                if (p.replaceAll("[^\\p{L}]", "").length() >= 4) partes.add(p);
            }
        }
        return partes;
    }

    private static String simples(String t) {
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
