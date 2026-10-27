package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import org.springframework.beans.BeanUtils;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.stream.Collectors;

/** Cria objetos de domínio para testes unitários. */
public final class Fabrica {

    private Fabrica() {
    }

    public static Papel papel(String nome) {
        Papel papel = BeanUtils.instantiateClass(Papel.class);
        ReflectionTestUtils.setField(papel, "nome", nome);
        return papel;
    }

    public static Instituicao instituicao(long id, String sigla) {
        Instituicao instituicao = BeanUtils.instantiateClass(Instituicao.class);
        instituicao.setId(id);
        instituicao.setSigla(sigla);
        instituicao.setNome("Instituição " + sigla);
        return instituicao;
    }

    public static Usuario usuario(long id, String email, String... papeis) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNomeCompleto("Utilizador " + id);
        usuario.setEmail(email);
        usuario.setHashSenha("hash-antigo");
        usuario.setPapeis(Arrays.stream(papeis).map(Fabrica::papel)
                .collect(Collectors.toCollection(HashSet::new)));
        return usuario;
    }

    /** Autenticação como a que o JWT produz: nome = ID, autoridades ROLE_*. */
    public static Authentication autenticacao(long usuarioId, String... papeis) {
        String[] autoridades = Arrays.stream(papeis)
                .map(p -> "ROLE_" + p).toArray(String[]::new);
        return new TestingAuthenticationToken(String.valueOf(usuarioId), null, autoridades);
    }
}
