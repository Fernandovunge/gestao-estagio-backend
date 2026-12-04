package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Envia logo as credenciais (senha temporária, link de ativação da empresa). Chamado pelos controllers
 * depois de o serviço gravar a conta, para não enviar credenciais de uma conta que não ficou gravada.
 * Devolve false se o email está desligado ou falhou: aí a resposta mostra a senha, como antes.
 */
@Component
public class EntregaCredenciais {

    private final EnvioEmail envio;
    private final ModeloEmail modelo;
    private final UsuarioRepository usuarios;

    public EntregaCredenciais(EnvioEmail envio, ModeloEmail modelo, UsuarioRepository usuarios) {
        this.envio = envio;
        this.modelo = modelo;
        this.usuarios = usuarios;
    }

    public boolean senha(String email, String nome, String senha) {
        if (email == null || senha == null) {
            return false;
        }
        return envio.enviar(modelo.senhaTemporaria(email, nome, senha));
    }

    public boolean senhaReposta(Long usuarioId, String senha) {
        if (senha == null) {
            return false;
        }
        return usuarios.findById(usuarioId)
                .map(u -> envio.enviar(modelo.senhaReposta(u.getEmail(), u.getNomeCompleto(), senha)))
                .orElse(false);
    }

    /** A empresa já escolheu a senha no registo: o email só diz que foi aprovada e que já pode entrar. */
    public boolean aprovacao(String email, String nomeEmpresa) {
        if (email == null) {
            return false;
        }
        return envio.enviar(modelo.empresaAprovada(email, nomeEmpresa));
    }

    public boolean convite(String email, String nomeEmpresa, String link, Instant expiraEm) {
        if (email == null || link == null) {
            return false;
        }
        return envio.enviar(modelo.conviteEmpresa(email, nomeEmpresa, link, expiraEm));
    }
}
