package com.insutec.gestao_estagios.shared.seguranca;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.AcessoNegadoException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Identifica o utilizador autenticado. O "subject" do JWT é o ID do
 * utilizador (ver JwtService).
 */
@Component
public class UsuarioAtual {

    private final UsuarioRepository usuarioRepository;

    public UsuarioAtual(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    public Long id(Authentication autenticacao) {
        if (autenticacao == null || !autenticacao.isAuthenticated()) {
            throw new AcessoNegadoException(
                    "É necessário iniciar sessão para executar esta operação.");
        }
        try {
            return Long.valueOf(autenticacao.getName().trim());
        } catch (NumberFormatException ex) {
            throw new AcessoNegadoException(
                    "Não foi possível identificar o utilizador autenticado.");
        }
    }

    public Usuario usuario(Authentication autenticacao) {
        return usuarioRepository.findById(id(autenticacao))
                .orElseThrow(() -> new AcessoNegadoException(
                        "O utilizador autenticado não foi encontrado."));
    }

    public static boolean temPapel(Authentication autenticacao, String papel) {
        return autenticacao != null && autenticacao.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + papel).equals(a.getAuthority()));
    }
}
